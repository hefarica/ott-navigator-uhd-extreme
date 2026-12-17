package cristal.entrega;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cristal.entrega.KrystalDeliverySelector.*;

/** Pure JVM fixtures. Reserved .invalid names are opaque strings. No sockets or files. */
public final class DeliveryChecks {
    private static final String BASE = "https://panel.invalid";
    private static final String HLS = BASE + "/stream/f.m3u8?sig=opaque%2Fvalue";
    private static final String TS = BASE + "/stream/f.ts?sig=opaque%3Fvalue";
    private static final String DASH = BASE + "/stream/f.MPD?next=not-a-playlist.m3u8";
    private static final String HEADER = "#EXTM3U\n#EXT-X-TARGETDURATION:4\n";
    private static final List<String> BOTH = Arrays.asList("ts","m3u8");
    private static final List<String> ALL = Arrays.asList(
            "ll_hls", "dash_ll", "hls_fmp4", "hls_ts", "mpeg_ts");
    private static int checks;
    private static void check(boolean fact) {
        checks++;
        if (!fact) throw new AssertionError("Delivery check " + checks);
    }
    private static void seen(String url,String mime,String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        observe(url,mime,bytes,bytes.length);
    }
    private static byte[] packets() {
        byte[] b = new byte[188*4];
        for (int i=0;i<b.length;i+=188) {
            b[i] = 0x47;
            b[i+3] = 0x10;
        }
        return b;
    }
    private static void offers() {
        clear();
        policy(ALL, true);
        prefer("auto");
        check(select(BASE, Collections.<String>emptyList(), null, TS, HLS) == null);
        check(select(BASE, Arrays.asList("dash", "mp4","other"), "", TS, HLS) == null);
        check(select(BASE, BOTH, "https://other.invalid/stream.mpd", TS,HLS).equals(HLS));
        check(select(BASE, BOTH, "http://panel.invalid/c.mpd",TS,HLS).equals(HLS));
        check(select(BASE, BOTH, "https://panel.invalid:443/c.mpd",TS,HLS).endsWith("c.mpd"));
        check(select(BASE,BOTH,null,TS,"https://panel.invalid.evil.invalid/f.m3u8").equals(TS));
        check(select(BASE,BOTH,null,TS,BASE + ":80/c.m3u8").equals(TS));
        check(select(BASE, Arrays.asList("TS"),null,TS,HLS).equals(TS));
        check(takeTsFallback(TS) == null);
        check(select(BASE,Collections.singletonList("m3u8"),null,TS,HLS).equals(HLS));
        check(takeTsFallback(HLS)==null);
        check(select(BASE,Collections.singletonList("m3u8"),TS,TS,null)==null);
        check(select(BASE,Collections.singletonList("ts"),HLS,null,HLS)==null);
        check(select(BASE,Collections.singletonList("dash"),DASH,null,null).equals(DASH));
        check(takeTsFallback(DASH)==null);
        check(select(BASE,BOTH,null,TS,HLS).equals(HLS));
        check(isLive(HLS) && !isLive(TS));
        check(takeTsFallback(HLS+"different")==null);
        check(takeTsFallback(HLS).equals(TS));
        check(isLive(TS) && !isLive(HLS) && takeTsFallback(HLS)==null);
        check(select(BASE,BOTH,null,TS,HLS).equals(TS)); // no retry loop
        clear();
        check(select(BASE,BOTH,null,TS,HLS).equals(HLS));
        check(takeTsFallback(null)==null);
        prefer("ts");
        check(select(BASE,BOTH,DASH,TS,HLS).equals(TS));
        prefer("dash");
        check(select(BASE,BOTH,DASH,TS,HLS).equals(DASH));
        check(isDash(DASH) && "UNKNOWN".equals(format(DASH)));
        prefer("ll-hls");
        check(select(BASE,BOTH,DASH,TS,HLS).equals(HLS));
        check(!isLowLatency(HLS)); // preference is not observed capability
        prefer("auto");
        check(external("file:///tmp/f.m3u8")==null);
        check(external("https://token@panel.invalid/f.m3u8")==null);
        check(external(BASE + "/broken link") == null);
        check(external(BASE + "/signed?ext=file.mpd").endsWith(".mpd"));
        check(!isDash(BASE + "/signed?ext=file.mpd"));
        check(external(DASH).equals(DASH) && isDash(DASH) && !isLive(DASH));
        check(takeTsFallback(DASH)==null);
        check("PROGRESSIVE_MP4".equals(format(BASE+"/film.mp4?sig=.ts")));
        check("UNKNOWN".equals(format(BASE+"/film.mkv")));
        check("UNKNOWN".equals(format(BASE+"/chunk.m4s")));
        check(!describe(HLS).contains("sig") && !describe(HLS).contains("panel"));
    }

