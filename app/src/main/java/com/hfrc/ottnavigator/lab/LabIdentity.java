package com.hfrc.ottnavigator.lab;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Enumeration;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.json.JSONObject;

/** Vínculo firmado de la edición 90524. El SHA del archivo final se mide por separado. */
final class LabIdentity {
    static final String BASE = "576536624109eadbe2cfd42ab1afa3cedc49a8c2505b077d9c48c686b7cd60cd";
    static final String PACKAGE = "com.hfrc.ottnavigator.cristal924";
    static final String CERT = "1935b44070faa3a59386ebe3c83aeedf5b834d4b0bd4bed0c256439adc08faf2";
    static final String LAB = "6a9d08dc7e090d8ce8ce2b18730df7e4760a5c18a3aec00500c7797451df4f1f";
    static final String LUT = "81363a377e86193c02f66bda2fecd9375af442b6e5f65db7a587ca02091e8f17";
    static final String CONTOURS = "1360431125442e3caa7c04f4ff97e63bb114f68fab4c6ec9d66eaa1a5b079f68";
    private static final String IDENTITY = "assets/lab_bulletproof/identidad.json";
    static String payload(File apk) throws IOException {
        try (ZipFile zip = new ZipFile(apk)) {
            TreeMap<String,ZipEntry> sorted = new TreeMap<>();
            Enumeration<? extends ZipEntry> e = zip.entries();
            boolean identity = false;
            while(e.hasMoreElements()) {
                ZipEntry entry = e.nextElement();
                String name = entry.getName();
                if(entry.isDirectory()) continue;
                if(IDENTITY.equals(name)) {
                    if(identity) throw new IOException("Identidad repetida");
                    identity = true; continue;
                }
                if(name.equals("META-INF/MANIFEST.MF") || name.matches("META-INF/[^/]+\\.(SF|RSA|DSA|EC)")) continue;
                if(name.contains("\n") || name.contains("\r") || sorted.put(name,entry)!=null)
                    throw new IOException("Entrada ambigua");
            }
            if(!identity || sorted.isEmpty()) throw new IOException("Identidad ausente");
            byte[] buf = new byte[65536];
            MessageDigest digest = AnatomySelfScan.digest();
            for(Map.Entry<String,ZipEntry> entry:sorted.entrySet()) {
                String line = AnatomySelfScan.hash(zip.getInputStream(entry.getValue()),buf)+" "+entry.getKey()+"\n";
                digest.update(line.getBytes(StandardCharsets.UTF_8));
            }
            return AnatomySelfScan.hex(digest.digest());
        }
    }
    static boolean valid(Anatomy a,JSONObject id, byte[] lab, byte[] lut, byte[] contours) {
        return a != null && id != null && a.versionCode==90524 && PACKAGE.equals(a.packageName)
                && a.apkSha256.matches("[0-9a-f]{64}") && !BASE.equals(a.apkSha256)
                && a.payloadSha256.matches("[0-9a-f]{64}") && a.payloadSha256.equals(id.opt("payload_sha256"))
                && Integer.valueOf(90524).equals(id.opt("version_code")) && PACKAGE.equals(id.opt("package"))
                && CERT.matches("[0-9a-f]{64}") && CERT.equals(a.signerSha256) && CERT.equals(id.opt("certificate_sha256"))
                && BASE.equals(id.opt("base_sha256")) && LAB.equals(AnatomySelfScan.sha256Hex(lab))
                && LUT.equals(AnatomySelfScan.sha256Hex(lut)) && CONTOURS.equals(AnatomySelfScan.sha256Hex(contours));
    }
}
