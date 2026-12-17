package cristal.voraz;

import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.*;
import java.io.*;
import java.nio.file.*;

public final class Bench {
    static int checks=0;
    static void ok(boolean v,String what){if(!v)throw new AssertionError(what);checks++;}
    static void closeTo(double x,double y){ok(Math.abs(x-y)<1e-6,x+" differs from "+y);}
    static final int MB=1000000;
    static File root;
    static void basic(int idx){
        Control c=new Control(idx,4);
        ok(c.burst(0)&&c.parallel(0,false)==4&&c.parallel(0,true)==1,"instant pressure");
        closeTo(c.factor(0),6);closeTo(c.abr(0),0);
        c.updateReserve(3,0);
        closeTo(c.refill(),Catalog.RATE[idx]*(1+(Catalog.GOAL[idx]-3)/6.0));
        closeTo(c.sustained(),Catalog.RATE[idx]*1.25);
        ok(c.bytes(c.target())==(long)Math.ceil(Catalog.RATE[idx]*125000.0*Catalog.GOAL[idx]),"64 bit volume");
        c.updateReserve(3,c.target()-3);
        ok(!c.burst(1000)&&c.full,"full");
        closeTo(c.factor(1000),3.5);closeTo(c.abr(1000),.35);
        c.updateReserve(3,0);ok(c.burst(1001),"recovery");
        c.paused=true;ok(!c.burst(1002),"pause");c.paused=false;
        c.edge=true;ok(!c.burst(1003),"edge");c.edge=false;
        c.block(1004,"HOST",false);ok(!c.burst(13003)&&c.burst(13004),"12s hold");
        for(int code:new int[]{403,429}){
            Control deny=new Control(idx,4);
            deny.block(10,"HTTP_"+code,true);
            ok(!deny.burst(60000)&&deny.parallel(60000,false)==1,"provider");
        }
        Control q=new Control(idx,1);
        ok(q.parallel(1,false)==1,"provider single");
        q.sample(0,0,0,0,8,0,true,1,10,0);
        q.sample(1000,750000,1250000,1000,8,0,true,1,10,0);
        q.sample(2000,1500000,2500000,2000,8,0,true,1,10,0);
        closeTo(q.rate,10);closeTo(q.delivered,6);
        ok(q.ahead()==10&&q.drainedMs==20000&&q.missing>0,"6 Mbps against 10");
        q.sample(3000,1500000,2500000,3000,7,0,true,1,10,0);
        closeTo(q.rate,10);closeTo(q.delivered,0);
        q.sample(4000,4000000,5000000,4000,8,0,true,1,10,1000);
        closeTo(q.rate,10);closeTo(q.delivered,20);closeTo(q.desired(),1000);
        q.updateReserve(q.target(),0);ok(q.ahead()==0,"restore pace");
        Control scale=new Control(idx,4);
        long high=50000000;
        for(int k=0;k<=3;k++)scale.sample(k*1000,k*high,k*1250000L,k*1000,scale.target()-4,0,true,4,10,0);
        ok(scale.parallel(3000,false)==3,"reduce with headroom");
        scale.sample(4000,3*high+750000,5000000,4000,scale.target()-4,0,true,3,10,0);
        ok(scale.parallel(4000,false)==4&&scale.ahead()==10,"immediate reinforcement");
        scale.retarget((idx+1)%12);
        ok(scale.rate==Catalog.RATE[(idx+1)%12]&&scale.delivered<0,"profile isolation");
    }
    static class Counter implements Raw{
        final AtomicInteger active=new AtomicInteger(),max=new AtomicInteger();
        int pos,limit;
        Counter(int n){limit=n;}
        public int upstreamRead(byte[] data,int off,int n)throws IOException{
            int a=active.incrementAndGet();max.set(Math.max(a,max.get()));
            if(a!=1)throw new AssertionError("concurrent TS");
            try{
                if(pos==limit)return -1;
                n=Math.min(n,limit-pos);
                for(int i=0;i<n;i++)data[off+i]=(byte)((pos+i)*31);
                pos+=n;return n;
            }finally{active.decrementAndGet();}
        }
    }
    static void serial(int i,boolean fail)throws Exception{
        Control c=new Control(i,4);
        Counter raw=new Counter(3*1024*1024+397);
        AtomicLong wire=new AtomicLong(),sent=new AtomicLong();
        Serial reader=new Serial(raw,c,fail?new File(root,"absent"):root,wire,sent);
        byte[] b=new byte[33477];int received=0;
        int size=reader.read(b,0,b.length);
        ok(size==b.length&&!c.full,"first read");
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
        while(!c.limited&&reader.size()<2*Store.PAGE&&System.nanoTime()<deadline)Thread.sleep(2);
        ok(fail?c.limited:reader.size()>=2*Store.PAGE,"forced spool pressure");
        for(;;){
            if(size<0)break;
            for(int j=0;j<size;j++)if(b[j]!=(byte)((received+j)*31))throw new AssertionError("TS corruption");
            received+=size;
            size=reader.read(b,0,b.length);
        }
        ok(raw.max.get()==1&&received==raw.limit&&wire.get()==sent.get(),"single TS");
        ok(c.limited==fail,"disk fallback");reader.close();
        ok(root.list().length==0,"spool cleanup");
    }
    static final class Fake implements Segments.Factory {
        Map<Segments.Part,Integer> attempts=new HashMap<Segments.Part,Integer>();
        final AtomicInteger current=new AtomicInteger(),maximum=new AtomicInteger();
        final CountDownLatch hold=new CountDownLatch(1);
        volatile boolean blocked;
        volatile int code;
        volatile Control ctrl;
        public Segments.Input make(final Segments.Part p){
            return new Segments.Input(){
                boolean more=true,open;
                public long open()throws IOException{
                    open=true;int n=current.incrementAndGet();maximum.set(Math.max(n,maximum.get()));
                    synchronized(attempts){attempts.put(p,1+(attempts.containsKey(p)?attempts.get(p):0));}
                    if(code!=0){ctrl.block(20,"HTTP_"+code,true);throw new IOException();}
                    return 4;
                }
                public int read(byte[] b)throws IOException{
                    if(!more)return -1;
                    if(blocked)try{hold.await(3,TimeUnit.SECONDS);}catch(InterruptedException ex){throw new InterruptedIOException();}
                    more=false;b[0]=33;b[1]=44;b[2]=55;b[3]=66;return 4;
                }
                public void close(){if(open)current.decrementAndGet();}
                public Object uri(){return "";}
                public Object headers(){return null;}
            };
        }
    }
    static void idle(Segments s)throws Exception{
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
        while(s.live()>0 && System.nanoTime()<end)Thread.sleep(2);
        ok(s.live()==0,"unfinished transfer");
    }
    static Segments.Part part(int i,boolean range){
        return new Segments.Part(range?"a.m4s":"s"+i+".ts",range?i*4:0,range?4:-1,2);
    }
    static void multiple(int idx,boolean range)throws Exception{
        Control c=new Control(idx,4);Fake f=new Fake();
        Segments s=new Segments(c,root,new AtomicLong());
        ArrayList<Segments.Part> list=new ArrayList<Segments.Part>();
        for(int i=0;i<110;i++){list.add(part(i,range));list.add(part(i,range));}
        s.plan(list,f,10);idle(s);
        ok(s.downloads==Catalog.GOAL[idx]/2&&s.downloads>12,"complete horizon");
        c.updateReserve(0,s.queued());s.poll(11);
        ok(c.full&&s.queued()==c.target(),"cache retained when full");
        int downloads=s.downloads;
        s.plan(list,f,20);idle(s);ok(s.downloads==downloads,"no duplicate on publish");
        Segments.Part p=part(0,range);Segments.Job job=s.begin(p);
        ok(job!=null,"promoted");
        job.awaitOpen();byte[] b=new byte[4];ok(job.read(b,0,4)==4&&b[2]==55&&job.read(b,0,4)==-1,"served");
        s.finish(p,job);
        for(int v:f.attempts.values())ok(v==1,"no duplicate");
        ok(f.maximum.get()<=3&&!s.jobs.containsKey(p),"one reserved");
        s.plan(Collections.<Segments.Part>emptyList(),f,50);
        for(int i=0;i<20;i++)s.poll(i+1000);
        ok(c.edge&&s.downloads==downloads,"no edge loop");
        s.close();ok(root.list().length==0,"cache flushed");
    }
    static void blocked(int i)throws Exception{
        Control c=new Control(i,4);Fake f=new Fake();f.blocked=true;
        Segments s=new Segments(c,root,new AtomicLong());
        Segments.Part playing=part(0,false);
        ok(s.begin(playing)==null,"current owns first slot");
        s.plan(Arrays.asList(playing,part(1,false),part(2,false),part(3,false),part(4,false)),f,1);
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
        while(f.current.get()<3&&System.nanoTime()<deadline)Thread.sleep(1);
        ok(s.live()==4&&s.downloads==3&&!f.attempts.containsKey(playing),"4 distinct incl current");
        Segments.Job j=s.begin(part(1,false));ok(j!=null&&j.claimed,"inflight promoted");
        c.paused=true;s.poll(500);
        f.hold.countDown();j.awaitOpen();
        ok(j.read(new byte[4],0,4)==4,"pause protects foreground");
        s.finish(part(1,false),j);s.finish(playing,null);idle(s);
        ok(s.simultaneous<=4,"cap");s.close();ok(root.list().length==0,"pause/zap cleanup");
        for(int code:new int[]{403,429}){
            f=new Fake();f.code=code;f.ctrl=new Control(i,4);
            s=new Segments(f.ctrl,root,new AtomicLong());
            List<Segments.Part> l=Arrays.asList(part(1,false),part(2,false),part(3,false),part(4,false));
            s.plan(l,f,10);idle(s);
            for(int k=1;k<20;k++)s.plan(l,f,3000*k);
            ok(s.downloads<=3&&f.ctrl.denied&&f.current.get()==0,"denial stops work");
            s.close();ok(root.list().length==0,"denied cleanup");
        }
    }
    public static void main(String[] args)throws Exception {
        root=Files.createTempDirectory("voraz-qa").toFile();
        for(int i=0;i<12;i++){
            int before=checks;
            basic(i);serial(i,false);serial(i,true);multiple(i,false);multiple(i,true);blocked(i);
            System.out.println(Catalog.ID[i]+" PASS "+(checks-before));
        }
        for(int i:new int[]{6,8}){
            Control c=new Control(i,4);c.updateReserve(3,0);
            c.rate=i==6?6.374382091361149:5.2587250429646435;
            closeTo(c.refill(),i==6?175.2955075124:160.3911138104);
            System.out.println("R "+Catalog.ID[i]+" "+c.refill()+" Mbps");
        }
        System.out.println("PASS "+checks+" assertions. Xmx="+Runtime.getRuntime().maxMemory());
        root.delete();
    }
}
