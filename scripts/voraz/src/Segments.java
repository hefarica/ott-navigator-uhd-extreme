package cristal.voraz;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Per-generation, same-track queue. The real Media3 factory and its permit owner are shared. */
final class Segments {
    interface Input {
        long open() throws IOException;
        int read(byte[] b) throws IOException;
        void close();
        Object headers();
        Object uri();
    }
    interface Factory {Input make(Part part);}
    static final class Part {
        final String path;
        final long start,length,seq;
        final double seconds;
        Part(String u,long o,long n,double s){this(u,o,n,s,-1);}
        Part(String u,long o,long n,double s,long seq){
            path=u;start=o;length=n;seconds=s;this.seq=seq;
        }
        boolean overlaps(Part p){
            return path.equals(p.path) && (length<0 || p.length<0 ||
                (start<p.start+p.length && p.start<start+length));
        }
        public int hashCode(){return path.hashCode()*31+(int)start+(int)length;}
        public boolean equals(Object o){
            if(!(o instanceof Part))return false;
            Part p=(Part)o;return start==p.start&&length==p.length&&path.equals(p.path);
        }
    }
    final Control c;
    final File root;
    final AtomicLong wire;
    final ExecutorService workers;
    private final ExecutorService closer=Executors.newSingleThreadExecutor(new ThreadFactory(){
        public Thread newThread(Runnable r){Thread t=new Thread(r,"Cristal-Cancel");t.setDaemon(true);return t;}
    });
    final Set<Part> active=new HashSet<Part>();
    final LinkedHashMap<Part,Job> jobs=new LinkedHashMap<Part,Job>();
    final Set<Part> attempted=new LinkedHashSet<Part>();
    List<Part> ahead=Collections.emptyList();
    private Factory factory;
    private int running,primary;
    volatile int simultaneous,downloads;
    private boolean closing;
    private volatile long clock;
    static final ThreadLocal<Job> auxiliary=new ThreadLocal<Job>();
    Segments(Control control,File dir,AtomicLong bits){
        c=control;root=dir;wire=bits;
        workers=Executors.newFixedThreadPool(3,new ThreadFactory(){
            public Thread newThread(Runnable r){Thread t=new Thread(r,"Cristal-Segment");t.setDaemon(true);return t;}
        });
    }
    synchronized int live(){return primary+running;}
    synchronized double queued(){return inventory().seconds;}
    static final class Queue {
        long bytes;
        double seconds;
    }
    synchronized Queue inventory(){
        Queue result=new Queue();

        // A segment beyond an unfilled hole cannot protect against exhaustion.
        for(Part p:ahead){
            if(active.contains(p))break;
            Job j=jobs.get(p);
            if(j==null || j.cancelled || !j.done || j.failed!=null)break;
            if(j.claimed||j.count<=0)break;
            result.seconds+=p.seconds;result.bytes+=j.count;
        }
        return result;
    }
    synchronized void plan(List<Part> parts,Factory f,long now){
        if(closing)return;
        clock=now;factory=f;
        LinkedHashSet<Part> allowed=new LinkedHashSet<Part>(parts);
        for(Job j:new ArrayList<Job>(jobs.values()))if(!j.claimed&&!allowed.contains(j.part))j.cancel();
        attempted.retainAll(allowed);
        ahead=new ArrayList<Part>(allowed);c.edge=ahead.isEmpty();
        if(c.edge&&!c.limited&&!c.denied)c.cause="EDGE";
        c.updateReserve(c.ram,queued());dispatch();
    }
    synchronized void poll(long now){
        clock=now;
        if(!c.burst(now))cancelPending(false);
        else dispatch();
    }
    private boolean occupied(Part p){
        for(Part a:active)if(a.overlaps(p))return true;
        for(Part a:attempted)if(a.overlaps(p))return true;
        for(Part a:jobs.keySet())if(a.overlaps(p))return true;
        return false;
    }
    private void dispatch(){
        if(closing||factory==null||!c.burst(clock))return;
        int allowed=Math.min(c.extra,c.permits-Math.max(1,primary));
        double remaining=c.target()-c.ram;
        for(Job j:jobs.values())if(!j.cancelled)remaining-=j.part.seconds;
        int count=0;
        for(Part p:ahead){
            if(running>=allowed || remaining<=.001 || count>=c.batch() || jobs.size()>=1024)break;
            if(p.seconds<=0 || p.seconds>remaining+.001 || occupied(p)) {
                if(p.seconds>remaining+.001&&!occupied(p))break;
                continue;
            }
            Job j=new Job(p,factory.make(p));jobs.put(p,j);attempted.add(p);
            remaining-=p.seconds;count++;running++;downloads++;
            simultaneous=Math.max(simultaneous,primary+running);
            workers.execute(j);
        }
    }
    /** A promoted segment is consumed while the same transfer continues, never fetched twice. */
    synchronized Job begin(Part p){
        if(closing)return null;
        active.add(p);
        Job j=jobs.get(p);
        if(j!=null&&!j.claimed&&!j.cancelled&&j.failed==null){
            j.claimed=true;return j;
        }
        primary++;simultaneous=Math.max(simultaneous,primary+running);
        for(Job other:new ArrayList<Job>(jobs.values())){
            if(!other.claimed && (other.part.overlaps(p)||primary+running>c.permits))other.cancel();
        }
        if(primary+running>c.permits){c.block(clock,"HOST",false);cancelPending(false);}
        return null;
    }
    synchronized void finish(Part p,Job j){
        active.remove(p);
        if(j!=null)j.cancel();else primary=Math.max(0,primary-1);
        if(!ahead.isEmpty()&&ahead.get(0).equals(p))ahead.remove(0);
        dispatch();
    }
    synchronized void cancelPending(boolean all){
        for(Job j:new ArrayList<Job>(jobs.values()))if(all||(!j.claimed&&!j.done))j.cancel();
    }
    synchronized void close(){
        closing=true;cancelPending(true);active.clear();attempted.clear();
        ahead=Collections.emptyList();factory=null;workers.shutdownNow();closer.shutdown();
    }
    final class Job implements Runnable {
        final Part part;
        final Control.Cursor cursor;
        final Input input;
        volatile boolean claimed,cancelled,done,opened;
        volatile IOException failed;
        volatile Thread thread;
        volatile long expected=-1,count;
        Object headers,uri;
        File file;
        RandomAccessFile reader;
        Job(Part p,Input u){part=p;input=u;cursor=c.ledger.open(p.seq);}
        synchronized void awaitOpen()throws IOException {
            while(!opened && !done && !cancelled && failed==null)waitForBytes();
            check();
        }
        private void check()throws IOException{
            if(cancelled)throw new InterruptedIOException();
            if(failed!=null)throw failed;
        }
        private void waitForBytes()throws IOException {
            try{wait();}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new InterruptedIOException();}
        }
        synchronized int read(byte[] b,int off,int len)throws IOException{
            if(len==0)return 0;
            check();
            if(reader==null)reader=new RandomAccessFile(file,"r");
            while(reader.getFilePointer()>=count && !done && !cancelled && failed==null)waitForBytes();
            check();
            long n=count-reader.getFilePointer();
            int used=n==0?-1:reader.read(b,off,(int)Math.min(len,n));
            if(used>0)c.ledger.serve(cursor,used,true);
            return used;
        }
        final AtomicBoolean inputClosed=new AtomicBoolean();
        void closeInput(){
            if(inputClosed.compareAndSet(false,true))try{input.close();}catch(RuntimeException ignored){}
        }
        void cancel(){
            synchronized(this){
                cancelled=true;c.ledger.discard(cursor);notifyAll();
                if(thread!=null&&thread!=Thread.currentThread()){
                    thread.interrupt();
                    if(opened&&!done&&!closer.isShutdown())closer.execute(new Runnable(){
                        public void run(){closeInput();}
                    });
                }
                Store.dispose(reader);reader=null;if(file!=null)file.delete();
            }
            if(jobs.get(part)==this)jobs.remove(part);
        }
        public void run(){
            thread=Thread.currentThread();
            RandomAccessFile output=null;
            boolean storage=false;
            try{
                check();storage=true;Store.space(root);
                file=File.createTempFile("seg-",".buf",root);
                output=new RandomAccessFile(file,"rw");storage=false;check();
                auxiliary.set(this);
                expected=input.open();
                uri=input.uri();headers=input.headers();check();
                if(part.length>0 && expected>0 && part.length!=expected)throw new IOException("range length");
                synchronized(this){opened=true;notifyAll();}
                byte[] b=new byte[65536];
                long spaceAt=Store.PAGE;
                for(;;){
                    check();
                    int n=input.read(b);
                    if(n<0)break;
                    if(n==0)throw new IOException("empty segment");
                    wire.addAndGet(n);
                    synchronized(this){
                        c.ledger.receive(cursor,n);
                        if(cancelled){c.ledger.discard(cursor);check();}
                    }
                    if(!claimed&&count+n>c.bytes(c.max()))throw new IOException("oversize segment");
                    Store.writeLock();
                    try{
                        storage=true;
                        if(count+n>=spaceAt){Store.space(root);spaceAt=count+n+Store.PAGE;}
                        output.write(b,0,n);storage=false;
                    }finally{Store.WRITER.release();}
                    synchronized(this){check();count+=n;c.ledger.stage(cursor,n,true);notifyAll();}
                }
                if(count==0 || (expected>=0&&count!=expected) || (part.length>0&&count!=part.length))
                    throw new EOFException("short segment");
            }catch(Exception ex){
                if(!cancelled){
                    failed=new IOException(storage?"segment storage":"segment unavailable");
                    if(storage)c.diskLimit("SEGMENT_DISK");else if(!c.denied)c.block(clock,"AUX_ERROR",false);
                }
            }finally{
                auxiliary.remove();Store.dispose(output);
                closeInput();
                synchronized(this){thread=null;done=true;notifyAll();if(cancelled&&file!=null)file.delete();}
                synchronized(Segments.this){
                    running--;
                    if(failed!=null&&!claimed)cancel();
                    if(!c.burst(clock))cancelPending(false);
                    else dispatch();
                }
            }
        }
    }
}
