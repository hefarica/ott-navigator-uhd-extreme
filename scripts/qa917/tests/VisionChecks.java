package cristal.krystal;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import org.json.JSONObject;
public final class VisionChecks {
    static int count;
    static void check(boolean ok){count++;if(!ok)throw new AssertionError("Control "+count);}
    static void synthetic(byte[] json,byte[] script)throws Exception{
        Vision.Bank bank=new Vision.Bank(json,script);
        Vision v=new Vision();
        Scene s=new Scene();s.known=true;s.seq=1;
        int[] widths={3840,2880,1920,1280,854},heights={2160,1620,1080,720,480};
        float[] max={.50f,.60f,.15f,.20f};
        for(int n=0;n<12;n++)for(int i=0;i<5;i++){
            String p=bank.ids[n];
            int w=widths[i],h=heights[i];
            s.cut=false;s.grain=2;s.movement=1;s.chroma=28;s.stationary=.01;s.edges=.08;
            v.clear();v.update(p,w,h,3840,2160,s,4);
            JSONObject record=new JSONObject();v.report(record);
            check(v.ready(p)&&record.getInt("band")==i);
            float[] before=v.weights.clone();
            s.cut=true;s.grain=20;s.movement=3;
            v.update(p,w,h,3840,2160,s,4);
            check(v.weights[0]>before[0]&&v.weights[1]<before[1]);
            for(int k=0;k<4;k++)check(v.weights[k]>=0&&v.weights[k]<=max[k]);
            float[] noisy=v.weights.clone();
            s.grain=1;s.cut=false;v.update(p,w,h,3840,2160,s,4);
            float middle=v.weights[0];s.cut=true;v.update(p,w,h,3840,2160,s,4);
            check(noisy[0]>middle&&middle>v.weights[0]);
            v.update(p,w,h,3840,2160,s,0);check(!v.ready(p));
            v.update("P7",w,h,3840,2160,s,2);check(!v.ready("P7"));
        }
        try{new Vision.Bank("{}".getBytes("UTF-8"),script);throw new AssertionError();}catch(Exception ok){check(true);}
        System.err.println("PASS "+count+" visual controls, 12 profiles × 5 scales, cuts, smoothing, bypass, invalid profile.");
    }
    public static void main(String[] args)throws Exception{
        Path base=Paths.get(args[0]);
        byte[] json=Files.readAllBytes(base.resolve("visual.json"));
        byte[] script=Files.readAllBytes(base.resolve("vision.bin"));
        Vision.load(json,script);
        if(args.length==1){synthetic(json,script);return;}
        // Synthetic 6 ms timer for an eligible 50 fps SDR window. Real rendered thumbnails.
        byte[] lut=Files.readAllBytes(base.resolve("policy.lut"));
        Governor gov=new Governor();
        Scene scene=new Scene();
        Vision v=new Vision();
        for(int i=0;i<24;i++)gov.measure(6000000L);
        byte[] b=new byte[Scene.N*4];
        DataInputStream in=new DataInputStream(System.in);
        for(int block=0;block<3;block++){
            in.readFully(b);
            scene.accept(ByteBuffer.wrap(b),false);
            v.update("P3",1920,1080,3840,2160,scene,Governor.MAX);
            for(int j=0;j<6;j++){
                int mask=gov.decide(lut,Governor.LIVE,scene.flags,scene.cut&&j==0,true,0,true,false,50f,16000000L);
                check((mask&100)==0);
                JSONObject o=new JSONObject();
                v.report(o);
                o.put("block",block).put("frame",j).put("mask",mask).put("flags",scene.flags)
                    .put("cut",scene.cut).put("motion",scene.movement).put("variance",scene.grain);
                System.out.println(o);
            }
        }
    }
}
