package com.hfrc.ottnavigator.lab;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * LAB BULLETPROOF v1 - médula espinal de la APK.
 *
 * Carga lab_bulletproof.json (+ profiles, opcional) desde assets/lab_bulletproof/,
 * valida schema/versión, expone gates, política y LUT de borde. Si algo falla o no
 * coincide con el APK instalado, devuelve DEFAULT (comportamiento 90511) y nunca lanza.
 * Sólo lee: no modifica el JSON ni escribe estado. Sin dependencias de Android (sólo org.json),
 * por eso se prueba en JVM.
 */
public final class LabBulletproof {

    public static final String SCHEMA = "lab.bulletproof.apk.v2";
    public static final int VERSION = 1;
    public static final String F_MANIFEST = "lab_bulletproof.json";
    public static final String F_PROFILES = "lab_bulletproof.profiles.json";
    public static final String F_LUT = "lut.bin";

    /** Gates que se resuelven en el dispositivo; el JSON sólo trae la pregunta. */
    public static final String G_HEVC = "hevc_decoder_runtime";
    public static final String G_HEVC10 = "hevc_10bit_runtime";
    public static final String G_HDR = "hdr_passthrough_runtime";
    public static final String G_LL = "ll_playlist_parser_connected";
    public static final String G_SELECTOR = "delivery_selector_present";
    public static final String G_FMP4 = "cmaf_fmp4_extractor";
    public static final String G_CHAIN = "chain_marks_present";

    public static final class Loaded {
        public final boolean valid; public final String reason;
        public final JSONObject manifest; public final EdgeLut lut; public final PolicyEngine policy;
        public PolicyEngine engine() { return policy; }
        Loaded(boolean v, String r, JSONObject m, EdgeLut l, PolicyEngine p) { valid = v; reason = r; manifest = m; lut = l; policy = p; }
        /** lab-4.json trae las secciones bajo _meta.apk_policy; LABMaestro-APK.json en la raíz. */
        JSONObject policy() {
            if (manifest == null) return new JSONObject();
            JSONObject m = manifest.optJSONObject("_meta");
            JSONObject p = m == null ? null : m.optJSONObject("apk_policy");
            return p != null ? p : manifest;
        }
        public JSONObject gates() { return policy().optJSONObject("gates"); }
        /** true/false/null. null = hay que preguntar al dispositivo. */
        public Boolean gate(String id) {
            JSONObject g = gates(); JSONObject e = g == null ? null : g.optJSONObject(id);
            if (e == null || !e.has("value") || e.isNull("value")) return null;
            return e.opt("value") instanceof Boolean ? (Boolean)e.opt("value") : null;
        }
        public String gateEvidence(String id) {
            JSONObject g = gates(); JSONObject e = g == null ? null : g.optJSONObject(id);
            return e == null ? "" : e.optString("evidence", "");
        }
        public List<String> ladder() {
            List<String> out = new ArrayList<>();
            try {
                org.json.JSONArray a = policy().getJSONObject("playback").getJSONArray("container_ladder_proposed");
                for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
            } catch (JSONException e) { return Collections.singletonList("mpeg_ts"); }
            return out;
        }
        public List<String> codecPriority() {
            List<String> out = new ArrayList<>();
            try {
                org.json.JSONArray a = policy().getJSONObject("playback").getJSONArray("codec_priority");
                for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
            } catch (JSONException e) { return Collections.singletonList("hvc1"); }
            return out;
        }
        public double effectiveBufferSeconds(double fallback) {
            try { JSONObject b = policy().getJSONObject("playback").getJSONObject("buffer");
                if (b.isNull("effective_buffer_s")) return fallback; return b.getDouble("effective_buffer_s"); }
            catch (JSONException e) { return fallback; }
        }
    }

    private LabBulletproof() {}

    /** Carga desde tres streams; cualquiera puede ser null (LUT obligatoria para gates hevc/fmp4). */
    public static Loaded load(InputStream manifest, InputStream lut, String expectedApkSha256) {
        try {
            if (manifest == null) return fail("manifest ausente");
            JSONObject m = new JSONObject(asString(readAll(manifest)));
            JSONObject mm0 = m.optJSONObject("_meta");
            JSONObject pol0 = mm0 != null ? mm0.optJSONObject("apk_policy") : null;
            boolean isLab4 = pol0 != null && SCHEMA.equals(pol0.optString("schema"));
            boolean isMaestro = SCHEMA.equals(m.optString("schema"));
            if (!isLab4 && !isMaestro) return fail("schema distinto");
            JSONObject apk = pol0 != null ? pol0.optJSONObject("apk") : m.optJSONObject("apk");
            if (apk == null && pol0 == null && mm0 != null && mm0.optJSONObject("apk_binding") != null) apk = mm0.getJSONObject("apk_binding");
            if (apk == null || !apk.optString("sha256").matches("[0-9a-fA-F]{64}")) return fail("apk.sha256 inválido");
            if (expectedApkSha256 != null && !expectedApkSha256.equalsIgnoreCase(apk.optString("sha256"))) return fail("JSON generado para otro APK");
            if (isMaestro && !isLab4) { // LABMaestro-APK.json: alias de secciones
                m.put("gates", m.optJSONObject("apk_gates")); m.put("playback", m.optJSONObject("apk_playback"));
                m.put("chain", m.optJSONObject("apk_chain")); m.put("lut", m.optJSONObject("apk_lut"));
            }
            JSONObject mm = m.optJSONObject("_meta");
            JSONObject pol = pol0 != null ? pol0 : m;
            if (pol.optJSONObject("playback") == null || !Boolean.TRUE.equals(pol.optJSONObject("playback").opt("hevc_first"))) return fail("hevc_first debe ser true");
            byte[] data = lut == null ? null : readAll(lut);
            EdgeLut lutObj = EdgeLut.load(data);
            JSONObject binding = pol.optJSONObject("lut");
            if (binding == null || data == null || !AnatomySelfScan.sha256Hex(data).equals(binding.optString("sha256")))
                return fail("Huella LUT diferente");
            if (lutObj == null) return fail("lut.bin ausente o inválida");
            return new Loaded(true, "ok", m, lutObj, new PolicyEngine(m, lutObj));
        } catch (Exception e) {
            return fail("Datos LAB inválidos");
        }
    }

    public static Loaded load(InputStream manifest, InputStream lut) { return load(manifest, lut, null); }

    public static Loaded DEFAULT = null; // por defecto: sin política (comportamiento 90511)

    private static Loaded fail(String why) { return new Loaded(false, why, null, null, null); }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
        try (InputStream input = in) {
            while ((n = input.read(buf)) != -1) {
                if (n <= 0 || bo.size()+n > 4194304) throw new IOException("Tamaño LAB incompatible");
                bo.write(buf,0,n);
            }
        }
        return bo.toByteArray();
    }

    static String asString(byte[] b) { return new String(b, StandardCharsets.UTF_8); }
}
