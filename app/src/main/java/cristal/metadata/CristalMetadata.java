package cristal.metadata;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Contrato local e inmutable de selección y calibración. No aplica cambios al reproductor. */
public final class CristalMetadata {
    public static final String SCHEMA = "cristal.metadata/1";
    public static final String DYNAMIC_SCHEMA = "cristal.metadata/2";
    public static final int BUILD = 90521;
    public static final int MAX_BYTES = 4 * 1024 * 1024;
    public static final String TOMA_SHA256 = "d42cbdeacab28e30a810ddb09f6ce8e76c082cb4945939711900c50bfbc738c0";
    public static final String CONTOURS_SHA256 = "f95259585b77adbf48d9d526eda009a055dbab359be51474e0d9f074afe8d3dc";
    public static final String VISUAL_SHA256 = "6532c50fccdaa915277723264b959b13f48bd8681a761939947bfe270a6202ac";

    // 90524 ships a second, indivisible set of resources from the 923AP migration.
    static final int LAB4_BUILD = 90524;
    static final String LAB4_SHA256 = "6a9d08dc7e090d8ce8ce2b18730df7e4760a5c18a3aec00500c7797451df4f1f";
    static final String CONTOURS4_SHA256 = "1360431125442e3caa7c04f4ff97e63bb114f68fab4c6ec9d66eaa1a5b079f68";
    static final String LUT4_SHA256 = "81363a377e86193c02f66bda2fecd9375af442b6e5f65db7a587ca02091e8f17";

    public enum Program { FOOTBALL, SPORTS, CINEMA, SERIES, NEWS, DOCUMENTARY, KIDS, GENERAL }
    public enum Taste { NATURAL, CLEAN, DETAIL, INTENSE }
    public enum Mode { SUGGESTED, NORMAL, CLEAN, SPORTS, DETAIL, MAX, AUTO, LIVE }
    public enum Transport { AUTO, TS, HLS, LL_HLS, DASH }
    public enum Reserve { PROFILE, CONTINUITY, LOW_DELAY }
    public enum Encoding { DEFAULT, IDENTITY, COMPRESSED }
    private static final int[] NATURAL = {2, 2, 6, 6, 3, 6, 1, 5};
    private static final String[] IDS = {"P0","P0.5","P1","P1.5","P2","P2.5","P3","P3.5","P4","P4.5","P5","P5.5"};
    private static final int[] MIN_S = {9,12,15,12,15,12,17,12,19,12,11,12};
    private static final String[] HEADERS = {"h1","h2","h3"};
    private static final double[] SCALE = {1.0,1.4,2.1,3.2,99.0};

    public final String schema;
    public final Base base;
    /** Ausente en la versión 1 y opcional en la versión 2. */
    public final Buffer buffer;
    public final Http http;
    public final Viewer viewer;
    public final Map<String, Header> headers;
    public final Map<String, Profile> profiles;

