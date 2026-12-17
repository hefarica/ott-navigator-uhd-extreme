package cristal.voraz;

import java.io.*;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;

/** Run unchanged against the 923 baseline and 923AV variant.
 * The consumer takes one TS packet, then lets the same producer stage the rest.
 * This tests storage behavior, not channel start time or broadcaster bandwidth. */
public final class PruebaPrefijo {
    public static void main(String[] args) throws Exception {
        int starts=0, profiles=0, first=188;
        long rx=0, served=0, disk=0, staged=0, pending=0, residual=0;
        for(int i=0;i<Catalog.ID.length;i++){
            File root=Files.createTempDirectory("cristal-923-prefix-").toFile();
            byte[] bytes=new byte[220123], out=new byte[bytes.length];
            new Random(i).nextBytes(bytes);
            ByteArrayInputStream input=new ByteArrayInputStream(bytes);
            Control c=new Control(i,4);c.configure(12,24,4);
            AtomicLong wire=new AtomicLong(),sent=new AtomicLong();
            Serial lane=new Serial(input::read,c,root,wire,sent);
            try{
                int at=lane.read(out,0,first);
                if(at!=first)throw new AssertionError("first packet");
                long limit=System.nanoTime()+3_000_000_000L;
                while(lane.size()!=bytes.length-first && System.nanoTime()<limit)Thread.sleep(1);
                if(lane.size()!=bytes.length-first)throw new AssertionError("staging");
                Control.Book before=c.ledger.snapshot();
                starts+=root.list().length;disk+=before.disk;staged+=before.stored;pending+=before.pending;
                while(at<bytes.length){
                    int n=lane.read(out,at,Math.min(13007,bytes.length-at));
                    if(n<=0)throw new AssertionError("short output");
                    at+=n;
                }
                if(!Arrays.equals(bytes,out))throw new AssertionError("FIFO");
                Control.Book end=c.ledger.snapshot();
                if(end.balance()!=0||end.received!=end.served||end.discarded!=0)
                    throw new AssertionError("counter mismatch");
                rx+=end.received;served+=end.served;residual+=end.balance();profiles++;
            }finally{lane.close();if(!root.delete())throw new AssertionError("leftover");}
        }
        System.out.printf("profiles=%d first_bytes=%d received=%d delivered=%d staged=%d pending_before_drain=%d files=%d disk_before_drain=%d balance=%d%n",
                profiles,first,rx,served,staged,pending,starts,disk,residual);
    }
}
