package com.hfrc.ottnavigator.lab;

import org.json.JSONObject;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Intersección de ruta propuesta, compuertas verificadas, módulos y LUT. */
public final class PolicyEngine {
    private final JSONObject policy;
    private final EdgeLut lut;
    PolicyEngine(JSONObject root, EdgeLut lut) {
        JSONObject meta = root.optJSONObject("_meta");
        JSONObject embedded = meta == null ? null : meta.optJSONObject("apk_policy");
        policy = embedded == null ? root : embedded;
        this.lut = lut;
    }
    public boolean applies() { return policy.optJSONObject("playback") != null; }
    private boolean allows(String id) {
        JSONObject gates = policy.optJSONObject("gates");
        JSONObject gate = gates == null ? null : gates.optJSONObject(id);
        return gate != null && Boolean.TRUE.equals(gate.opt("value"));
    }
    public List<String> effectiveContainers(Boolean hevc, Boolean ll, Boolean fmp4, Boolean dash, Boolean hls) {
        return routes(EdgeLut.combo(Boolean.TRUE.equals(hevc),false,false,Boolean.TRUE.equals(ll),
                Boolean.TRUE.equals(fmp4),Boolean.TRUE.equals(dash),Boolean.TRUE.equals(hls),false),true,true,false);
    }
    List<String> routes(int combo, boolean selector, boolean ts, boolean verified923) {
        ArrayList<String> result = new ArrayList<>();
        JSONObject playback = policy.optJSONObject("playback");
        JSONArray ladder = playback == null ? null : playback.optJSONArray(verified923 ? "fallback_ladder" : "container_ladder_proposed");
        boolean hls = (combo & 2)!=0 && (verified923 || allows("hls_source"));
        boolean dash = (combo & 4)!=0 && (verified923 || allows("dash_source"));
        boolean fmp4 = (combo & 8)!=0 && (verified923 || allows(LabBulletproof.G_FMP4));
        boolean ll = (combo & 16)!=0 && (verified923 || allows(LabBulletproof.G_LL));
        if (ladder != null && selector && (verified923 || (allows(LabBulletproof.G_SELECTOR)
                && Boolean.TRUE.equals(playback.opt("selector_present"))))) {
            for (int i=0;i<ladder.length();i++) {
                String c = ladder.optString(i,"");
                boolean supported = "hls_ts".equals(c) && hls && ts;
                if (lut.value(combo,lut.moduleIndex(c)) >= EdgeLut.PERMITIDO)
                    supported |= ("ll_hls".equals(c) && hls && ll && fmp4)
                            || ("dash_ll".equals(c) && dash && fmp4 && ll)
                            || ("hls_fmp4".equals(c) && hls && fmp4);
                if (supported && !result.contains(c)) result.add(c);
            }
        }
        if (verified923 && selector && dash && fmp4) result.add("dash");
        if (ts) result.add("mpeg_ts");
        return result;
    }
    private static String normalized(String codec) {
        String c = codec == null ? "" : codec.trim().toLowerCase(Locale.ROOT);
        if (c.startsWith("video/")) c = c.substring(6);
        int point = c.indexOf('.');
        return point < 0 ? c : c.substring(0,point);
    }
    public boolean isHevc(String codec) {
        return normalized(codec).matches("hvc[12]|hev[12]|h265|hevc|dvh[1e]");
    }
    private int rank(String codec) {
        String c = normalized(codec);
        if (isHevc(c)) return 0;
        if ("av01".equals(c) || "av1".equals(c)) return 1;
        if ("vp9".equals(c) || "vp09".equals(c)) return 2;
        if ("avc1".equals(c) || "avc".equals(c) || "h264".equals(c)) return 3;
        return 4;
    }
    public List<String> orderCodecs(List<String> offered) {
        List<String> result = new ArrayList<>();
        if (offered!=null) for(String s : offered) if(s!=null && !s.isEmpty()) result.add(s);
        Collections.sort(result,(a,b)->Integer.compare(rank(a),rank(b)));
        return result;
    }
}
