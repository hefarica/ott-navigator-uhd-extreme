package cristal.voraz;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

// Standalone host tests against the exact classes that are compiled into the app.
public final class PruebaCarga {
    static int checks;
    static long bytes;
    static void ok(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    static final class Input implements Raw{
        int pos,chunk;
        final byte[] data;
        int concurrent,high,failAt=-1;
        boolean zero;
        volatile boolean stopAfterFirst;
        final CountDownLatch blocked=new CountDownLatch(1),go=new CountDownLatch(1);
        Input(int n,int block){data=new byte[n];new Random(n).nextBytes(data);chunk=block;}
        @Override public int upstreamRead(byte[] out,int at,int len)throws IOException{
            synchronized(this){high=Math.max(high,++concurrent);}
            try{
                if(pos>=data.length)return -1;
                if(failAt>=0&&pos>=failAt)throw new IOException("fixture");
                if(stopAfterFirst&&pos>0){
                    blocked.countDown();
                    try{if(!go.await(5,TimeUnit.SECONDS))throw new IOException("timeout");}
                    catch(InterruptedException ex){throw new InterruptedIOException();}
                }
                int n=Math.min(Math.min(len,chunk),data.length-pos);
                if(zero)return 0;
                System.arraycopy(data,pos,out,at,n);pos+=n;return n;
            }finally{synchronized(this){concurrent--;}}
        }
    }
    static void await(Serial lane,int wanted)throws Exception{
        long end=System.nanoTime()+2_000_000_000L;
        while(lane.size()<wanted&&System.nanoTime()<end)Thread.sleep(1);
        ok(lane.size()==wanted,"expected "+wanted+", staged "+lane.size());
    }
    static final class Feed {
        final Control control;
        final Input src;
        final AtomicLong rx=new AtomicLong(),tx=new AtomicLong();
        final Serial lane;
        final File root;
        byte[] out;
        int written;
        Feed(int n,int block,int profile,boolean disk)throws IOException {
            root=Files.createTempDirectory("cristal-923-").toFile();
            control=new Control(profile,4);src=new Input(n,block);
            lane=new Serial(src,control,disk?root:null,rx,tx);
            out=new byte[n+64];
        }
        int take(int len)throws IOException{
            int n=lane.read(out,written,Math.min(len,out.length-written));
            if(n>0)written+=n;
            Control.Book b=control.ledger.snapshot();
            ok(b.balance()==0&&b.disk<=b.pending&&b.disk>=0,"ledger");
            return n;
        }
        void drain()throws Exception{
            int n;
            while((n=take(13007))>0){}
            ok(n==-1,"EOF");
            verify();
            ok(take(1)==-1,"EOF repeats");
            bytes+=written;
        }
        void verify(){
            ok(written==src.data.length,"byte count");
            ok(Arrays.equals(src.data,Arrays.copyOf(out,written)),"FIFO");
            ok(rx.get()==written&&tx.get()==written&&src.high==1,"one reader and no amplification");
            ok(lane.hotReceived()==lane.hotServed()&&lane.hotHigh()<=lane.hotCapacity(),"RAM cap");
            Control.Book b=control.ledger.snapshot();
            ok(b.pending==0&&b.disk==0&&b.balance()==0&&b.inflight==0&&b.discarded==0,"drained");
        }
        void close(){
            lane.close();lane.close();
            ok(root.list().length==0&&root.delete(),"temporary pages removed");
        }
    }
    static void exercise()throws Exception{
        for(int i=0;i<Catalog.ID.length;i++){
            Feed f=new Feed(220123,4197,i,true);
            f.control.configure(12,24,4);
            ok(f.take(188)==188,"initial prefix");
            await(f.lane,f.src.data.length-188);
            ok(f.lane.readyBytes()==f.src.data.length-188&&f.lane.diskReceived()==0,"hot interval");
            ok(f.root.list().length==0,"no files");
            ok(f.control.parallel(0,true)==1,"TS serial");
            f.drain();f.close();
        }
        Feed f=new Feed(3420021,65536,2,true);
        f.take(188);
        await(f.lane,f.src.data.length-188);
        long disk=f.control.ledger.snapshot().disk;
        ok(disk==f.src.data.length-188-262144&&f.lane.readyBytes()==262144,"spill");
        f.take(16004);
        ok(f.control.ledger.snapshot().disk==disk,"RAM prefix before disk suffix");
        f.drain();f.close();
        // A failed disk append keeps all bytes in their original position.
        f=new Feed(1100027,65536,4,false);
        f.take(188);await(f.lane,5*65536);
        ok(f.control.limited&&f.lane.diskReceived()==0,"preserve overflow on storage failure");
        f.drain();f.close();
        f=new Feed(2000000,65536,6,true);f.src.stopAfterFirst=true;
        f.take(188);ok(f.src.blocked.await(1,TimeUnit.SECONDS),"producer blocked");
        ok(f.lane.readyBytes()==0,"secondary read sees no ready payload");
        f.src.go.countDown();f.drain();f.close();
        f=new Feed(1000000,65536,2,true);f.take(188);await(f.lane,999812);
        f.close();
        Control.Book b=f.control.ledger.snapshot();
        ok(b.balance()==0&&b.discarded==999812&&b.served==188&&b.pending==0&&b.disk==0,"cancel");
        try{f.take(188);throw new AssertionError("read after close");}catch(InterruptedIOException expected){}
        f=new Feed(1000000,65536,2,true);f.src.failAt=188+3*65536;
        f.take(188);await(f.lane,3*65536);
        try{while(f.take(188)>0){}throw new AssertionError("lost IO failure");}
        catch(IOException expected){ok(f.written==f.src.failAt,"deferred failure");}
        f.close();
        for(int i=0;i<6;i++){
            f=new Feed(4_300_193+i,2801+i*3002,2,true);
            f.take(188);f.drain();f.close();
        }
    }
    static void windows(){
        Control c=new Control(2,4);c.configure(12,24,4);c.demand=true;
        ok(c.pollMs(5999,0)==500 && c.pollMs(6000,0)==1000,"startup window");
        c.updateReserve(12,0);
        ok(c.full&&c.refillGapMs()==500,"target");
        c.updateReserve(11.501,0);ok(c.full,"hysteresis");
        c.updateReserve(11.5,0);ok(!c.full,"refill after 500 ms");
        c.updateReserve(0,12);
        ok(c.full&&c.reserve==0&&c.inventory==12,"queue is not playable");
        c.configure(6,12,1);ok(c.refillGapMs()==250,"short profile");
        c.configure(9,18,4);ok(c.refillGapMs()==375,"medium profile");
        c.configure(180,360,4);ok(c.refillGapMs()==500,"long profile");
        c.visualLead=180;ok(c.refillGapMs()==320,"visual lead");
        c.visualLead=750;ok(c.refillGapMs()==250,"bounded lead");
        c.updateReserve(0,0);
        c.block(100,"HTTP_429",true);
        ok(!c.burst(99999)&&c.parallel(99999,false)==1&&c.pollMs(200,0)==1000,"respect refusal");
        c=new Control(2,4);c.demand=true;c.pause(true);
        ok(c.pollMs(200,0)==1000&&!c.burst(200),"pause");
    }
    public static void main(String[] args)throws Exception{
        windows();exercise();
        System.out.println("PASS checks="+checks+" profiles="+Catalog.ID.length+" bytes_integrity="+bytes);
    }
}
