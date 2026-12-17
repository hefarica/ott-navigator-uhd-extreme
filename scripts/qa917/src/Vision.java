package cristal.krystal;

import org.json.JSONArray;
import org.json.JSONObject;
import cristal.metadata.CristalMetadata.Profile;
import cristal.metadata.CristalMetadata.Weights;

/** Render-local, bounded image controls. Verified assets load outside the GL thread. */
final class Vision {
    private static final float[] MAX={.5f,.6f,.15f,.2f};
    static final class Bank {
        final VisualScript script;
        final String[] ids=new String[12];
        final float[] levels=new float[12];
        final float[][][] curves=new float[12][5][4];
        final double[] bands=new double[5];
        Bank(byte[] json,byte[] bin) throws Exception {
            JSONObject root=new JSONObject(new String(json,"UTF-8"));
            JSONArray rows=root.getJSONArray("profiles"),scales=root.getJSONArray("scales");
            if(root.getInt("schema")!=1||rows.length()!=12||scales.length()!=5)throw new IllegalArgumentException();
            for(int r=0;r<5;r++){
                bands[r]=scales.getDouble(r);
                if(!(bands[r]>=(r==0?1:bands[r-1]+.01)&&bands[r]<=99))throw new IllegalArgumentException();
            }
            for(int i=0;i<12;i++){
                JSONObject o=rows.getJSONObject(i);
                ids[i]=o.getString("id");
                levels[i]=(float)o.getDouble("intensity");
                if(!ids[i].equals("P"+(i/2)+(i%2==0?"":".5"))||!(levels[i]>=0&&levels[i]<=1))throw new IllegalArgumentException();
                JSONArray matrix=o.getJSONArray("weights");
                if(matrix.length()!=5)throw new IllegalArgumentException();
                for(int j=0;j<5;j++){
                    JSONArray v=matrix.getJSONArray(j);
                    if(v.length()!=4)throw new IllegalArgumentException();
                    for(int k=0;k<4;k++){
                        float f=(float)v.getDouble(k);
                        if(!(f>=0&&f<=MAX[k]))throw new IllegalArgumentException();
                        curves[i][j][k]=f;
                    }
                }
            }
            script=new VisualScript(bin);
        }
    }
    private static volatile Bank bank;
    static void load(byte[] data,byte[] binary)throws Exception{bank=new Bank(data,binary);}
    private final float[] input=new float[12],next=new float[4];
    final float[] weights=new float[4];
    private String profile;
    private Profile source;
    private int appliedMode=-1;
    private int advice=-1,updates,band=-1;
    private double factor;
    void clear(){profile=null;source=null;appliedMode=-1;updates=0;band=-1;advice=-1;}
    boolean ready(String name){return profile!=null&&profile.equals(name);}
    boolean ready(String name,Profile imported,int mode){
        return ready(name)&&source==imported&&appliedMode==mode;
    }
    void update(String name,int w,int h,int ow,int oh,Scene s,int mode){
        update(name,w,h,ow,oh,s,mode,null);
    }
    void update(String name,int w,int h,int ow,int oh,Scene s,int mode,Profile imported){
        Bank b=bank;
        if(b==null||mode<1||mode>5||!s.known||w<1||h<1||ow<w||oh<h){clear();return;}
        int idx=0;
        if(imported==null){
            while(idx<12&&!b.ids[idx].equals(name))idx++;
            if(idx==12){clear();return;}
        }
        double scale=Math.sqrt(((double)ow*oh)/((double)w*h));
        int j=0;
        while(j<5&&scale>(imported==null?b.bands[j]:imported.weights.get(j).scale)+1.0e-9)j++;
        if(j==5){clear();return;}
        boolean fresh=!ready(name,imported,mode)||s.cut||j!=band;
        if(s.cut||profile!=null&&!ready(name))VisualAdvice.reset();
        VisualAdvice.sample(s.flags,s.grain,s.edges,s.movement,s.chroma,s.stationary,mode);
        int a=VisualAdvice.value();
        if(imported==null){
            input[0]=b.levels[idx]; System.arraycopy(b.curves[idx][j],0,input,1,4);
        }else{
            // The profile is immutable. Use the same CVP1 program and output limits.
            Weights row=imported.weights.get(j);
            input[0]=(float)imported.intensity;
            input[1]=(float)row.denoise;
            input[2]=(float)row.sharpen;
            input[3]=(float)row.vibrance;
            input[4]=(float)row.microcontrast;
        }
        input[5]=(float)s.grain;input[6]=(float)s.edges;input[7]=(float)s.movement;
        input[8]=(float)s.chroma;input[9]=(float)s.stationary;input[10]=mode;input[11]=a;
        b.script.apply(input,next);
        for(int k=0;k<4;k++){
            float f=next[k];
            if(!(f>=0&&f<=MAX[k])){clear();return;}
            // Scene cuts use the new controls immediately. Small fluctuations are damped.
            weights[k]=fresh||advice!=a?f:weights[k]+.25f*(f-weights[k]);
        }
        advice=a;factor=scale;band=j;profile=name;source=imported;appliedMode=mode;updates++;
    }
    void report(JSONObject x)throws Exception{
        x.put("operator",VisualAdvice.status()).put("script_updates",updates);
        x.put("advice_applied",advice).put("visual_profile",source==null?profile:source.id);
        x.put("visual_source",source==null?"BUILTIN":"JSON");
        if(profile!=null)x.put("ratio",factor).put("band",band)
            .put("denoise",weights[0]).put("sharp",weights[1])
            .put("vibrance",weights[2]).put("microcontrast",weights[3]);
    }
}
