package cristal.voraz;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.Locale;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.LockSupport;

/** Local TCP paced source, actual wire counters, simulated 10 Mbps clock and initial 8 s reserve. */
public final class Loop {
    static final long SEC=1000000000L;
    static void until(long ns) {
        for(long delta;(delta=ns-System.nanoTime())>0;)LockSupport.parkNanos(delta);
    }
    public static void main(String[] args)throws Exception {
        final File dir=Files.createTempDirectory("voraz-loop-").toFile();
        final AtomicReference<Throwable> failure=new AtomicReference<>();
        final AtomicLong received=new AtomicLong(),sent=new AtomicLong();
        Control c=new Control(6,4);
        InetAddress host=InetAddress.getLoopbackAddress();
        try(ServerSocket server=new ServerSocket(0,1,host);
            Socket client=new Socket(host,server.getLocalPort());Socket origin=server.accept()){
            final long start=System.nanoTime()+150000000L;
            final InputStream input=client.getInputStream();
            Serial ts=new Serial(new Raw(){
                public int upstreamRead(byte[] b,int a,int n)throws IOException{return input.read(b,a,n);}
            },c,dir,received,sent);
            Thread source=new Thread(()->{
                try(OutputStream stream=origin.getOutputStream()){
                    byte[] payload=new byte[62500];
                    for(int tick=0;tick<1200;tick++){
                        until(start+tick*SEC/40+SEC/80);
                        stream.write(payload,0,tick<400?18750:tick<800?62500:31250);
                    }
                }catch(Throwable ex){failure.set(ex);}
            });
            Thread consumer=new Thread(()->{
                try{byte[] b=new byte[8000];while(ts.read(b,0,b.length)>=0){}}
                catch(Throwable ex){failure.set(ex);}
            });
            source.start();consumer.start();until(start);
            double[] speeds=new double[3];int boosts=0;
            c.sample(0,0,0,0,8,0,true,1,10,0);
            System.out.println("second,interval_ms,wire_bytes,ingress_mbps,consumption_mbps,model_ram_s,spool_s,model_total_s,refill_mbps,serial_readers,ahead,action");
            long previous=0;
            for(int i=1;i<=30;i++){
                until(start+i*SEC);
                long now=(System.nanoTime()-start)/1000000;
                long wire=received.get(),media=sent.get();
                double ram=8+media/1250000.0-now*.001;
                c.sample(now,wire,media,now,ram,ts.duration(),true,1,10,0);
                if(c.delivered<0 || c.parallel(now,true)!=1 || Math.abs(c.rate-10)>.01)throw new AssertionError("clock");
                speeds[(i-1)/10]+=c.delivered/10;
                if(i<=10&&c.ahead()==10&&c.cause.equals("DEFICIT"))boosts++;
                System.out.printf(Locale.ROOT,"%d,%d,%d,%.6f,%.6f,%.5f,%.5f,%.5f,%.4f,%d,%d,%s%n",
                    i,now-previous,wire,c.delivered,c.rate,c.ram,c.disk,c.reserve,c.refill(),c.parallel(now,true),c.ahead(),c.cause);
                previous=now;
            }
            source.join(2500);consumer.join(2500);ts.close();
            if(failure.get()!=null)throw new AssertionError(failure.get());
            if(source.isAlive()||consumer.isAlive()||!dir.delete()||boosts<9||
                received.get()!=45000000L||sent.get()!=received.get())throw new AssertionError("reader / adaptation");
            double[] intended={6,20,10};
            for(int k=0;k<3;k++)if(Math.abs(speeds[k]-intended[k])>.35)throw new AssertionError("paced wire");
            System.err.printf(Locale.ROOT,"PASS TCP 3 x 10 s, ingress %.4f / %.4f / %.4f Mbps, %d bytes, %d/10 reinforced%n",
                speeds[0],speeds[1],speeds[2],received.get(),boosts);
        }
    }
}