    private static void manifests() {
        clear();
        policy(Arrays.asList("ll_hls", "hls_fmp4", "dash_ll", "mpeg_ts"), true);
        select(BASE, BOTH, null, TS,HLS);
        seen(HLS,"text/plain",HEADER+"#EXT-X-MAP:URI=\"init.mp4\"\n#EXTINF:3,\nchunk.m4s\n");
        check(describe(HLS).equals("HLS_OBSERVED"));
        check(!isLowLatency(HLS));
        byte[] moof={0,0,0,16,'m','o','o','f',0,0,0,8,'m','f','h','d'};
        observe(BASE+"/stream/another.m4s",null,moof,moof.length);
        check(describe(HLS).equals("HLS_OBSERVED"));
        observe(BASE+"/stream/chunk.m4s",null,moof,moof.length);
        check(describe(HLS).equals("HLS_FMP4_OBSERVED") && format(HLS).equals("HLS"));
        check(select(BASE,BOTH,DASH,TS,HLS).equals(HLS));
        seen(HLS,null,HEADER+"#EXT-X-PART-INF:PART-TARGET=0.333\n#EXT-X-PRELOAD-HINT:TYPE=PART,URI=\"p.m4s\"\n");
        check(!isLowLatency(HLS));
        seen(HLS,null,"\ufeff"+HEADER+"#EXT-X-PART-INF:PART-TARGET=0.333\n#EXT-X-PART:DURATION=0.33,URI=\"p.m4s\"\n");
        check(isLowLatency(HLS));
        observe(BASE+"/stream/p.m4s",null,moof,moof.length);
        check(isLowLatency(HLS) && format(HLS).equals("HLS"));
        check(isFragmented(HLS) && describe(HLS).equals("LL_HLS_FMP4_OBSERVED"));
        seen(HLS,null,HEADER+"#EXTINF:3,\nchunk.m4s\n");
        check(!isLowLatency(HLS) && isFragmented(HLS));
        clear();
        external(HLS);
        seen(HLS,"application/vnd.apple.mpegurl","#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=8000000\nvideo/playlist\n");
        String child=BASE+"/stream/video/playlist";
        seen(child,null,HEADER+"#EXTINF:3,\npart01.ts\n");
        observe(BASE+"/stream/video/part01.ts",null,packets(),packets().length);
        check(describe(HLS).equals("HLS_TS_OBSERVED"));
        external(DASH);
        String seg="<SegmentTemplate availabilityTimeOffset=\"1.5\" availabilityTimeComplete=\"false\"/>";
        seen(DASH,null,"<MPD type=\"static\">"+seg+"</MPD>");
        check(!isLowLatency(DASH));
        seen(DASH,null,"<MPD type=\"dynamic\"><!--"+seg+"--><ServiceDescription/></MPD>");
        check(!isLowLatency(DASH));
        seen(DASH,null,"<?xml version='1.0'?>\n<MPD type='dynamic'>"+seg+"</MPD>");
        check(isLowLatency(DASH) && isDash(DASH));
        external(TS);
        seen(TS,"video/mp2t",HEADER+"#EXTINF:4,\npart.ts\n");
        check(format(TS).equals("HLS")); // actual body overrides URL and MIME
        external(HLS);
        observe(HLS,"application/vnd.apple.mpegurl",packets(),packets().length);
        check(format(HLS).equals("MPEG_TS"));
        external(BASE+"/stream/f.mp4");
        byte[] init={0,0,0,16,'m','o','o','v',0,0,0,8,'m','v','e','x'};
        observe(BASE+"/stream/f.mp4","video/mp4",init,init.length);
        check(format(BASE+"/stream/f.mp4").equals("CMAF_FMP4"));
        clear();
        external(HLS);
        seen(HLS,"application/dash+xml","unrecognized");
        check(isDash(HLS));
        clear();
        check(!isDash(HLS));
    }

