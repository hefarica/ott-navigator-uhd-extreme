package com.hfrc.ottnavigator.uhdextreme.playback;

import java.util.regex.Pattern;

/** Untrusted data: allow only numeric rates, including rational NTSC clocks. */
public final class Rates {
    public static final String[] KEYS={"fps","frame_rate","framerate","frameRate","avg_frame_rate","r_frame_rate"};
    public static final String[] CONTAINERS={"video","video_info","stream_info","info","metadata"};
    private static final Pattern VALUE=Pattern.compile("[0-9]{1,7}(?:[.,][0-9]{1,8})?(?:/[0-9]{1,7})?");
    public static float parse(String raw) {
        if(raw==null || raw.length()>32) return 0;
        String text=raw.trim();
        if(!VALUE.matcher(text).matches()) return 0;
        String[] parts=text.replace(',','.').split("/");
        double value=Double.parseDouble(parts[0])/(parts.length==1 ? 1 : Double.parseDouble(parts[1]));
        return value>=10 && value<=240 ? (float)value : 0;
    }
    public static float merge(float a,float b) {
        if(a<0 || b<0) return -1;
        if(b==0) return a;
        return a==0 || Math.abs(a-b)<.005f ? b : -1;
    }
    private Rates() {}
}
