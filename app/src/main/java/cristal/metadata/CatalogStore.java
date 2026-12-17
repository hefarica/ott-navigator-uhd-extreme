package cristal.metadata;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.regex.Pattern;

import cristal.metadata.CristalMetadata.Buffer;
import cristal.metadata.CristalMetadata.Header;
import cristal.metadata.CristalMetadata.Http;
import cristal.metadata.CristalMetadata.Network;
import cristal.metadata.CristalMetadata.Profile;
import cristal.metadata.CristalMetadata.Viewer;
import cristal.metadata.CristalMetadata.Weights;

/** Límite de confianza de la edición local. Todas las escrituras pasan por el mismo verificador. */
final class CatalogStore {
    static final int LAB_BUILD = 90524;
    private final File directory, destination;
    private final byte[] toma, contours, visual;
    private final int appBuild;
    private final boolean verifiedLab4;
    private static final String T = "[A-Za-z0-9!#$%&'*+.^_`|~-]+";
    private static final String Q = "(?:0(?:\\.[0-9]{0,3})?|1(?:\\.0{0,3})?)";
    private static final Pattern MIME = Pattern.compile(T + "/" + T
            + "(?: *; *(?:q *= *" + Q + "|charset *= *" + T + "))*", Pattern.CASE_INSENSITIVE);
    private static final Pattern LANGUAGE = Pattern.compile("(?:\\*|[a-zA-Z]{1,8}(?:-[A-Za-z0-9]{1,8})*)(?: *; *q *= *" + Q + ")?",
            Pattern.CASE_INSENSITIVE);

    CatalogStore(File directory, int appBuild, byte[] toma, byte[] contours, byte[] visual) {
        this(directory, appBuild, toma, contours, visual, null, null, null);
    }

    CatalogStore(File directory, int appBuild, byte[] toma, byte[] contours, byte[] visual,
                 byte[] lab4, byte[] contours4, byte[] lut4) {
        if (appBuild != LAB_BUILD || directory == null || toma == null || contours == null || visual == null)
            throw new IllegalArgumentException("Compilación o recursos incompatibles");
        this.directory = directory;
        this.destination = new File(directory, "cristal-catalog.bin");
        this.appBuild = appBuild;
        this.toma = toma.clone();
        this.contours = contours.clone();
        this.visual = visual.clone();
        if (!CristalMetadata.matches(this.toma, CristalMetadata.TOMA_SHA256)
                || !CristalMetadata.matches(this.contours, CristalMetadata.CONTOURS_SHA256)
                || !CristalMetadata.matches(this.visual, CristalMetadata.VISUAL_SHA256))
            throw new IllegalArgumentException("Recursos locales alterados");
        verifiedLab4 = CristalMetadata.matches(lab4, CristalMetadata.LAB4_SHA256)
                && CristalMetadata.matches(contours4, CristalMetadata.CONTOURS4_SHA256)
                && CristalMetadata.matches(lut4, CristalMetadata.LUT4_SHA256);
        if (!verifiedLab4 && (lab4 != null || contours4 != null || lut4 != null))
            throw new IllegalArgumentException("Recursos LAB 4 alterados");
    }

    private static void preferences(String value, Pattern allowed) {
        for (String part : value.split(",", -1)) {
            if (!allowed.matcher(part.trim()).matches())
                throw new IllegalArgumentException("Preferencia HTTP no admitida");
        }
    }

    CristalMetadata verify(byte[] input) {
        CristalMetadata m = CristalMetadata.parse(input);
        boolean legacy = (m.base.build == CristalMetadata.BUILD || m.base.build == 90523
                || m.base.build == appBuild) && m.base.isLegacy();
        boolean modern = verifiedLab4 && m.base.build == appBuild && m.base.isLab4();
        if (!legacy && !modern)
            throw new IllegalArgumentException("El catálogo no corresponde a los recursos instalados");
        if (m.http != null) {
            preferences(m.http.h1Accept, MIME);
            preferences(m.http.h2Accept, MIME);
            preferences(m.http.h3Accept, MIME);
            preferences(m.http.h1AcceptLanguage, LANGUAGE);
        }
        return m;
    }

