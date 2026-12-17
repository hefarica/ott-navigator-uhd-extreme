package com.hfrc.ottnavigator.lab;

import org.json.JSONObject;
import org.json.JSONArray;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/** Resolución conservadora de la política. El documento externo conserva la verificación del APK completo. */
public final class LabBoot {
    public static final class Profile {
        public final String id;
        public final int height, denoiseMilli, detailMilli;
        public final double fps, bufferSeconds;
        private Profile(String id, JSONObject p, JSONObject contour, double global) throws Exception {
            this.id = id;
            if(!id.equals(p.opt("id"))) throw new IllegalArgumentException();
            JSONObject truth = p.getJSONObject("source_truth");
            String[] dimensions = truth.getString("declared_resolution").split("x");
            height = Integer.parseInt(dimensions[1]);
            fps = truth.getDouble("declared_fps");
            bufferSeconds = Math.min(global,p.getJSONObject("_lab_bulletproof").getDouble("buffer_effective_s_lab"));
            denoiseMilli = contour == null ? 0 : contour.getInt("denoiseMilli");
            detailMilli = contour == null ? 0 : contour.getInt("detailMilli");
            if(height<=0 || !(fps>0 && fps<=240) || !(bufferSeconds>0 && bufferSeconds<=360)
                    || denoiseMilli<0 || denoiseMilli>450 || detailMilli<0 || detailMilli>250)
                throw new IllegalArgumentException();
        }
    }
    public static final class Resolved {
        public final boolean labActive;
        public final String reason;
        public final Anatomy anatomy;
        public final List<String> containers, codecs;
        public final double bufferSeconds;
        public final int lutCombo;
        public final LabBulletproof.Loaded loaded;
        public final Map<String,Profile> profiles;
        Resolved(boolean active,String why,Anatomy a,List<String> c,List<String> k,double b,int combo,
                 LabBulletproof.Loaded l,Map<String,Profile> map) {
            labActive=active; reason=why; anatomy=a; containers=Collections.unmodifiableList(c);
            codecs=Collections.unmodifiableList(k); bufferSeconds=b; lutCombo=combo; loaded=l;
            profiles=Collections.unmodifiableMap(map);
        }
        public boolean llAllowed() { return containers.contains("ll_hls"); }
        public Profile profile(String id) { return profiles.get(id); }
        public Profile profile(int height,double fps) {
            if(height<=0) return null;
            Profile best=null;
            double score=Double.POSITIVE_INFINITY;
            for(Profile p:profiles.values()) {
                double distance=Math.abs((double)height-p.height)*1000
                    + (fps>0 && fps<=240 ? Math.abs(fps-p.fps):0);
                if(distance<score || (distance==score && best!=null && p.id.compareTo(best.id)<0)) {
                    best=p; score=distance;
                }
            }
            return best;
        }
    }
    private LabBoot() {}

    public static Resolved boot(AnatomySource src,InputStream lab4,InputStream lut) {
        Anatomy a = new Anatomy();
        try {
            a = AnatomySelfScan.scan(src);
            if(a.apkSha256==null || !a.apkSha256.matches("[a-fA-F0-9]{64}")) return fallback(a,"SHA del APK ausente");
            LabBulletproof.Loaded loaded = LabBulletproof.load(lab4,lut,a.apkSha256);
            return resolve(a,loaded,null,false);
        } catch(Exception | LinkageError bad) { return fallback(a,"Política externa incompatible"); }
    }

    /** Entrada separada reservada para la instalación verificada mediante PackageManager. */
    static Resolved signed(Anatomy a,byte[] lab4,byte[] lut,byte[] contours,byte[] identity) {
        try {
            JSONObject proof=new JSONObject(LabBulletproof.asString(identity));
            if(!LabIdentity.valid(a,proof,lab4,lut,contours)) return fallback(a,"Identidad o huellas incompatibles");
            JSONObject c=new JSONObject(LabBulletproof.asString(contours));
            if(!LabIdentity.LAB.equals(c.opt("baseSha256"))) return fallback(a,"Base de contornos incompatible");
            LabBulletproof.Loaded l=LabBulletproof.load(new ByteArrayInputStream(lab4),new ByteArrayInputStream(lut),LabIdentity.BASE);
            return resolve(a,l,c.getJSONArray("profiles"),true);
        } catch(Exception | LinkageError bad) { return fallback(a,"Recursos LAB 4 incompatibles"); }
    }
    private static boolean allow(LabBulletproof.Loaded l,String key) {
        JSONObject gate=l.gates()==null?null:l.gates().optJSONObject(key);
        return gate!=null && gate.has("value") && (gate.isNull("value") || Boolean.TRUE.equals(gate.opt("value")));
    }
    private static Resolved resolve(Anatomy a,LabBulletproof.Loaded l,JSONArray contours,boolean signed) throws Exception {
        if(!l.valid) return fallback(a,l.reason);
        if(l.gates()==null) return fallback(a,"Sin reglas LAB");
        boolean hevc = a.hevcDecoder && allow(l,LabBulletproof.G_HEVC);
        boolean ten = hevc && a.hevc10bit && allow(l,LabBulletproof.G_HEVC10);
        boolean hdr = ten && a.hdrPassthrough && allow(l,LabBulletproof.G_HDR);
        boolean ll = a.llParserPresent && (signed || Boolean.TRUE.equals(l.gate(LabBulletproof.G_LL)));
        boolean marks = a.chainMarksPresent && (signed || Boolean.TRUE.equals(l.gate(LabBulletproof.G_CHAIN)));
        int combo=EdgeLut.combo(hevc,ten,hdr,ll,a.fmp4Extractor,a.dashSource,a.hlsSource,marks);
        List<String> containers=l.engine().routes(combo,a.selectorPresent,a.tsExtractor,signed);
        if(containers.isEmpty()) return fallback(a,"Sin ruta de entrega verificada");
        List<String> available=new ArrayList<>();
        if(hevc) available.add("hvc1");
        if(a.av1Decoder) available.add("av01");
        if(a.avcDecoder) available.add("avc1");
        double buffer=l.effectiveBufferSeconds(10);
        if(!(buffer>0 && buffer<=360)) return fallback(a,"Reserva LAB inválida");
        Map<String,Profile> map=new LinkedHashMap<>();
        JSONObject entries=l.manifest.optJSONObject("profiles");
        if(entries!=null) {
            for(int i=0;i<12;i++) {
                String id="P"+(i/2)+(i%2==0?"":".5");
                JSONObject c=contours==null?null:contours.getJSONObject(i);
                if(c!=null && !id.equals(c.opt("id"))) return fallback(a,"Orden de perfiles incompatible");
                map.put(id,new Profile(id,entries.getJSONObject(id),c,buffer));
            }
        }
        if(signed && map.size()!=12) return fallback(a,"Perfiles incompletos");
        return new Resolved(true,"LAB 4 activo",a,containers,l.engine().orderCodecs(available),buffer,combo,l,map);
    }
    static Resolved fallback(Anatomy a,String why) {
        if(a==null) a=new Anatomy();
        List<String> codecs=new ArrayList<>();
        if(a.hevcDecoder) codecs.add("hvc1");
        if(a.av1Decoder) codecs.add("av01");
        if(a.avcDecoder) codecs.add("avc1");
        return new Resolved(false,why,a,Collections.singletonList("mpeg_ts"),codecs,10,-1,null,Collections.emptyMap());
    }
}
