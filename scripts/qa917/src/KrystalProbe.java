package cristal.krystal;

import android.content.Context;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.util.zip.ZipFile;
import java.util.zip.ZipEntry;
import java.security.MessageDigest;

/** A single, linkable implementation. Seven dex files are inventoried, never class-shadowed. */
public final class KrystalProbe {
    private static volatile String status="PENDING";
    static volatile byte[] lut;
    static volatile String vs,fs;
    private static boolean started;
    public static String run(){return status;}
    private static byte[] asset(Context c,String name,int limit,String pin) throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(InputStream in=c.getAssets().open("qa917/"+name)){
            byte[] block=new byte[8192];
            int n;
            while((n=in.read(block))>0){
                if(out.size()+n>limit)throw new IllegalStateException("asset length");
                out.write(block,0,n);
            }
        }
        byte[] data=out.toByteArray();
        byte[] h=MessageDigest.getInstance("SHA-256").digest(data);
        for(int i=0;i<32;i++)if(Integer.parseInt(pin.substring(i*2,i*2+2),16)!=(h[i]&255))throw new IllegalStateException("digest");
        return data;
    }
    static synchronized void start(final Context c){
        if(started)return;
        started=true;
        new Thread(new Runnable(){
            @Override public void run(){
                try{
                    try(ZipFile z=new ZipFile(c.getApplicationInfo().sourceDir)){
                        for(int i=1;i<=7;i++){
                            ZipEntry e=z.getEntry(i==1?"classes.dex":"classes"+i+".dex");
                            if(e==null||e.getSize()<112||e.getCrc()<0)throw new IllegalStateException("dex");
                        }
                        if(z.getEntry("classes8.dex")!=null)throw new IllegalStateException("dex count");
                    }
                    byte[] data=asset(c,"policy.lut",Governor.LENGTH,Pins.POLICY);
                    if(data.length!=Governor.LENGTH)throw new IllegalArgumentException("lut");
                    vs=new String(asset(c,"base.vert",8192,Pins.VERTEX),"UTF-8");
                    fs=new String(asset(c,"adapt.frag",65536,Pins.FRAGMENT),"UTF-8");
                    asset(c,"visual.py",32768,Pins.SCRIPT);
                    Vision.load(asset(c,"visual.json",64000,Pins.VISUAL),asset(c,"vision.bin",64000,Pins.VM));
                    status="VISUAL_921_OK";
                    lut=data;
                }catch(Throwable ex){status="PROBE_"+ex.getClass().getSimpleName();}
            }
        },"Cristal917-Pins").start();
    }
}