    private static void passive() throws IOException {
        clear();
        policy(ALL, true);
        select(BASE,BOTH,null,TS,HLS);
        byte[] data=(HEADER+"#EXT-X-PART-INF:PART-TARGET=0.2\n#EXT-X-PART:URI=\"p.m4s\",DURATION=0.2\n")
                .getBytes(StandardCharsets.UTF_8);
        ByteArrayInputStream raw=new ByteArrayInputStream(data);
        check(wrap(BASE+"/other",null,raw)==raw && raw.available()==data.length);
        InputStream stream=wrap(HLS,null,raw);
        check(raw.available()==data.length && !isLowLatency(HLS));
        ByteArrayOutputStream result=new ByteArrayOutputStream();
        byte[] piece = new byte[10];
        result.write(stream.read());
        int n;
        while ((n=stream.read(piece,2,6))!=-1) result.write(piece,2,n);
        stream.close();
        check(Arrays.equals(data,result.toByteArray()));
        check(isLowLatency(HLS));
        clear();
        external(HLS);
        stream=wrap(HLS,null,new ByteArrayInputStream(data));
        external(TS);
        external(HLS);
        while (stream.read()!=-1) { /* complete old request after two zaps */ }
        stream.close();
        check(!isLowLatency(HLS));
        clear();
        external(HLS);
        byte[] large=new byte[50000];
        System.arraycopy(data,0,large,35000,data.length);
        stream=wrap(HLS,null,new ByteArrayInputStream(large));
        check(stream.read(new byte[50000])==50000);
        stream.close();
        check(!isLowLatency(HLS));
        clear();
        check(takeTsFallback(HLS)==null);
    }

