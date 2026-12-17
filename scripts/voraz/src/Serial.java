package cristal.voraz;

import java.io.*;
import java.util.concurrent.atomic.AtomicLong;

/** One exclusive owner of the existing HTTP body. No additional TS open, seek or concatenate. */
final class Serial implements Runnable {
    private final Raw origin;
    private final Control control;
    private final Store spool;
    private final AtomicLong wire,sent;
    private final byte[] scratch=new byte[65536];
    // A single producer and consumer. Keep the short staging interval in RAM.
    // No extra transport or unbounded queue, even after a slow extractor.
    private static final int HOT_BYTES=256*1024;
    private byte[] hot;
    private int head;
    private volatile int count;
    private Thread pump;
    private volatile int hotHigh;
    private volatile long hotReceived,hotServed,diskReceived;
    int hotCapacity(){return HOT_BYTES;}
    int hotHigh(){return hotHigh;}
    long hotReceived(){return hotReceived;}
    long hotServed(){return hotServed;}
    long diskReceived(){return diskReceived;}
    // Append to RAM only when no older disk bytes would be overtaken.
    private boolean stageHot(int n){
        if(n>HOT_BYTES-count || spool.size()>0)return false;
        if(hot==null)hot=new byte[HOT_BYTES];
        int dst=(head+count)%HOT_BYTES, first=Math.min(n,HOT_BYTES-dst);
        System.arraycopy(scratch,0,hot,dst,first);
        if(n>first)System.arraycopy(scratch,first,hot,0,n-first);
        count+=n;hotHigh=Math.max(hotHigh,count);hotReceived+=n;
        control.ledger.stage(cursor,n,false);
        return true;
    }
    private int serveHot(byte[] b,int off,int len){
        int n=Math.min(len,count), first=Math.min(n,HOT_BYTES-head);
        System.arraycopy(hot,head,b,off,first);
        if(n>first)System.arraycopy(hot,0,b,off+first,n-first);
        head=(head+n)%HOT_BYTES;count-=n;
        control.ledger.serve(cursor,n,true,false);
        hotServed+=n;sent.addAndGet(n);notifyAll();return n;
    }
    private boolean stopped,eof,bypass,started,waiting;
    private int tail,at;
    private IOException error;
    private volatile boolean inRead,consumer;
    private final Control.Cursor cursor;
    boolean wanted(){return consumer;}
    Serial(Raw origin,Control c,File dir,AtomicLong wire,AtomicLong sent){
        this.origin=origin;this.control=c;this.wire=wire;this.sent=sent;spool=new Store(dir);cursor=c.ledger.open(-1);
    }
    private int receive(byte[] b,int off,int len)throws IOException {
        inRead=true;
        try{
            int n=origin.upstreamRead(b,off,len);
            if(n>0){
                wire.addAndGet(n);control.ledger.receive(cursor,n);
                synchronized(this){
                    if(stopped){control.ledger.discard(cursor);throw new InterruptedIOException();}
                }
            }
            return n;
        }finally{inRead=false;}
    }
    boolean loading(){return inRead;}
    synchronized long size(){return count+spool.size()+tail-at;}
    // This is a hint for immediate secondary reads only. No file I/O or waiting.
    int readyBytes(){
        if(control.closed || control.paused || control.denied)return 0;
        return count;
    }
    double duration(){return size()/(125000.0*control.rate);}
    synchronized void signal(){notifyAll();}
    private synchronized int deliver(int n,boolean stored)throws IOException{
        if(stopped)throw new InterruptedIOException();
        if(n>0){control.ledger.serve(cursor,n,stored);sent.addAndGet(n);}
        return n;
    }
    int read(byte[] b,int off,int len)throws IOException{
        if(len==0)return 0;
        consumer=true;
        try{return readOne(b,off,len);}
        finally{consumer=false;}
    }
    private int readOne(byte[] b,int off,int len)throws IOException{
        boolean first;
        synchronized(this){
            first=!started;started=true;
            if(stopped)throw new InterruptedIOException();
        }
        if(first){
            // First payload is passed directly to the decoder before any file creation.
            int n=receive(b,off,len);
            synchronized(this){
                if(n>0&&!stopped){
                    pump=new Thread(this,"Cristal-TS");pump.setDaemon(true);pump.start();
                }else eof=true;
            }
            return deliver(n,false);
        }
        synchronized(this){
            for(;;){
                if(stopped)throw new InterruptedIOException();
                if(count>0)return serveHot(b,off,len);
                if(spool.size()>0){
                    int n=spool.read(b,off,len);notifyAll();return deliver(n,true);
                }
                if(at<tail){
                    int n=Math.min(len,tail-at);
                    System.arraycopy(scratch,at,b,off,n);at+=n;if(at==tail)notifyAll();return deliver(n,true);
                }
                if(error!=null)throw error;
                if(eof)return -1;
                if(bypass)break;
                try{waiting=true;notifyAll();wait();}catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException();}
                finally{waiting=false;}
            }
        }
        return deliver(receive(b,off,len),false);
    }
    private boolean canPump(){
        if(control.closed||control.denied||control.limited)return false;
        if(control.paused||at<tail)return false;
        // A blocked consumer needs the existing bytes, not a bigger spool.
        long ready=size();
        if(control.flow==3 && !waiting && ready>0)return false;
        if(waiting&&ready==0)return true;
        return ready<control.bytes(Math.max(0,control.target()-control.ram));
    }
    @Override public void run(){
        try {
            for(;;){
                synchronized(this){
                    while(!stopped&&!canPump()){
                        if(control.closed||control.denied||control.limited){bypass=true;return;}
                        wait();
                    }
                    if(stopped)return;
                }
                int n=receive(scratch,0,scratch.length);
                synchronized(this){
                    if(stopped)return;
                    if(n<0){eof=true;return;}
                    if(n==0)throw new IOException("empty upstream read");
                    if(stageHot(n)){notifyAll();continue;}
                    // Once the RAM prefix fills, older pages keep their place in FIFO order.
                    try{spool.append(scratch,n);diskReceived+=n;control.ledger.stage(cursor,n,true);}
                    catch(IOException ex){
                        // Preserve the exact bytes already consumed and drain the older pages first.
                        tail=n;at=0;control.ledger.stage(cursor,n,false);control.diskLimit("TS_DISK");bypass=true;return;
                    }
                    notifyAll();
                }
            }
        }catch(InterruptedException ex){Thread.currentThread().interrupt();}
        catch(IOException ex){synchronized(this){error=ex;}}
        catch(RuntimeException ex){synchronized(this){error=new IOException("TS spool",ex);}}
        finally{synchronized(this){notifyAll();}}
    }
    synchronized void close(){
        stopped=true;
        if(pump!=null)pump.interrupt();
        spool.close();hot=null;head=count=tail=at=0;control.ledger.discard(cursor);notifyAll();
    }
}
