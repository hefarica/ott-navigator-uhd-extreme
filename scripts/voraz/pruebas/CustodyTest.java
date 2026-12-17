package cristal.voraz;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

/** Offline byte custody and event contract. Does not open a provider connection. */
public final class CustodyTest {
    private static int tests;
    private static void check(boolean b,String text){
        if(!b)throw new AssertionError(text);
        tests++;
    }
    private static Control.Book book(Control c){
        Control.Book b=c.ledger.snapshot();
        check(b.balance()==0,"missing bytes");
        check(b.disk>=0&&b.inflight>=0&&b.pending>=b.disk&&b.stored>=b.pending,"nonnegative inventory");
        return b;
    }
    private static void sample(Control c,int tick,long received,long served,long pos,double ram,double queue,boolean request){
        c.sample(tick*1000L,received,served,pos,ram,queue,true,1,8,0,request);
        check(c.reserve==ram,"playable");
    }
    private static void decisions(){
        Control c=new Control(2,4);c.configure(24,48,6);
        check(c.target()==24&&c.max()==48,"profile");
        check(c.tune(60,.25,3.5,.35)&&c.batch()==21&&c.factor(1000)==3.5&&c.abr(1000)==.35,"tune");
        check(!c.tune(0,.25,6,0)&&!c.tune(6,Double.NaN,6,0),"bad tune");
        c.configure(24,12,6);check(c.max()==48,"bad profile");
        for(int i=0;i<8;i++){
            sample(c,i,i*1000000L,0,i*1000L,20-i,i,false);
            check(!c.ready(i*1000L)&&c.flow==0&&!c.demand,"cache ingestion without demand");
        }
        c.clearFlow();
        for(int i=0;i<=7;i++)sample(c,i,i*1000000L,i*1000000L,i*1000L,10-i,4,true);
        check(c.flow==2&&c.endDeltaMs==0&&c.output==8&&c.delivered==8,"delivery without playable samples");
        check(c.ready(7000)&&!c.ready(9000),"ready and expiry");
        check(c.take(7010)&&!c.take(7020),"only one signal");
        c.clearFlow();
        for(int i=0;i<=6;i++)sample(c,i,i*1000000L,i*1000000L,i*1000L,8-i,1,true);
        check(!c.take(6000),"no budget reset on baseline");
        c=new Control(2,4);
        sample(c,0,0,0,0,1,0,true);
        sample(c,1,1000000,0,1000,.05,1,true);
        sample(c,2,2000000,0,1000,.05,2,true);
        check(c.flow==3&&c.ready(2000)&&c.output==0&&c.reserve==.05,"queue blocked");
        c.pause(true);check(!c.take(2010),"pause");
        c.pause(false);check(!c.take(2020),"resume fresh");
        for(int i=3;i<10;i++)sample(c,i,i*1000000L,0,i*1000L,10-i,i,true);
        c.block(9001,"HTTP_429",true);
        check(!c.take(9010)&&c.parallel(99999,false)==1,"no request after denial");
        c=new Control(2,1);
        for(int i=0;i<8;i++)sample(c,i,0,0,i*1000L,8-i,0,true);
        check(c.flow==1&&!c.take(7000)&&"NO_INPUT".equals(c.state),"upstream gap independent");
        sample(c,8,0,0,0,8,0,true);check(c.flow==0,"seek");
        c.retarget(8);check(c.target()==180&&c.observedAt()<0&&!c.ready(9000),"profile reset");
        for(int i=0;i<8;i++)sample(c,i,i*1000000L,i*1000000L,0,.05,0,true);
        check(!c.take(7000),"startup is not a prior live session");
        for(int i=8;i<16;i++)sample(c,i,i*1000000L,i*1000000L,i*1000L,6,0,true);
        check(c.flow==0&&!c.take(15000),"normal playback");
    }
    private static void serial(File root,boolean fail)throws Exception{
        Control c=new Control(2,4);
        AtomicLong rx=new AtomicLong(),tx=new AtomicLong();
        Bench.Counter raw=new Bench.Counter(2*Store.PAGE+411);
        Serial s=new Serial(raw,c,fail?new File(root,"missing"):root,rx,tx);
        byte[] b=new byte[1024];long first=s.read(b,0,b.length);
        long end=System.nanoTime()+3000000000L;
        while(s.size()==0&&System.nanoTime()<end)Thread.sleep(1);
        Control.Book q=book(c);
        check(first==b.length&&q.served==first&&q.pending>0,"TS stage");
        check((q.disk==0)==fail,"fallback accounted separately");
        check(q.recv.id==q.store.id&&q.serve.id==q.recv.id&&q.serve.end==first,"TS ranges");
        check(q.recv.seq<0&&q.recv.ns>0&&q.serve.ns>0&&q.store.ns>0,"no fake manifest");
        check(s.read(b,0,b.length)==1024,"drain one KiB");
        s.close();
        Control.Book done=book(c);
        check(done.pending==0&&done.inflight==0&&done.discarded>0,"cancellation");
        check(done.served==tx.get()&&done.serve.start==1024&&done.serve.end==2048,"delivery offsets");
        check(raw.max.get()==1&&root.list().length==0,"one body, no files");
    }
    private static void segments(File root)throws Exception{
        Control c=new Control(6,4);
        Segments s=new Segments(c,root,new AtomicLong());
        Bench.Fake source=new Bench.Fake();
        Segments.Part p=new Segments.Part("a",0,4,2,44),q=new Segments.Part("b",0,4,2,45);
        s.plan(Arrays.asList(p,q),source,10);Bench.idle(s);
        check(s.inventory().bytes==8&&s.queued()==4,"contiguous segments");
        Control.Book before=book(c);
        check(before.received==8&&before.disk==8&&before.stored==8&&before.served==0,"HLS ledger");
        Segments.Job j=s.begin(p);j.awaitOpen();
        check(j.read(new byte[3],0,3)==3,"partial promotion");
        check(s.inventory().bytes==0&&s.queued()==0,"contiguity gap");
        Control.Book mid=book(c);
        check(mid.pending==5&&mid.serve.seq==44&&mid.serve.start==0&&mid.serve.end==3,"segment sequence");
        s.finish(p,j);s.close();
        Control.Book after=book(c);
        check(after.discarded==5&&after.pending==0&&after.served==3&&after.discardEvents==2,"exact discard");
        check(root.list().length==0,"segment cleanup");
    }
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("custody-").toFile();
        try{decisions();serial(root,false);serial(root,true);segments(root);}
        finally{root.delete();}
        System.out.println("PASS "+tests+" custody, profile, flow and recovery checks");
    }
}
