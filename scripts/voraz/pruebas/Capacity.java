package cristal.voraz;
import java.nio.file.Files;
import java.io.File;
import java.util.zip.CRC32;
import java.util.Arrays;

/** Fill and drain a complete nominal disk reserve per profile, with a 32 MiB JVM heap. */
public final class Capacity {
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("capacity-").toFile();
        byte[] buf=new byte[65536];
        long total=0;
        try{
            for(int i=0;i<Catalog.ID.length;i++){
                Control c=new Control(i,4);
                long size=c.bytes(c.target());
                if(root.getUsableSpace()<size+Store.HEADROOM+Store.PAGE)throw new Exception("insufficient test space");
                Store s=new Store(root);CRC32 write=new CRC32(),read=new CRC32();
                try{
                    int page=0;
                    for(long remaining=size;remaining>0;){
                        int n=(int)Math.min(remaining,buf.length);
                        Arrays.fill(buf,(byte)(page++*31));
                        s.append(buf,n);write.update(buf,0,n);remaining-=n;
                    }
                    if(s.size()!=size)throw new AssertionError("quantity");
                    long drained=0;
                    while(s.size()>0){
                        int n=s.read(buf,0,buf.length);
                        if(n<=0)throw new AssertionError("stopped");
                        read.update(buf,0,n);drained+=n;
                    }
                    if(size!=drained||write.getValue()!=read.getValue())throw new AssertionError("integrity");
                }finally{s.close();}
                if(root.list().length!=0)throw new AssertionError("orphan");
                total+=size;
                System.out.println(Catalog.ID[i]+" PASS "+size+" bytes CRC32="+Long.toHexString(read.getValue()));
            }
        }finally{root.delete();}
        System.out.println("PASS bytes="+total+" Xmx="+Runtime.getRuntime().maxMemory());
    }
}