    static byte[] bytes(InputStream stream) throws IOException {
        if (stream == null) throw new IOException("Sin acceso al archivo");
        try (InputStream in = stream) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] block = new byte[8192];
            int read;
            while ((read = in.read(block)) != -1) {
                if (read <= 0 || read > CristalMetadata.MAX_BYTES - out.size()) throw new IOException("Tamaño inválido");
                out.write(block,0,read);
            }
            return out.toByteArray();
        }
    }

    // Sin preferencias explícitas usa la señal real. El ID nativo solo desempata o suple datos ausentes.
    static Profile select(CristalMetadata m, String nativeId, int height, double fps) {
        if (m == null) return null;
        if (!"AUTO".equals(m.viewer.profile)) return m.profiles.get(m.viewer.profile);
        Profile nativeProfile = m.profiles.get(nativeId);
        if (height <= 0) return nativeProfile;
        String resolution = height + "p";
        double best = Double.POSITIVE_INFINITY;
        boolean tie = false, nativeMatches = false;
        Profile selected = null;
        for (Profile p : m.profiles.values()) {
            if (p.network == null || !resolution.equals(p.network.resolution)) continue;
            double delta = fps > 0 && fps <= 240 ? Math.abs(p.network.fps - fps) : 0;
            if (delta < best - 1e-9) {
                selected = p;
                best = delta;
                tie = false;
                nativeMatches = p == nativeProfile;
            } else if (Math.abs(delta-best) <= 1e-9) {
                tie = true;
                nativeMatches |= p == nativeProfile;
            }
        }
        if (selected == null) return nativeProfile;
        if (tie) return nativeMatches ? nativeProfile : null;
        return selected;
    }

    static final class State {
        final CristalMetadata data;
        final boolean enabled;
        State(CristalMetadata data, boolean enabled) {
            this.data = data;
            this.enabled = enabled && data != null;
        }
        CristalMetadata active() { return enabled ? data : null; }
    }

    private static byte[] checksum(int enabled, byte[] json) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update((byte)enabled);
            return digest.digest(json);
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    State load() throws IOException {
        if (!destination.exists()) return new State(null,false);
        try (FileInputStream in = new FileInputStream(destination)) {
            int enabled = in.read();
            if (enabled != 0 && enabled != 1) throw new IOException("Estado inválido");
            byte[] expected = new byte[32];
            new java.io.DataInputStream(in).readFully(expected);
            byte[] json = bytes(in);
            if (!MessageDigest.isEqual(checksum(enabled,json),expected)) throw new IOException("Catálogo incompleto");
            return new State(verify(json), enabled == 1);
        }
    }

    // Se escribe y sincroniza fuera del bloqueo del reproductor. Solo el cambio de nombre publica el archivo.
    final class Pending implements java.io.Closeable {
        final State value;
        private File temporary;
        Pending(State value, File temporary) { this.value = value; this.temporary = temporary; }
        State commit() throws IOException {
            if (temporary == null) throw new IOException("El catálogo ya fue publicado");
            if (!temporary.renameTo(destination)) {
                if (File.separatorChar != '\\') throw new IOException("No se guardó el catálogo");
                WindowsHost.replace(temporary, destination);
            }
            temporary = null;
            return value;
        }
        @Override public void close() { if (temporary != null) temporary.delete(); }
    }

    // Windows File.renameTo refuses an existing target. Keep the same atomic
    // replacement guarantee on the host. Never remove the last valid file first.
    private static final class WindowsHost {
        static void replace(File from,File to) throws IOException {
            java.nio.file.Files.move(from.toPath(),to.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    Pending prepare(CristalMetadata m, String profile, boolean enabled) throws IOException {
        byte[] json = encode(m,profile);
        CristalMetadata validated = verify(json);
        File temp = File.createTempFile("catalog-", ".tmp",directory);
        boolean complete = false;
        try {
            try (FileOutputStream out = new FileOutputStream(temp)) {
                int flag = enabled ? 1 : 0;
                out.write(flag);
                out.write(checksum(flag,json));
                out.write(json);
                out.getFD().sync();
            }
            complete = true;
            return new Pending(new State(validated,enabled),temp);
        } finally {
            if (!complete) temp.delete();
        }
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\","\\\\").replace("\"","\\\"") + "\"";
    }
    private static String enumName(Enum<?> e) {
        return e.name().toLowerCase(Locale.ROOT).replace('_','-');
    }
    private static StringBuilder field(StringBuilder out, String key, Object value) {
        if (out.charAt(out.length()-1) != '{') out.append(',');
        out.append(quote(key)).append(':');
        if (value instanceof Enum) value = enumName((Enum<?>)value);
        return value instanceof String ? out.append(quote((String)value)) : out.append(value);
    }
    private static void object(StringBuilder out, String key) {
        if (out.charAt(out.length()-1) != '{') out.append(',');
        out.append(quote(key)).append(":{");
    }

    /** Serializa solo los campos conocidos, sin rutas de documentos ni datos de otros módulos. */
    static byte[] encode(CristalMetadata m, String profile) {
        if (!"AUTO".equals(profile) && !m.profiles.containsKey(profile)) throw new IllegalArgumentException("Perfil ausente");
        StringBuilder s = new StringBuilder("{");
        field(s,"schema",m.schema);
        object(s,"base");
        field(s,"build",m.base.build); field(s,"toma",m.base.toma);
        field(s,"contours",m.base.contours); field(s,"visual",m.base.visual); s.append('}');
        Viewer v = m.viewer;
        object(s,"viewer");
        field(s,"program",v.program); field(s,"taste",v.taste); field(s,"mode",v.mode);
        field(s,"effective_mode",v.effectiveMode); field(s,"profile",profile);
        field(s,"transport",v.transport); field(s,"reserve",v.reserve); s.append('}');
        object(s,"headers");
        for (Header h : m.headers.values()) {
            object(s,h.id);
            field(s,"timeout_ms",h.timeoutMs); field(s,"retries",h.retries); field(s,"encoding",h.encoding);
            s.append('}');
        }
        s.append('}');
        Buffer b = m.buffer;
        if (b != null) {
            object(s,"buffer");
            field(s,"preset",b.preset); field(s,"source_mbps",b.sourceMbps); field(s,"reserve_s",b.reserveS);
            field(s,"target_s",b.targetS); field(s,"refill_s",b.refillS); field(s,"margin",b.margin);
            field(s,"pressure",b.pressure); field(s,"prefetch_factor_n5",b.prefetchFactorN5);
            field(s,"abr_margin_n5",b.abrMarginN5); s.append('}');
        }
        Http h = m.http;
        if (h != null) {
            object(s,"http");
            field(s,"h1_accept",h.h1Accept); field(s,"h1_accept_language",h.h1AcceptLanguage);
            field(s,"h2_accept",h.h2Accept); field(s,"h3_accept",h.h3Accept); s.append('}');
        }
        object(s,"profiles");
        for (Profile p : m.profiles.values()) {
            object(s,p.id);
            field(s,"target_s",p.targetS); field(s,"max_s",p.maxS); field(s,"startup_ms",p.startupMs);
            field(s,"resume_ms",p.resumeMs); field(s,"prefetch_segments",p.prefetchSegments);
            field(s,"denoiseMilli",p.denoiseMilli); field(s,"detailMilli",p.detailMilli); field(s,"intensity",p.intensity);
            Network n = p.network;
            if (n != null) {
                object(s,"network");
                field(s,"resolution",n.resolution); field(s,"fps",n.fps); field(s,"source_mbps",n.sourceMbps);
                field(s,"reserve_s",n.reserveS); field(s,"refill_s",n.refillS); field(s,"margin",n.margin);
                field(s,"available_mbps",n.availableMbps); s.append('}');
            }
            s.append(",\"weights\":[");
            boolean comma = false;
            for (Weights w : p.weights) {
                if (comma) s.append(',');
                s.append('[').append(w.denoise).append(',').append(w.sharpen).append(',')
                        .append(w.vibrance).append(',').append(w.microcontrast).append(']');
                comma = true;
            }
            s.append("]}");
            if (s.length() > CristalMetadata.MAX_BYTES) throw new IllegalArgumentException("Catálogo demasiado grande");
        }
        return s.append("}}").toString().getBytes(StandardCharsets.UTF_8);
    }
}
