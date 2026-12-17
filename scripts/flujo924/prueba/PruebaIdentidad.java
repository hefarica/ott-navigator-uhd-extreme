package com.hfrc.ottnavigator.lab;

import java.io.*;
import java.lang.reflect.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.*;
import org.json.JSONObject;

/**
 * Independent JVM checks against the signed APK. Android audio, display and video
 * capabilities are simulated. Asset bytes, binary manifest, class definitions and
 * v1 certificate are read from the package, not supplied by the simulator.
 */
public final class PruebaIdentidad {
    static final String PREFIX = "assets/lab_bulletproof/";
    static final String LAB = "com.hfrc.ottnavigator.lab.";
    static final String PLAY = "com.hfrc.ottnavigator.uhdextreme.playback.";
    static int checks;

    static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        System.out.println("OK " + (++checks) + "  " + label);
    }
    static String sha(byte[] data) throws Exception {
        StringBuilder s = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(data))
            s.append(String.format(Locale.ROOT,"%02x", b & 255));
        return s.toString();
    }
    static byte[] asset(JarFile jar, String name) throws Exception {
        JarEntry e = jar.getJarEntry(PREFIX + name);
        if (e == null) throw new IOException("Missing " + name);
        try (InputStream in = jar.getInputStream(e)) { return in.readAllBytes(); }
    }
    static String signer(JarEntry entry) throws Exception {
        java.security.CodeSigner[] signers = entry.getCodeSigners();
        if (signers == null || signers.length != 1) throw new SecurityException("Single JAR signer required");
        return sha(signers[0].getSignerCertPath().getCertificates().get(0).getEncoded());
    }
    static int u16(ByteBuffer b, int pos) { return b.getShort(pos) & 65535; }
    static String poolString(ByteBuffer b, int base, int index) throws IOException {
        if (index < 0 || index >= b.getInt(base + 8)) throw new IOException("String pool index");
        int p = base + b.getInt(base + 20) + b.getInt(base + u16(b, base + 2) + 4 * index);
        if ((b.getInt(base + 16) & 256) != 0) {
            p += b.get(p) < 0 ? 2 : 1;
            int len = b.get(p++) & 255;
            if (len > 127) len = ((len & 127) << 8) | (b.get(p++) & 255);
            return new String(b.array(), p, len, StandardCharsets.UTF_8);
        }
        int len = u16(b,p); p += 2;
        if ((len & 32768) != 0) { len = ((len & 32767) << 16) | u16(b,p); p += 2; }
        return new String(b.array(), p, 2 * len, StandardCharsets.UTF_16LE);
    }
    static Map<String,String> manifest(byte[] data) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if (u16(b,0) != 3) throw new IOException("Binary XML required");
        int pool = -1, end = b.getInt(4);
        for (int k = u16(b,2); k < end;) {
            int len = b.getInt(k + 4), type = u16(b,k);
            if (len < 8 || len > end - k) throw new IOException("Manifest chunk");
            if (type == 1) pool = k;
            if (type == 0x102 && pool >= 0) {
                int ext = k + u16(b,k+2);
                if (!"manifest".equals(poolString(b,pool,b.getInt(ext+4)))) throw new IOException("Root");
                int start = ext + u16(b,ext+8), step = u16(b,ext+10), count = u16(b,ext+12);
                Map<String,String> values = new HashMap<>();
                for (int i=0;i<count;i++) {
                    int at = start + step * i;
                    String name = poolString(b,pool,b.getInt(at+4));
                    int value = b.getInt(at+16);
                    values.put(name, b.get(at+15) == 3 ? poolString(b,pool,value) : Integer.toString(value));
                }
                return values;
            }
            k += len;
        }
        throw new IOException("No manifest");
    }

    /** Read the class_def table. A method reference or embedded string is not a class definition. */
    static void collect(byte[] data, Set<String> defs) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if (b.getInt(0) != 0x0a786564) throw new IOException("DEX header");
        int stringIds = b.getInt(60), typeIds = b.getInt(68), count = b.getInt(96), at = b.getInt(100);
        for (int i=0;i<count;i++) {
            int type = b.getInt(at + 32 * i);
            int str = b.getInt(typeIds + 4 * type);
            int pos = b.getInt(stringIds + 4 * str);
            while (b.get(pos++) < 0) { /* ULEB128 */ }
            int stop = pos;
            while (b.get(stop) != 0) stop++;
            String desc = new String(data, pos, stop-pos, StandardCharsets.UTF_8);
            if (desc.startsWith("L") && desc.endsWith(";"))
                defs.add(desc.substring(1,desc.length()-1).replace('/','.'));
        }
    }
    static final class Apk {
        byte[] lab, lut, contours, identity;
        String certificate, body, file;
        Map<String,String> attrs;
        final Set<String> defs = new HashSet<>();
        Apk(File source) throws Exception {
            file = sha(java.nio.file.Files.readAllBytes(source.toPath()));
            Map<String,String> content = new TreeMap<>();
            try (JarFile jar = new JarFile(source, true)) {
                lab = asset(jar,"lab-4.json");
                lut = asset(jar,"lut.bin");
                contours = asset(jar,"contours-4.json");
                identity = asset(jar,"identidad.json");
                Enumeration<JarEntry> entries = jar.entries();
                while (entries.hasMoreElements()) {
                    JarEntry e = entries.nextElement();
                    String name = e.getName();
                    if (e.isDirectory() || name.equals("META-INF/MANIFEST.MF")
                            || name.matches("META-INF/[^/]+\\.(SF|RSA|DSA|EC)")) continue;
                    byte[] bytes;
                    try (InputStream in = jar.getInputStream(e)) { bytes = in.readAllBytes(); }
                    if (name.equals("AndroidManifest.xml")) {
                        attrs = manifest(bytes);
                        certificate = signer(e);
                    }
                    if (name.matches("classes[0-9]*\\.dex")) collect(bytes, defs);
                    if (name.equals(PREFIX + "identidad.json")) continue;
                    if (content.put(name,sha(bytes)) != null) throw new IOException("Duplicate APK entry");
                }
                for (String key : new String[]{"lab-4.json","lut.bin","contours-4.json","identidad.json"})
                    if (!signer(jar.getJarEntry(PREFIX+key)).equals(certificate)) throw new SecurityException("Asset signer");
            }
            StringBuilder rows = new StringBuilder();
            for (Map.Entry<String,String> e : content.entrySet())
                rows.append(e.getValue()).append(' ').append(e.getKey()).append('\n');
            body = sha(rows.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    static Anatomy simulated(Apk apk) {
        return AnatomySelfScan.scan(() -> {
            Anatomy a = new Anatomy();
            a.apkSha256 = apk.file;
            a.packageName = apk.attrs.get("package");
            a.versionCode = Long.parseLong(apk.attrs.get("versionCode"));
            a.versionName = apk.attrs.get("versionName");
            a.payloadSha256 = apk.body;
            a.signerSha256 = apk.certificate;
            // The only simulated device-dependent flags.
            a.hevcDecoder = a.hevc10bit = a.av1Decoder = a.avcDecoder = a.hdrPassthrough = true;
            Set<String> d = apk.defs;
            a.hlsSource = d.contains("androidx.media3.exoplayer.hls.HlsMediaSource");
            a.dashSource = d.contains("androidx.media3.exoplayer.dash.DashMediaSource")
                    && d.contains("androidx.media3.exoplayer.dash.manifest.DashManifestParser");
            a.fmp4Extractor = d.contains("androidx.media3.extractor.mp4.FragmentedMp4Extractor");
            a.tsExtractor = d.contains("androidx.media3.extractor.ts.TsExtractor");
            a.selectorPresent = d.contains("cristal.entrega.KrystalDeliverySelector");
            a.chainMarksPresent = d.contains(PLAY+"Flujo") && d.contains("cristal.voraz.Wire");
            a.llParserPresent = a.hlsSource && d.contains("androidx.media3.exoplayer.hls.playlist.HlsPlaylistParser")
                    && d.contains("cristal.entrega.DeliveryEvidence")
                    && d.contains("com.hfrc.ottnavigator.uhdextreme.module.ll.LiveConfigFactory");
            return a;
        });
    }

    static byte[] altered(byte[] input) {
        byte[] copy = input.clone();
        copy[copy.length / 2] ^= 1;
        return copy;
    }
    static void reject(LabBoot.Resolved value, String reason) {
        check(!value.labActive && value.loaded == null && value.profiles.isEmpty()
                && value.containers.equals(Collections.singletonList("mpeg_ts")), "reject " + reason + " + TS fallback");
    }
    static LabBoot.Resolved boot(Anatomy a, Apk apk) {
        return LabBoot.signed(a, apk.lab, apk.lut, apk.contours, apk.identity);
    }
    static Object singleton(String name) throws Exception {
        return Class.forName(PLAY + name).getField("INSTANCE").get(null);
    }
    static Object call(Object target, String name, Class<?> argType, Object arg) throws Exception {
        Method method = argType == null ? target.getClass().getMethod(name) : target.getClass().getMethod(name,argType);
        try {
            return argType == null ? method.invoke(target) : method.invoke(target,arg);
        } catch (InvocationTargetException ex) {
            // Never echo a parser error containing raw guide/panel data.
            Throwable cause = ex.getCause();
            AssertionError failure = new AssertionError(name + " failed: " + cause.getClass().getName());
            failure.setStackTrace(cause.getStackTrace());
            throw failure;
        }
    }
    static Object getter(Object target, String name) throws Exception { return call(target, name, null, null); }

    /** Android Context and AssetManager are not stubbed. Inject only the intermediate result. */
    static void reader(Apk apk, LabBoot.Resolved ok) throws Exception {
        Field state = Arranque.class.getDeclaredField("state");
        state.setAccessible(true);
        Object original = state.get(null);
        try {
            check(original == null, "fresh JVM before Arranque");
            Object lectura = singleton("Lectura4");
            Object toma = singleton("TomaDna");
            check(!Boolean.TRUE.equals(getter(lectura,"active")), "blocked before verification");
            state.set(null, ok);
            check(Arranque.current() == ok, "Arranque.current");
            String summary = Arranque.summary();
            check(summary.contains("LAB 4 activo") && summary.contains("12 perfiles"), "Arranque.summary");
            System.out.println("Arranque.summary JVM = " + summary);
            check(!Boolean.TRUE.equals(getter(lectura,"active")), "blocked until TomaDna.apply");
            check("lab_bulletproof/lab-4.json".equals(lectura.getClass().getField("NAME").get(null)), "Lectura4.NAME");
            check(sha(apk.lab).equals(lectura.getClass().getField("PIN").get(null)), "Lectura4.PIN");
            check(sha(apk.contours).equals(lectura.getClass().getField("CONTOURS").get(null)), "Lectura4.CONTOURS");
            Object parsed = call(lectura,"parse",byte[].class,apk.lab);
            Object first = getter(parsed,"getFirst");
            Object receipt = getter(parsed,"getSecond");
            check(sha(apk.lab).equals(getter(receipt,"getSha")), "raw signed digest retained after canonicalization");
            check(((Map<?,?>) getter(receipt,"getRules")).keySet().equals(ok.profiles.keySet()), "Toma rules match profiles");
            check(call(toma,"apply",parsed.getClass(),parsed) == first, "TomaDna.apply returned parsed policy");
            check(getter(toma,"getActive") == receipt, "TomaDna.active is the parsed receipt");
            check(Boolean.TRUE.equals(getter(lectura,"active")), "Lectura4.active() == true");
            state.set(null,LabBoot.signed(ok.anatomy, altered(apk.lab), apk.lut, apk.contours, apk.identity));
            check(!Boolean.TRUE.equals(getter(lectura,"active")), "invalid proof wins over previously valid receipt");
            check(!Arranque.summary().contains("LAB 4 activo"), "fallback summary");
            state.set(null,ok);
            check(Boolean.TRUE.equals(getter(lectura,"active")), "re-verified identity");
        } finally {
            state.set(null,original);
        }
    }
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("PruebaIdentidad <apk>");
        File file = new File(args[0]);
        Apk apk = new Apk(file);
        System.out.println("JVM test only. Simulated HEVC 10-bit, AVC, AV1, HDR. No Android runtime.");
        System.out.println("apk_sha256=" + apk.file);
        System.out.println("payload_sha256=" + apk.body);
        System.out.println("certificate_v1_sha256=" + apk.certificate);
        System.out.println("dex_definitions=" + apk.defs.size());
        System.out.println("identity_sha256=" + sha(apk.identity));
        System.out.println("lab_sha256=" + sha(apk.lab));
        System.out.println("lut_sha256=" + sha(apk.lut));
        System.out.println("contours_sha256=" + sha(apk.contours));

        Anatomy a = simulated(apk);
        check(a.packageName.equals("com.hfrc.ottnavigator.cristal924"), "manifest package");
        check(a.versionCode == 90524 && a.versionName.equals("924AP"), "manifest version");
        check(a.signerSha256.equals("1935b44070faa3a59386ebe3c83aeedf5b834d4b0bd4bed0c256439adc08faf2"), "actual v1 signer");
        check(AnatomySelfScan.hash(new FileInputStream(file)).equals(apk.file), "self scan SHA-256");
        check(LabIdentity.payload(file).equals(apk.body), "independent payload digest");
        check(LabIdentity.BASE.equals("576536624109eadbe2cfd42ab1afa3cedc49a8c2505b077d9c48c686b7cd60cd"), "923AP base");
        check(!LabIdentity.BASE.equals(apk.file), "924 file SHA is distinct from the signed base");
        JSONObject id = new JSONObject(new String(apk.identity, StandardCharsets.UTF_8));
        check(apk.body.equals(id.getString("payload_sha256")), "identity payload");
        check(LabIdentity.valid(a, id, apk.lab, apk.lut, apk.contours), "LabIdentity.valid");
        JSONObject metadata = new JSONObject(new String(apk.lab,StandardCharsets.UTF_8))
                .getJSONObject("_meta").getJSONObject("apk_policy").getJSONObject("apk");
        check(LabIdentity.BASE.equals(metadata.getString("sha256")), "policy source SHA");
        check(metadata.getInt("version_code") == 90523 && metadata.getString("version_name").equals("923AP")
                && metadata.getString("package").equals("com.hfrc.ottnavigator.cristal923"), "policy source version");
        String[] required = {
                LAB+"LabBoot", LAB+"LabIdentity", LAB+"Arranque", LAB+"Anatomy", LAB+"AnatomySelfScan",
                LAB+"AnatomySource", LAB+"AndroidAnatomySource", LAB+"EdgeLut", LAB+"LabBulletproof",
                LAB+"PolicyEngine", PLAY+"TomaDna", PLAY+"Lectura4", PLAY+"LabStore", PLAY+"Flujo",
                "cristal.voraz.Wire", "cristal.entrega.KrystalDeliverySelector", "cristal.entrega.DeliveryEvidence",
                "androidx.media3.exoplayer.hls.HlsMediaSource", "androidx.media3.exoplayer.hls.playlist.HlsPlaylistParser",
                "androidx.media3.exoplayer.dash.DashMediaSource", "androidx.media3.exoplayer.dash.manifest.DashManifestParser",
                "androidx.media3.extractor.mp4.FragmentedMp4Extractor", "androidx.media3.extractor.ts.TsExtractor",
                "com.hfrc.ottnavigator.uhdextreme.module.ll.LiveConfigFactory"
        };
        for (String name : required) check(apk.defs.contains(name), "DEX class " + name);
        String fingerprint = AnatomySelfScan.fingerprint(a);
        check(fingerprint.equals(AnatomySelfScan.fingerprint(simulated(apk))), "repeatable fingerprint");
        System.out.println("fingerprint_jvm=" + fingerprint);
        LabBoot.Resolved ok = boot(a,apk);
        check(ok.labActive, "LabBoot.signed: " + ok.reason);
        check(ok.loaded != null && ok.loaded.valid, "loaded LAB");
        check(ok.profiles.size() == 12, "all 12 profiles");
        check(ok.codecs.equals(Arrays.asList("hvc1","av01","avc1")), "codec order");
        check(ok.lutCombo == 255, "LUT combo of simulated decoder set and packaged modules");
        check(ok.containers.contains("ll_hls") && ok.containers.contains("hls_fmp4")
                && ok.containers.get(ok.containers.size()-1).equals("mpeg_ts"), "LL/HLS + TS fallback");
        System.out.println("routes=" + ok.containers);
        for (LabBoot.Profile item : ok.profiles.values())
            check(item.height > 0 && item.bufferSeconds > 0 && item.bufferSeconds <= ok.bufferSeconds, "profile " + item.id);
        Anatomy reduced = simulated(apk);
        reduced.hevcDecoder = false;
        reduced.av1Decoder = false;
        check(!fingerprint.equals(AnatomySelfScan.fingerprint(reduced)), "capabilities affect fingerprint");
        LabBoot.Resolved low = boot(reduced,apk);
        check(low.labActive && low.codecs.equals(Collections.singletonList("avc1")), "no HEVC or AV1 decoder");
        Anatomy noLl = simulated(apk);
        noLl.llParserPresent = false;
        check(!boot(noLl,apk).llAllowed(), "missing LL parser");
        reject(LabBoot.signed(a,altered(apk.lab),apk.lut,apk.contours,apk.identity), "changed LAB");
        reject(LabBoot.signed(a,apk.lab,altered(apk.lut),apk.contours,apk.identity), "changed LUT");
        reject(LabBoot.signed(a,apk.lab,apk.lut,altered(apk.contours),apk.identity), "changed contours");
        reject(LabBoot.signed(a,apk.lab,apk.lut,apk.contours,new byte[0]), "missing identity");
        Anatomy bad = simulated(apk); bad.payloadSha256 = LabIdentity.BASE; reject(boot(bad,apk), "bad payload");
        bad = simulated(apk); bad.signerSha256 = ""; reject(boot(bad,apk), "missing signer");
        bad = simulated(apk); bad.apkSha256 = LabIdentity.BASE; reject(boot(bad,apk), "base passed as final file");
        bad = simulated(apk); bad.versionCode = 90523; reject(boot(bad,apk), "wrong version");
        bad = simulated(apk); bad.packageName = "other"; reject(boot(bad,apk), "wrong package");
        reader(apk,ok);
        check(sha(java.nio.file.Files.readAllBytes(file.toPath())).equals(apk.file), "APK unchanged");
        System.out.println("PASS independent_checks=" + checks + " required_dex_classes=" + required.length);
    }
}
