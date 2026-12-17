package cristal.krystal;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;

public final class Checks {
    static int checks=0;
    static void check(boolean good,String why){checks++;if(!good)throw new AssertionError(why);}
    static ByteBuffer pixels(int r,int g,int b){
        ByteBuffer v=ByteBuffer.allocate(Scene.N*4);
        for(int i=0;i<Scene.N;i++)v.put((byte)r).put((byte)g).put((byte)b).put((byte)255);
        v.flip();return v;
    }
    public static void main(String[] args)throws Exception{
        byte[] table=Files.readAllBytes(Paths.get(args[0]));
        check(table.length==Governor.LENGTH,"length");
        int i=0;
        for(int m=0;m<6;m++)for(int f=0;f<128;f++)for(int s=0;s<2;s++)
        for(int heat=0;heat<2;heat++)for(int cost=0;cost<3;cost++)for(int prev=0;prev<128;prev++){
            int x=Governor.lookup(table,m,f,s,heat,cost,prev);
            check(x==(table[i++]&255) && x==Governor.lookup(table,m,f,s,heat,cost,prev),"address");
            check((x&128)==0&&(x&48)!=48,"SDR only, no double sharpen");
            check((x&32)==0||m==3,"detail only");
            check((x&64)==0||m==2,"sport only");
            check((x&1)==0||(f&16)==0,"no clean on turf");
            check((x&36)==0||heat+cost==0,"guard heavy modes");
            check(x==0||m!=0 && (m!=5 || (f&64)!=0),"base untouched");
            check((x&8)==0||s==1,"native");
        }
        System.out.println("PASS "+i+" LUT entries, eight checks each");
        check(Governor.lookup(null,1,1,0,0,0,1)==0,"missing");
        check(Governor.lookup(new byte[12],1,1,0,0,0,1)==0,"truncated");
        check(Governor.can(3840,2160,3840,2160),"4k native");
        check(Governor.can(622,350,3840,2160),"350p");
        check(!Governor.can(620,349,3840,2160),"below 350p");
        check(!Governor.can(3841,2160,3840,2160),"width");
        check(Governor.can(1920,1080,3840,2160),"1080");
        check(!Governor.can(100,100,9000,4800),"ram");
        check(Governor.bound(60,14000000)==13300000,"60");
        check(Governor.bound(30,27000000)==26000000,"30");
        check(Governor.bound(50,16000000)==16000000,"50");
        check(Governor.bound(120,6600000)==6600000,"120");
        check(Governor.bound(Float.NaN,27000000)==0,"unknown");
        Governor v=new Governor();
        for(int phase=0;phase<3;phase++){
            v.reset();
            if(phase>0)for(int j=0;j<48;j++)v.measure(phase==1?5300000L:50000000L);
            check(v.p95==(phase==0?-1:phase==1?5300000L:50000000L),"real cost or absent");
            for(int heat=-1;heat<=6;heat++)for(float fps:new float[]{0,24,25,30,50,60,120})
            for(int flag=0;flag<128;flag++)for(int scale=0;scale<2;scale++){
                boolean up=scale>0;
                int expected=Governor.liveMask(Governor.lookup(table,4,flag,scale,0,0,0),flag,0,0,0);
                int actual=v.decide(table,6,flag,true,up,heat,true,true,fps,14000000);
                check(actual!=0 && (actual&16)!=0,"live always active");
                check((actual&8)==scale*8,"geometry");
                check((actual&~31)==0 && (expected&16)!=0,"live capabilities");
                check((flag&16)==0||(actual&1)==0,"grass");
                check(v.decide(table,3,flag,true,up,heat,true,false,fps,0)!=0,"detail high fps");
                check(v.decide(table,4,flag,true,up,heat,true,false,fps,0)!=0,"max high fps");
            }
        }
        v.reset();
        check(v.decide(table,6,3,false,false,0,false,false,60,14000000)==0,"first scene pending uses contour");
        check(v.decide(table,6,3,false,false,0,true,false,60,14000000)!=0,"first valid scene");
        check(v.decide(table,1,17,true,false,0,true,false,30,27000000)==0,"grass uses contour");
        check(v.decide(table,5,1,true,false,0,true,false,30,27000000)==0,"auto strong signal uses contour");
        check((v.decide(table,5,65,true,false,0,true,false,30,27000000)!=0)==Governor.AUTO_RELEASED,"auto predicate");
        check(v.decide(table,0,3,true,false,0,true,false,60,14000000)==0,"explicit normal");
        v.measure(null);check(v.p95==-1,"missing invalidates telemetry");
        DeviceCosts costs=new DeviceCosts();
        for(int j=0;j<14;j++)costs.accept(16,6800000L);
        check(costs.p95(16)==-1,"exclude three pending draws");
        costs.accept(16,6800000L);
        check(costs.p95(16)==6800000L&&costs.p95(32)==-1,"independent tiers");
        costs.clear();check(costs.p95(16)==-1,"clear device costs");
        Scene e=new Scene();
        e.accept(pixels(128,128,128),false);check(e.flags==0&&e.grain==0&&!e.cut,"gray");
        e.accept(pixels(0,195,22),true);check((e.flags&80)==80,"green");
        e.accept(pixels(4,4,4),false);check(e.cut&&(e.flags&2)>0,"cut and dark");
        e.clear();e.accept(pixels(245,245,245),false);check(!e.cut&&e.known,"new session");
        for(int raw=0;raw<128;raw++)for(int flag=0;flag<128;flag++){
            int safe=Governor.liveMask(raw,flag,0,0,50f);
            check((safe&~raw)==0 && (safe&96)==0,"live sports and detail manual, scene selection");
            check((flag&16)==0||(safe&1)==0,"no turf cleaning");
            check(Governor.liveMask(raw,flag,2,2,25f)==safe,"sensor invariance");
        }
        System.out.println("PASS "+checks+" checks, AUTO="+Governor.AUTO_RELEASED+"; bytes 1080→2160="+Governor.bytes(1920,1080,3840,2160));
    }
}
