package com.hfrc.ottnavigator.lab;

import java.util.LinkedHashMap;
import java.util.Map;

/** Escaneo de anatomía al inicio. En Android la implementación concreta usa PackageManager, MediaCodecList,
 *  Display.Mode y ActivityManager; en JVM se inyecta un AnatomySource de prueba. */
public final class AnatomySelfScan {
    public static Anatomy scan(AnatomySource src) {
        long t0 = System.nanoTime();
        Anatomy a = src == null ? null : src.read();
        if (a == null) a = new Anatomy();
        a.scanMs = (System.nanoTime() - t0) / 1_000_000L;
        return a;
    }

    /** Huella estable de anatomía (orden fijo) para comparar con el JSON. */
    public static String fingerprint(Anatomy a) {
        return sha256Hex(join( a.apkSha256, a.packageName, String.valueOf(a.versionCode),
                String.valueOf(a.hevcDecoder), String.valueOf(a.hevc10bit), String.valueOf(a.av1Decoder),
                String.valueOf(a.hdrPassthrough), String.valueOf(a.fmp4Extractor), String.valueOf(a.hlsSource),
                String.valueOf(a.dashSource), String.valueOf(a.llParserPresent)));
    }

    public static Map<String, Object> toMap(Anatomy a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("payload_sha256", a.payloadSha256); m.put("avc_decoder", a.avcDecoder);
        m.put("apk_sha256", a.apkSha256); m.put("package", a.packageName); m.put("version_code", a.versionCode);
        m.put("version_name", a.versionName); m.put("signer_sha256", a.signerSha256); m.put("min_sdk", a.minSdk); m.put("target_sdk", a.targetSdk);
        m.put("hevc_decoder", a.hevcDecoder); m.put("hevc_10bit", a.hevc10bit); m.put("av1_decoder", a.av1Decoder);
        m.put("hdr_passthrough", a.hdrPassthrough); m.put("mediaprojection", a.mediaProjection);
        m.put("display_hz", a.displayHz); m.put("refresh_modes", a.refreshModes); m.put("memory_mb", a.memoryMb);
        m.put("hls_source", a.hlsSource); m.put("dash_source", a.dashSource); m.put("fmp4_extractor", a.fmp4Extractor);
        m.put("ts_extractor", a.tsExtractor); m.put("muxer", a.muxerPresent); m.put("ll_parser", a.llParserPresent); m.put("chain_marks", a.chainMarksPresent);
        m.put("media3_version", a.media3Version); m.put("kotlin_runtime", a.kotlinRuntime); m.put("scanned_at_utc", a.scannedAtUtc); m.put("scan_ms", a.scanMs);
        return m;
    }

    private static String join(String... fields) {
        StringBuilder out = new StringBuilder();
        for(int i=0;i<fields.length;i++){ if(i>0) out.append('|'); out.append(fields[i]); }
        return out.toString();
    }
    static java.security.MessageDigest digest() {
        try { return java.security.MessageDigest.getInstance("SHA-256"); }
        catch(java.security.NoSuchAlgorithmException impossible){ throw new IllegalStateException(impossible); }
    }
    static String hex(byte[] raw) {
        final String chars = "0123456789abcdef";
        StringBuilder out = new StringBuilder(64);
        for(byte b : raw) out.append(chars.charAt((b&255)>>>4)).append(chars.charAt(b&15));
        return out.toString();
    }
    public static String sha256Hex(byte[] bytes) { return hex(digest().digest(bytes)); }
    public static String sha256Hex(String s) { return sha256Hex(s.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
    public static String hash(java.io.InputStream stream) throws java.io.IOException {
        return hash(stream,new byte[65536]);
    }
    static String hash(java.io.InputStream stream,byte[] buffer) throws java.io.IOException {
        java.security.MessageDigest d = digest();
        try(java.io.InputStream in = stream) {
            int n;
            while((n=in.read(buffer))!=-1) {
                if(n==0) throw new java.io.IOException("Lectura incompleta");
                d.update(buffer,0,n);
            }
        }
        return hex(d.digest());
    }
}