    public static CristalMetadata parse(byte[] utf8) {
        require(utf8 != null && utf8.length <= MAX_BYTES, "tamaño");
        try {
            return parse(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(utf8)).toString());
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("UTF-8 inválido", e);
        }
    }

    public static CristalMetadata parse(String json) {
        require(json != null && json.length() <= MAX_BYTES, "tamaño");
        return new CristalMetadata(new Parser(json).document());
    }

    /** El llamador conserva la propiedad del flujo. */
    public static CristalMetadata read(InputStream input) throws IOException {
        require(input != null, "flujo");
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] block = new byte[4096];
        int n;
        while ((n = input.read(block)) != -1) {
            require(n > 0 && n <= MAX_BYTES - buffer.size(), "tamaño");
            buffer.write(block, 0, n);
        }
        return parse(buffer.toByteArray());
    }

    /** Comprueba los bytes de los recursos. Un recurso ausente se indica con null. */
    public static CristalMetadata parseVerified(byte[] utf8, byte[] toma, byte[] contours, byte[] visual) {
        return parseVerified(utf8, BUILD, toma, contours, visual);
    }

    /** expectedBuild debe proceder de la instalación local, nunca del documento recibido. */
    public static CristalMetadata parseVerified(byte[] utf8, int expectedBuild, byte[] toma, byte[] contours, byte[] visual) {
        CristalMetadata metadata = parse(utf8);
        require(metadata.base.build == expectedBuild, "base.build");
        require(matches(toma, metadata.base.toma), "base.toma");
        require(matches(contours, metadata.base.contours), "base.contours");
        require(matches(visual, metadata.base.visual), "qa917/visual.json");
        return metadata;
    }

    static boolean matches(byte[] bytes, String expected) {
        if (bytes == null) return expected.isEmpty();
        if (expected.isEmpty()) return false;
        try {
            byte[] sha = MessageDigest.getInstance("SHA-256").digest(bytes);
            byte[] want = new byte[32];
            for (int i = 0; i < 32; i++) want[i] = (byte) Integer.parseInt(expected.substring(2*i, 2*i+2),16);
            return MessageDigest.isEqual(sha, want);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public Header header(String key) {
        require(headers.containsKey(key), "cabecera");
        return headers.get(key);
    }

    /** AUTO expresa una preferencia de selección y no corresponde a un perfil concreto. */
    public Profile profile(String key) {
        require(profiles.containsKey(key), "perfil");
        return profiles.get(key);
    }

    public static final class Base {
        public final int build;
        public final String toma, contours, visual;

        private Base(Object obj, boolean fixed) {
            Map<?,?> row = object(obj,"base","build","toma","contours","visual");
            build = integer(row, "build", 1, Integer.MAX_VALUE);
            toma = sha(row.get("toma"), "base.toma");
            contours = sha(row.get("contours"), "base.contours");
            visual = sha(row.get("visual"), "base.visual");
            if (fixed) {
                require(build == BUILD, "base.build");
                require(TOMA_SHA256.equals(toma), "base.toma");
                require(CONTOURS_SHA256.equals(contours), "base.contours");
                require(VISUAL_SHA256.equals(visual), "base.visual");
            } else if (build == LAB4_BUILD) {
                require(isLab4() || isLegacy(), "base incompatible con 90524");
            }
        }

        boolean isLab4() {
            return build == LAB4_BUILD && LAB4_SHA256.equals(toma)
                    && CONTOURS4_SHA256.equals(contours) && VISUAL_SHA256.equals(visual);
        }

        boolean isLegacy() {
            return TOMA_SHA256.equals(toma) && CONTOURS_SHA256.equals(contours)
                    && VISUAL_SHA256.equals(visual);
        }

        private static String sha(Object value, String key) {
            require(value instanceof String, key);
            String s = (String)value;
            require(s.isEmpty() || s.matches("[a-f0-9]{64}"), key);
            return s;
        }

        public boolean compatible(Base other) {
            return other != null && build == other.build && toma.equals(other.toma)
                    && contours.equals(other.contours) && visual.equals(other.visual);
        }
    }

    private static int minimum(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return MIN_S[i];
        return 3;
    }

    private CristalMetadata(Object root) {
        require(root instanceof Map, "raíz");
        Map<?,?> top = (Map<?,?>)root;
        boolean fixed = SCHEMA.equals(top.get("schema"));
        require(fixed || DYNAMIC_SCHEMA.equals(top.get("schema")), "schema");
        schema = (String)top.get("schema");
        List<String> keys = new ArrayList<>();
        Collections.addAll(keys, "schema", "base", "viewer", "headers", "profiles");
        if (!fixed && top.containsKey("buffer")) keys.add("buffer");
        if (!fixed && top.containsKey("http")) keys.add("http");
        object(root,"raíz",keys.toArray(new String[0]));
        buffer = top.containsKey("buffer") ? new Buffer(top.get("buffer")) : null;
        http = top.containsKey("http") ? new Http(top.get("http")) : null;
        base = new Base(top.get("base"),fixed);
        Map<?,?> h = object(top.get("headers"), "headers", HEADERS);
        Map<String, Header> hs = new LinkedHashMap<>();
        for (String id : HEADERS) hs.put(id, new Header(id, h.get(id)));
        headers = Collections.unmodifiableMap(hs);
        require(top.get("profiles") instanceof Map,"profiles");
        Map<?,?> p = (Map<?,?>)top.get("profiles");
        require(!p.isEmpty(),"profiles");
        if (fixed) object(p,"profiles",IDS);
        Map<String, Profile> ps = new LinkedHashMap<>();
        for (Object key : p.keySet()) {
            String id = (String)key;
            require(!"AUTO".equals(id) && id.matches("[A-Za-z0-9._-]{1,32}"),"profiles.id");
            ps.put(id, new Profile(id, !fixed && (base.build==90523 || base.build==90524) ? 3 : minimum(id), p.get(id), !fixed));
        }
        profiles = Collections.unmodifiableMap(ps);
        viewer = new Viewer(top.get("viewer"),profiles);
    }

    /** Solo preferencias públicas de contenido e idioma. No admite campos de autenticación. */
    public static final class Http {
        public final String h1Accept, h1AcceptLanguage, h2Accept, h3Accept;

        private Http(Object obj) {
            Map<?,?> row = object(obj,"http","h1_accept","h1_accept_language","h2_accept","h3_accept");
            h1Accept = value(row,"h1_accept");
            h1AcceptLanguage = value(row,"h1_accept_language");
            h2Accept = value(row,"h2_accept");
            h3Accept = value(row,"h3_accept");
        }

        private static String value(Map<?,?> row, String key) {
            Object raw = row.get(key);
            require(raw instanceof String, "http." + key);
            String s = (String)raw;
            require(s.length() <= 384 && !s.trim().isEmpty(), "http." + key);
            for (int i = 0; i < s.length(); i++) require(s.charAt(i) >= 32 && s.charAt(i) <= 126, "http." + key);
            return s;
        }

        private boolean same(Http h) {
            return h != null && h1Accept.equals(h.h1Accept) && h1AcceptLanguage.equals(h.h1AcceptLanguage)
                    && h2Accept.equals(h.h2Accept) && h3Accept.equals(h.h3Accept);
        }
    }

    public static final class Buffer {
        public final String preset;
        public final double sourceMbps, reserveS, margin, prefetchFactorN5, abrMarginN5;
        public final int targetS, refillS, pressure;

        private Buffer(Object obj) {
            Map<?,?> row = object(obj,"buffer","preset","source_mbps","reserve_s","target_s","refill_s",
                    "margin","pressure","prefetch_factor_n5","abr_margin_n5");
            require("9.11".equals(row.get("preset")) || "9.12".equals(row.get("preset")), "buffer.preset");
            preset = (String)row.get("preset");
            sourceMbps = decimal(row.get("source_mbps"),"buffer.source_mbps","100000");
            require(sourceMbps > 0, "buffer.source_mbps");
            reserveS = decimal(row.get("reserve_s"),"buffer.reserve_s","3600");
            targetS = integer(row,"target_s",1,360);
            refillS = integer(row,"refill_s",1,3600);
            margin = decimal(row.get("margin"),"buffer.margin","5");
            pressure = integer(row,"pressure",0,5);
            prefetchFactorN5 = decimal(row.get("prefetch_factor_n5"),"buffer.prefetch_factor_n5","1","10");
            abrMarginN5 = decimal(row.get("abr_margin_n5"),"buffer.abr_margin_n5","1");
        }

        /** Estimación del caudal sin el pico de una variante. No mide la red. */
        public double requiredMbps() {
            return required(sourceMbps, margin, targetS, reserveS, refillS);
        }

        private boolean same(Buffer b) {
            return b != null && preset.equals(b.preset) && sourceMbps == b.sourceMbps && reserveS == b.reserveS
                    && targetS == b.targetS && refillS == b.refillS && margin == b.margin && pressure == b.pressure
                    && prefetchFactorN5 == b.prefetchFactorN5 && abrMarginN5 == b.abrMarginN5;
        }
    }

    public static final class Viewer {
        public final Program program;
        public final Taste taste;
        public final Mode mode;
        public final int effectiveMode;
        public final String profile;
        public final Transport transport;
        public final Reserve reserve;

        private Viewer(Object obj, Map<String,Profile> profiles) {
            Map<?,?> row = object(obj,"viewer","program","taste","mode","effective_mode","profile","transport","reserve");
            program = choice(row,"program",Program.values());
            taste = choice(row,"taste",Taste.values());
            mode = choice(row,"mode",Mode.values());
            effectiveMode = integer(row,"effective_mode",0,6);
            int suggested;
            switch (taste) {
                case CLEAN: suggested = 1; break;
                case DETAIL: suggested = 3; break;
                case INTENSE: suggested = 4; break;
                default: suggested = NATURAL[program.ordinal()];
            }
            require(effectiveMode == (mode == Mode.SUGGESTED ? suggested : mode.ordinal()-1), "viewer.effective_mode");
            Object id = row.get("profile");
            require(id instanceof String && ("AUTO".equals(id) || profiles.containsKey(id)), "viewer.profile");
            profile = (String) id;
            transport = choice(row,"transport",Transport.values());
            reserve = choice(row,"reserve",Reserve.values());
        }

        private boolean same(Viewer v) {
            return program == v.program && taste == v.taste && mode == v.mode && profile.equals(v.profile)
                    && transport == v.transport && reserve == v.reserve;
        }
    }

    public static final class Header {
        public final String id;
        public final int timeoutMs, retries;
        public final Encoding encoding;
        private Header(String id, Object obj) {
            this.id = id;
            Map<?,?> row = object(obj,id,"timeout_ms","retries","encoding");
            timeoutMs = integer(row,"timeout_ms",1000,30000);
            retries = integer(row,"retries",0,6);
            encoding = choice(row,"encoding",Encoding.values());
            require(!"h3".equals(id) || encoding != Encoding.COMPRESSED, "h3.encoding");
        }

        private boolean same(Header h) {
            return timeoutMs == h.timeoutMs && retries == h.retries && encoding == h.encoding;
        }
    }

    public static final class Network {
        public final String resolution;
        public final double fps, sourceMbps, reserveS, margin, availableMbps;
        public final int refillS;
        private final int targetS;

        private Network(Object obj, int target) {
            targetS = target;
            Map<?,?> row = object(obj, "network", "resolution","fps","source_mbps","reserve_s","refill_s","margin","available_mbps");
            Object label = row.get("resolution");
            require(label instanceof String && ((String)label).matches("[1-9][0-9]{1,4}p"), "network.resolution");
            resolution = (String)label;
            fps = decimal(row.get("fps"),"network.fps","240");
            require(fps > 0, "network.fps");
            sourceMbps = decimal(row.get("source_mbps"),"network.source_mbps","100000");
            require(sourceMbps > 0, "network.source_mbps");
            reserveS = decimal(row.get("reserve_s"),"network.reserve_s","3600");
            refillS = integer(row,"refill_s",1,3600);
            margin = decimal(row.get("margin"),"network.margin","5");
            availableMbps = decimal(row.get("available_mbps"),"network.available_mbps","100000");
        }

        public boolean hasMeasurement() { return availableMbps > 0; }
        public double requiredMbps() { return required(sourceMbps, margin, targetS, reserveS, refillS); }

        private boolean same(Network n) {
            return n != null && resolution.equals(n.resolution) && fps == n.fps && sourceMbps == n.sourceMbps
                    && reserveS == n.reserveS && refillS == n.refillS && margin == n.margin
                    && availableMbps == n.availableMbps && targetS == n.targetS;
        }
    }

    static double required(double sourceMbps, double margin, int targetS, double reserveS, int refillS) {
        double refill = Math.max(0.0, targetS - reserveS) / refillS;
        return Math.max(sourceMbps * (1.0 + margin), sourceMbps * (1.0 + refill));
    }

    public static final class Profile {
        public final String id;
        public final int minS, targetS, maxS, startupMs, resumeMs, prefetchSegments, denoiseMilli, detailMilli;
        public final double intensity;
        public final List<Weights> weights;
        public final Network network;
        private Profile(String id, int minimum, Object obj, boolean dynamic) {
            this.id = id;
            minS = minimum;
            boolean hasNetwork = dynamic && obj instanceof Map && ((Map<?,?>)obj).containsKey("network");
            Map<?,?> row = hasNetwork
                    ? object(obj,id,"target_s","max_s","startup_ms","resume_ms","prefetch_segments",
                            "denoiseMilli","detailMilli","intensity","weights","network")
                    : object(obj,id,"target_s","max_s","startup_ms","resume_ms","prefetch_segments",
                            "denoiseMilli","detailMilli","intensity","weights");
            targetS = integer(row,"target_s",Math.max(3,minS),180);
            network = hasNetwork ? new Network(row.get("network"),targetS) : null;
            maxS = integer(row,"max_s",targetS,360);
            startupMs = integer(row,"startup_ms",300,8000);
            resumeMs = integer(row,"resume_ms",Math.max(500,startupMs),Math.min(12000,targetS*1000));
            prefetchSegments = integer(row,"prefetch_segments",1,64);
            denoiseMilli = integer(row,"denoiseMilli",1,450);
            detailMilli = integer(row,"detailMilli",1,250);
            intensity = decimal(row.get("intensity"),"intensity","1");
            List<?> matrix = array(row.get("weights"),5);
            List<Weights> values = new ArrayList<>(5);
            for (int i = 0; i < 5; i++) values.add(new Weights(i, matrix.get(i)));
            weights = Collections.unmodifiableList(values);
        }

        public double requiredMbps() {
            if (network == null) throw new IllegalStateException("El perfil carece de parámetros de red");
            return network.requiredMbps();
        }

        private boolean same(Profile p) {
            if (p == null || !id.equals(p.id) || targetS != p.targetS || maxS != p.maxS
                    || startupMs != p.startupMs || resumeMs != p.resumeMs || prefetchSegments != p.prefetchSegments
                    || denoiseMilli != p.denoiseMilli || detailMilli != p.detailMilli || intensity != p.intensity) return false;
            if (network == null ? p.network != null : !network.same(p.network)) return false;
            for (int i = 0; i < 5; i++) {
                Weights a = weights.get(i), b = p.weights.get(i);
                if (a.denoise != b.denoise || a.sharpen != b.sharpen || a.vibrance != b.vibrance
                        || a.microcontrast != b.microcontrast) return false;
            }
            return true;
        }
    }

    public static final class Weights {
        public final double scale, denoise, sharpen, vibrance, microcontrast;
        private Weights(int pos, Object obj) {
            List<?> row = array(obj,4);
            scale = SCALE[pos];
            denoise = decimal(row.get(0),"weights.denoise","0.5");
            sharpen = decimal(row.get(1),"weights.sharpen","0.6");
            vibrance = decimal(row.get(2),"weights.vibrance","0.15");
            microcontrast = decimal(row.get(3),"weights.microcontrast","0.2");
        }
    }

    public enum Action { KEEP, MERGE, REPLACE, CANCEL }

    private CristalMetadata(CristalMetadata current, CristalMetadata incoming, boolean preferIncoming) {
        schema = SCHEMA.equals(current.schema) && SCHEMA.equals(incoming.schema) ? SCHEMA : DYNAMIC_SCHEMA;
        base = current.base;
        buffer = preferIncoming && incoming.buffer != null ? incoming.buffer : current.buffer;
        http = preferIncoming && incoming.http != null ? incoming.http : current.http;
        viewer = preferIncoming ? incoming.viewer : current.viewer;
        headers = preferIncoming ? incoming.headers : current.headers;
        Map<String, Profile> combined = new LinkedHashMap<>(current.profiles);
        for (Profile p : incoming.profiles.values()) {
            if (preferIncoming || !combined.containsKey(p.id)) combined.put(p.id,p);
        }
        profiles = Collections.unmodifiableMap(combined);
    }

    /** activeId es el ID real en reproducción. Usar null con el reproductor detenido. */
    public Preview preview(CristalMetadata incoming, Action action, String activeId) {
        require(incoming != null && action != null, "operación");
        return new Preview(this, incoming, action, activeId);
    }

    public static final class Preview {
        public final Action action;
        public final int existing, incoming, added, changed, unchanged, removed, total, differing;
        public final boolean baseChanged, baseConflict, viewerChanged, headersChanged, bufferChanged, httpChanged, activeConflict;
        private final CristalMetadata original, result;

        private Preview(CristalMetadata current, CristalMetadata received, Action op, String activeId) {
            original = current;
            action = op;
            existing = current.profiles.size();
            incoming = received.profiles.size();
            baseChanged = !current.base.compatible(received.base);
            baseConflict = baseChanged && (op == Action.KEEP || op == Action.MERGE);
            switch (op) {
                case CANCEL: result = current; break;
                case REPLACE: result = received; break;
                default: result = new CristalMetadata(current,received,op == Action.MERGE);
            }
            total = result.profiles.size();
            int deleted = 0, updated = 0, different = 0;
            for (Profile p : current.profiles.values()) {
                Profile candidate = received.profiles.get(p.id);
                if (candidate != null && !p.same(candidate)) different++;
                Profile next = result.profiles.get(p.id);
                if (next == null) deleted++;
                else if (!p.same(next)) updated++;
            }
            differing = different;
            removed = deleted;
            changed = updated;
            unchanged = existing - changed - removed;
            added = total - (existing - removed);
            viewerChanged = !current.viewer.same(result.viewer);
            boolean any = false;
            for (String key : HEADERS) any |= !current.header(key).same(result.header(key));
            headersChanged = any;
            bufferChanged = current.buffer == null ? result.buffer != null : !current.buffer.same(result.buffer);
            httpChanged = current.http == null ? result.http != null : !current.http.same(result.http);
            activeConflict = conflict(activeId);
        }

        private boolean conflict(String id) {
            if (action == Action.CANCEL || id == null) return false;
            Profile old = original.profiles.get(id);
            return old == null || !old.same(result.profiles.get(id)) || !original.base.compatible(result.base)
                    || !original.viewer.profile.equals(result.viewer.profile);
        }

        public boolean canApply() { return !baseConflict && !activeConflict; }

        /** No guarda ni instala nada. Volver a consultar el perfil real antes de aceptar. */
        public CristalMetadata apply(String activeIdNow) {
            if (baseConflict) throw new IllegalStateException("Bases incompatibles");
            if (activeConflict || conflict(activeIdNow)) throw new IllegalStateException("Perfil activo en conflicto");
            return result;
        }

        public CristalMetadata cancel() { return original; }
    }

    private static void require(boolean ok, String field) {
        if (!ok) throw new IllegalArgumentException("Metadatos inválidos en " + field);
    }

    private static Map<?,?> object(Object obj, String name, String... keys) {
        require(obj instanceof Map, name);
        Map<?,?> map = (Map<?,?>) obj;
        require(keys.length == map.size(), name);
        for (String key : keys) require(map.containsKey(key), name + "." + key);
        return map;
    }

    private static List<?> array(Object obj, int size) {
        require(obj instanceof List && ((List<?>)obj).size() == size, "weights");
        return (List<?>)obj;
    }

    private static <E extends Enum<E>> E choice(Map<?,?> row, String key, E[] values) {
        Object raw = row.get(key);
        for (E e : values) {
            String expected = e.name().toLowerCase(java.util.Locale.ROOT).replace('_','-');
            if (expected.equals(raw)) return e;
        }
        throw new IllegalArgumentException("Valor inválido en " + key);
    }

    private static int integer(Map<?,?> row, String key, int low, int high) {
        Object n = row.get(key);
        require(n instanceof Integer && (Integer)n >= low && (Integer)n <= high, key);
        return (Integer)n;
    }

    private static double decimal(Object obj, String key, String high) {
        return decimal(obj,key,"0",high);
    }

    private static double decimal(Object obj, String key, String low, String high) {
        require(obj instanceof Integer || obj instanceof BigDecimal,key);
        BigDecimal n = obj instanceof Integer ? BigDecimal.valueOf((Integer)obj) : (BigDecimal)obj;
        require(n.compareTo(new BigDecimal(low)) >= 0 && n.compareTo(new BigDecimal(high)) <= 0, key);
        double d = n.doubleValue();
        require(n.signum() == 0 || d > 0, key);
        return d;
    }

    // Subconjunto cerrado de JSON. El esquema no admite booleanos, null ni texto libre.
    private static final class Parser {
        private final String text;
        private int index;
        Parser(String text) { this.text = text; }
        Object document() {
            Object root = value(0);
            skip();
            if (index != text.length()) throw error();
            return root;
        }
        private IllegalArgumentException error() {
            return new IllegalArgumentException("JSON inválido en posición " + index);
        }
        private char peek() { return index < text.length() ? text.charAt(index) : 0; }
        private void skip() {
            while (peek() == ' ' || peek() == '\t' || peek() == '\r' || peek() == '\n') index++;
        }
        private boolean take(char c) {
            if (peek() != c) return false;
            index++;
            return true;
        }
        private Object value(int depth) {
            if (depth > 5) throw error();
            skip();
            if (take('{')) {
                Map<String,Object> map = new LinkedHashMap<>();
                skip();
                if (take('}')) return map;
                do {
                    skip();
                    String key = string(64);
                    if ((depth != 1 && map.size() >= 12) || map.containsKey(key)) throw error();
                    skip();
                    if (!take(':')) throw error();
                    map.put(key, value(depth + 1));
                    skip();
                } while (take(','));
                if (!take('}')) throw error();
                return map;
            }
            if (take('[')) {
                List<Object> list = new ArrayList<>();
                skip();
                if (take(']')) return list;
                do {
                    if (list.size() >= 5) throw error();
                    list.add(value(depth + 1));
                    skip();
                } while (take(','));
                if (!take(']')) throw error();
                return list;
            }
            if (peek() == '"') return string(384);
            return number();
        }
        private String string(int limit) {
            if (!take('"')) throw error();
            StringBuilder buf = new StringBuilder();
            while (!take('"')) {
                if (index >= text.length() || buf.length() >= limit) throw error();
                char c = text.charAt(index++);
                if (c == '\\') {
                    if (take('u')) {
                        int v = 0;
                        for (int j = 0; j < 4; j++) {
                            char h = peek();
                            int d = h < 128 ? Character.digit(h,16) : -1;
                            if (d < 0) throw error();
                            v = 16*v + d;
                            index++;
                        }
                        c = (char)v;
                    } else if (take('/')) c = '/';
                    else if (take('"')) c = '"';
                    else if (take('\\')) c = '\\';
                    else throw error();
                }
                if (c < 32 || c > 126) throw error();
                buf.append(c);
            }
            return buf.toString();
        }
        private void digits() {
            int start = index;
            while (peek() >= '0' && peek() <= '9') index++;
            if (index == start) throw error();
        }
        private Number number() {
            int start = index;
            take('-');
            if (!take('0')) digits();
            boolean decimal = take('.');
            if (decimal) digits();
            if (take('e') || take('E')) {
                decimal = true;
                if (!take('+')) take('-');
                digits();
            }
            if (index - start > 64) throw error();
            String raw = text.substring(start,index);
            try {
                if (!decimal) return Integer.valueOf(raw);
                BigDecimal result = new BigDecimal(raw);
                if (result.scale() < -400 || result.scale() > 400) throw error();
                return result;
            } catch (NumberFormatException malformed) {
                throw error();
            }
        }
    }
}