    private static void gates() {
        clear();
        prefer("auto");
        check(select(BASE,BOTH,DASH,TS,HLS).equals(TS));
        check(policyStatus(TS).equals("TS_90511"));
        policy(ALL,false);
        check(select(BASE,BOTH,DASH,TS,HLS).equals(TS));
        policy(null,true);
        check(select(BASE,BOTH,DASH,TS,HLS).equals(TS));
        policy(Arrays.asList(null, "", "unexpected", "LL_HLS"),true);
        check(select(BASE,BOTH,DASH,TS,HLS).equals(TS));
        check(offered(Collections.singletonList(" HlS "),"m3u8"));
        check(!offered(Collections.singletonList(" HlS "),"ts"));
        check(select(BASE,Collections.singletonList("HLS"),null,TS,HLS).equals(HLS));
        check(policyStatus(HLS).equals("COMPAT_HLS"));
        check(takeTsFallback(HLS)==null);
        check(select(BASE,Collections.singletonList("m3u8"),null,TS,HLS).equals(HLS));
        String ll=HEADER+"#EXT-X-PART-INF:PART-TARGET=0.2\n#EXT-X-PART:URI=\"part.bin\",DURATION=0.2\n";
        seen(HLS,null,ll);
        check(describe(HLS).equals("LL_HLS_OBSERVED"));
        check(!isLowLatency(HLS) && policyStatus(HLS).equals("LL_HLS_BLOCKED"));
        policy(ALL,true);
        check(isLowLatency(HLS) && policyStatus(HLS).equals("LAB_LL_HLS"));
        check(select(BASE,BOTH,DASH,TS,HLS).equals(HLS));
        policy(Collections.singletonList("mpeg_ts"),true);
        prefer("ll-hls");
        check(!isLowLatency(HLS) && select(BASE,BOTH,DASH,TS,HLS).equals(TS));
        check(policyStatus(TS).equals("LAB_MPEG_TS"));
        clear();
        String[] routes={"mpeg_ts","hls_fmp4","mpeg_ts"};
        policy(Arrays.asList(routes),true);
        routes[0]="ll_hls";
        prefer("auto");
        check(select(BASE,BOTH,null,TS,HLS).equals(TS));
        prefer("hls");
        check(select(BASE,BOTH,null,TS,HLS).equals(HLS));
        check(policyStatus(HLS).equals("LAB_HLS_PENDING"));
        seen(HLS,null,HEADER+"#EXTINF:3,\npart.bin\n");
        observe(BASE+"/stream/part.bin",null,packets(),packets().length);
        check(describe(HLS).equals("HLS_TS_OBSERVED"));
        check(select(BASE,BOTH,null,TS,HLS).equals(TS)); // incompatible with hls_fmp4
        policy(Arrays.asList("hls_ts","mpeg_ts"),true);
        prefer("auto");
        check(select(BASE,BOTH,null,TS,HLS).equals(HLS));
        check(policyStatus(HLS).equals("LAB_HLS_TS"));
        seen(HLS,null,ll);
        policy(ALL,true);
        check(!isLowLatency(HLS)); // TS body contradicts the LAB LL + fMP4 combination
        check(policyStatus(HLS).equals("LL_HLS_BLOCKED"));
        byte[] moof={0,0,0,16,'m','o','o','f',0,0,0,8,'m','f','h','d'};
        observe(BASE+"/stream/part.bin",null,moof,moof.length);
        check(isLowLatency(HLS));
        policy(Arrays.asList("hls_fmp4","mpeg_ts"),true);
        check(isFragmented(HLS) && !isLowLatency(HLS) && format(HLS).equals("HLS"));
        check(select(BASE,BOTH,null,TS,HLS).equals(HLS)); // ordinary HLS remains permitted
        policy(Arrays.asList("hls_ts","mpeg_ts"),true);
        check(select(BASE,BOTH,null,TS,HLS).equals(TS));
        clear();
        policy(Collections.singletonList("hls_ts"),true);
        check(select(BASE,BOTH,null,TS,HLS).equals(HLS));
        check(takeTsFallback(HLS)==null);
        policy(ALL,true);
        check(select(BASE,BOTH,DASH,TS,HLS).equals(DASH));
        check(policyStatus(DASH).equals("LAB_DASH_PENDING") && !isLowLatency(DASH));
        seen(DASH,null,"<MPD type='static'></MPD>");
        check(select(BASE,BOTH,DASH,TS,HLS).equals(HLS));
        policy(Arrays.asList("dash_ll","dash","mpeg_ts"),true);
        check(select(BASE,BOTH,DASH,TS,HLS).equals(DASH));
        check(policyStatus(DASH).equals("LAB_DASH"));
        seen(DASH,null,"<MPD type='dynamic'><SegmentTemplate availabilityTimeOffset='1.5' availabilityTimeComplete='false'/></MPD>");
        check(isLowLatency(DASH) && policyStatus(DASH).equals("LAB_DASH_LL"));
        policy(ALL,false);
        check(!isLowLatency(DASH) && isDash(DASH) && policyStatus(DASH).equals("LL_DASH_BLOCKED"));
        check(select(BASE,BOTH,DASH,TS,HLS).equals(TS));
        check(!policyStatus(HLS).contains("opaque") && !policyStatus(TS).contains("panel"));
        clear();
        policy(Arrays.asList("mpeg_ts","ll_hls"),true);
        prefer("ll-hls");
        check(select(BASE,BOTH,null,TS,HLS).equals(HLS));
        check(!isLowLatency(HLS) && policyStatus(HLS).equals("LAB_HLS_PENDING"));
        seen(HLS,null,HEADER+"#EXTINF:3,\npart.bin\n");
        check(select(BASE,BOTH,null,TS,HLS).equals(TS));
        clear();
        prefer("auto");
        policy(null,false);
    }

    public static void main(String[] ignored) throws IOException {
        checks=0;
        gates();
        offers();
        manifests();
        passive();
        policy(null,false);
        System.out.println("Delivery checks passed: "+checks);
    }
}
