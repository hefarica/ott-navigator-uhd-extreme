package cristal.entrega;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A single authenticated player session. Never opens a stream, constructs a URL,
 * edits a query, starts a probe, logs a token or persists a playback address.
 * Known responses outrank URL hints. A playlist remains a playlist regardless
 * of the format of its media fragments.
 */
public final class KrystalDeliverySelector {
    private KrystalDeliverySelector() {}

    enum Kind {
        UNKNOWN, PROGRESSIVE, PROGRESSIVE_MP4, CMAF_FMP4, MPEG_TS,
        HLS, HLS_TS, HLS_FMP4, LL_HLS, DASH, LL_DASH;

        boolean hls() { return this == HLS || this == HLS_TS || this == HLS_FMP4 || this == LL_HLS; }
        boolean dash() { return this == DASH || this == LL_DASH; }
    }

    private static final int LIMIT = 32768;
    private static final class History extends LinkedHashMap<String, Kind> {
        private static final long serialVersionUID = 1L;
        @Override protected boolean removeEldestEntry(Map.Entry<String, Kind> entry) {
            return size() > 128;
        }
    }
    private static final History learned = new History();
    private static final History failed = new History();
    private static final History children = new History();
    private static final History media = new History();
    private static String pref = "auto";
    // Device policy survives an account change. Fail closed for optional features.
    private static List<String> ladder = Collections.singletonList("mpeg_ts");
    private static boolean labActive;
    private static String activeKey;
    // Only the alternate for the active request, discarded on use, zap or disconnect.
    private static String fallback;
    private static boolean live;
    private static Kind initial = Kind.UNKNOWN;
    private static long generation;

    public static synchronized void clear() {
        generation++;
        activeKey = fallback = null;
        initial = Kind.UNKNOWN;
        live = false;
        learned.clear();
        children.clear();
        media.clear();
        failed.clear();
    }

    public static synchronized void prefer(String mode) {
        pref = "ts".equals(mode) || "hls".equals(mode) || "ll-hls".equals(mode) ||
                "dash".equals(mode) ? mode : "auto";
    }

    /** Accept only the effective, gated routes from LabBoot, never the proposed ladder. */
    public static synchronized void policy(List<String> containers, boolean active) {
        List<String> routes = new ArrayList<>(6);
        if (active && containers != null) {
            for (String c : containers) {
                if (("ll_hls".equals(c) || "dash_ll".equals(c) || "dash".equals(c) || "hls_fmp4".equals(c)
                        || "hls_ts".equals(c) || "mpeg_ts".equals(c)) && !routes.contains(c))
                    routes.add(c);
            }
        }
        labActive = !routes.isEmpty();
        ladder = labActive ? routes : Collections.singletonList("mpeg_ts");
    }

    private static String fingerprint(String url) {
        if (url == null || url.isEmpty()) return "";
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
            return new String(hash, StandardCharsets.ISO_8859_1);
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("SHA-256 unavailable");
        }
    }

    static URI web(String url) {
        if (url == null || url.isEmpty() || url.length() > 16384) return null;
        try {
            URI u = new URI(url);
            String scheme = u.getScheme();
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) return null;
            if (u.getHost() == null || u.getRawUserInfo() != null || u.getPort() > 65535 || u.getPort() == 0) return null;
            return u;
        } catch (URISyntaxException bad) {
            return null;
        }
    }

    private static int port(URI u) {
        return u.getPort() >= 0 ? u.getPort() : "https".equalsIgnoreCase(u.getScheme()) ? 443 : 80;
    }

    private static boolean sameOrigin(URI base, URI candidate) {
        return base != null && candidate != null && base.getScheme().equalsIgnoreCase(candidate.getScheme())
                && base.getHost().equalsIgnoreCase(candidate.getHost()) && port(base) == port(candidate);
    }

    /** Only a routing hint. In particular .m4s or .mp4 is not proof of CMAF. */
    private static Kind hint(URI uri) {
        if (uri == null) return Kind.UNKNOWN;
        String path = uri.getRawPath().toLowerCase(Locale.ROOT);
        if (path.endsWith(".mpd")) return Kind.DASH;
        if (path.endsWith(".m3u8") || path.endsWith(".m3u")) return Kind.HLS;
        if (path.endsWith(".ts") || path.endsWith(".m2ts")) return Kind.MPEG_TS;
        if (path.endsWith(".mp4") || path.endsWith(".m4v") || path.endsWith(".mov")) return Kind.PROGRESSIVE_MP4;
        if (path.endsWith(".mkv") || path.endsWith(".webm") || path.endsWith(".mpg")
                || path.endsWith(".flv") || path.endsWith(".avi") || path.endsWith(".ps")) return Kind.PROGRESSIVE;
        return Kind.UNKNOWN;
    }

    private static Kind route(String url, String key) {
        Kind identified = learned.get(key);
        if (identified != null) return identified;
        return key.equals(activeKey) ? initial : hint(web(url));
    }

    // A family hint can choose an ordinary request. Only observed bytes activate LL.
    // A contradictory fragment rules out the corresponding combination on the next zap.
    private static int position(Kind k, String key) {
        Kind fragment = media.get(key);
        for (int i = 0; i < ladder.size(); i++) {
            String c = ladder.get(i);
            if ("mpeg_ts".equals(c) && k == Kind.MPEG_TS) return i;
            if ("dash".equals(c) && k.dash()) return i;
            if ("dash_ll".equals(c) && k == Kind.LL_DASH) return i;
            if (!k.hls()) continue;
            if ("ll_hls".equals(c) && k == Kind.LL_HLS && fragment != Kind.HLS_TS) return i;
            if ("hls_fmp4".equals(c) && k != Kind.HLS_TS && fragment != Kind.HLS_TS) return i;
            if ("hls_ts".equals(c) && k != Kind.HLS_FMP4 && fragment != Kind.HLS_FMP4) return i;
        }
        // An LL-only family can start with an ordinary manifest request. Once observed,
        // do not rank a conventional playlist as an LL source, even in explicit mode.
        if (k == Kind.DASH && !learned.containsKey(key)) return ladder.indexOf("dash_ll");
        if (k == Kind.HLS && !learned.containsKey(key)) return ladder.indexOf("ll_hls");
        return -1;
    }

    private static int rank(Kind k, String key) {
        int index = position(k, key);
        // An HLS-only account must remain playable with the 90511 compatibility policy.
        if (index < 0) return k.hls() ? 3 : k == Kind.MPEG_TS ? 2 : 1;
        boolean requested = "ts".equals(pref) && k == Kind.MPEG_TS
                || "dash".equals(pref) && k.dash() || "hls".equals(pref) && k.hls()
                || "ll-hls".equals(pref) && k.hls() && ladder.contains("ll_hls");
        return (requested ? 200 : 100) - index;
    }

    public static boolean offered(Collection<String> allowed, String name) {
        if (allowed == null || name == null) return false;
        for (String s : allowed) if (s != null && (name.equalsIgnoreCase(s.trim())
                || "m3u8".equalsIgnoreCase(name) && "hls".equalsIgnoreCase(s.trim()))) return true;
        return false;
    }

    /**
     * Only the two documented Xtream output tokens may create panel routes.
     * direct_source, when present, is already a complete provider-supplied address.
     * Never forward a panel identity to an unrelated host or rewrite a signed link.
     */
    public static synchronized String select(String base, Collection<String> allowed,
            String direct, String ts, String hls) {
        URI origin = web(base);
        if (!offered(allowed, "ts") || !sameOrigin(origin, web(ts))) ts = null;
        if (!offered(allowed, "m3u8") || !sameOrigin(origin, web(hls))) hls = null;
        URI provided = web(direct);
        if (!sameOrigin(origin, provided)) direct = null;
        // A direct TS/HLS link cannot override the authenticated account's output list.
        Kind supplied = hint(provided);
        if (supplied == Kind.MPEG_TS && !offered(allowed, "ts")) direct = null;
        if (supplied.hls() && !offered(allowed, "m3u8") && !offered(allowed, "hls")) direct = null;
        String best = null;
        int score = Integer.MIN_VALUE;
        Kind choice = Kind.UNKNOWN;
        for (String candidate : new String[]{direct, hls, ts}) {
            if (candidate == null) continue;
            String key = fingerprint(candidate);
            Kind k = learned.get(key);
            if (k == null) k = hint(web(candidate));
            int points = rank(k, key);
            if (failed.containsKey(key)) points -= 300;
            if (points > score) {
                best = candidate;
                choice = k;
                score = points;
            }
        }
        if (best == null) {
            begin(null, false, Kind.UNKNOWN, null);
            return null;
        }
        Kind knownAlternate = ts == null ? null : learned.get(fingerprint(ts));
        if (knownAlternate != null && knownAlternate != Kind.MPEG_TS) ts = null;
        begin(best, true, choice, best.equals(ts) || choice == Kind.MPEG_TS ? null : ts);
        return best;
    }

    /** External playlist is an explicitly supplied link and may be opaque. */
    public static synchronized String external(String url) {
        URI uri = web(url);
        if (uri == null) {
            begin(null, false, Kind.UNKNOWN, null);
            return null;
        }
        Kind kind = hint(uri);
        begin(url, false, kind == Kind.UNKNOWN ? Kind.HLS : kind, null);
        return url;
    }

    private static void begin(String url, boolean isLive, Kind kind, String tsFallback) {
        generation++;
        activeKey = url == null ? null : fingerprint(url);
        initial = kind;
        live = isLive;
        fallback = tsFallback;
        children.clear();
    }

    /** For an initial, non-HTTP container/manifest error only. Caller owns that guard. */
    public static synchronized String takeTsFallback(String failedUrl) {
        if (!live || fallback == null || !ladder.contains("mpeg_ts")
                || !fingerprint(failedUrl).equals(activeKey)) return null;
        String alternative = fallback;
        failed.put(activeKey, initial);
        begin(alternative, true, Kind.MPEG_TS, null);
        return alternative;
    }

    public static synchronized boolean isLive(String url) {
        return live && fingerprint(url).equals(activeKey);
    }

    public static synchronized boolean isDash(String url) {
        return route(url, fingerprint(url)).dash();
    }

    public static synchronized boolean isLowLatency(String url) {
        String key = fingerprint(url);
        return lowLatency(route(url, key), key);
    }

    private static boolean lowLatency(Kind kind, String key) {
        if (kind != Kind.LL_HLS && kind != Kind.LL_DASH) return false;
        int index = position(kind, key);
        return index >= 0 && (kind == Kind.LL_HLS ? "ll_hls" : "dash_ll").equals(ladder.get(index));
    }

    /** Report effective policy independently of describe(), which retains wire evidence. */
    public static synchronized String policyStatus(String url) {
        String key = fingerprint(url);
        Kind k = route(url, key);
        if ((k == Kind.LL_HLS || k == Kind.LL_DASH) && !lowLatency(k, key))
            return k.name() + "_BLOCKED";
        int index = position(k, key);
        if (index < 0) return k.hls() ? "COMPAT_HLS" : k.dash() ? "COMPAT_DASH" : "COMPAT_DIRECT";
        if (!labActive) return "TS_90511";
        if (k == Kind.HLS || k == Kind.DASH && !learned.containsKey(key))
            return "LAB_" + k.name() + "_PENDING";
        return "LAB_" + ladder.get(index).toUpperCase(Locale.ROOT);
    }

    public static synchronized boolean isFragmented(String url) {
        String key = fingerprint(url);
        Kind kind = route(url, key);
        return kind == Kind.CMAF_FMP4 || kind.hls() && media.get(key) == Kind.HLS_FMP4;
    }

    /** Binary-compatible with the 921 StreamFormat enum. DASH is dispatched separately. */
    public static synchronized String format(String url) {
        Kind k = route(url, fingerprint(url));
        if (k.hls()) return "HLS";
        if (k == Kind.MPEG_TS || k == Kind.PROGRESSIVE_MP4 || k == Kind.CMAF_FMP4) return k.name();
        return "UNKNOWN";
    }

    /** A non-sensitive diagnostic. No input text is returned. */
    public static synchronized String describe(String url) {
        String key = fingerprint(url);
        Kind k = route(url, key);
        String delivery = k == Kind.LL_HLS && media.get(key) == Kind.HLS_FMP4 ? "LL_HLS_FMP4" : k.name();
        return delivery + (learned.containsKey(key) ? "_OBSERVED" : "_HINT");
    }

    // Only keep fingerprints of explicit entries in an observed HLS playlist.
    static void child(URI base, String relative, Kind kind) {
        if (base == null || relative.isEmpty() || relative.length() > 4096) return;
        try {
            URI absolute = base.resolve(new URI(relative));
            String address = absolute.toString();
            if (web(address) != null) {
                String key = fingerprint(address);
                if (!key.equals(activeKey)) children.put(key, kind);
            }
        } catch (URISyntaxException | IllegalArgumentException ignored) {
            // A malformed URI does not prevent ordinary Media3 playback.
        }
    }

    /** Inspect only bytes returned by the caller's existing playback request. */
    public static synchronized void observe(String url, String mime, byte[] prefix, int count) {
        accept(url, mime, prefix, count, generation);
    }

    private static synchronized void accept(String url, String mime, byte[] bytes, int count, long session) {
        if (session != generation || activeKey == null) return;
        String key = fingerprint(url);
        boolean primary = activeKey.equals(key);
        Kind child = children.get(key);
        if (!primary && child == null) return;
        int n = bytes == null ? 0 : Math.min(Math.min(count, bytes.length), LIMIT);
        if (n <= 0) return;
        Kind fact = DeliveryEvidence.identify(web(url), mime, bytes, n, primary || child == Kind.HLS);
        if (fact == Kind.UNKNOWN) return;
        Kind before = learned.get(activeKey);
        if (!primary) {
            // Fragments can refine an HLS route, never replace it with a progressive route.
            if (before == null || !before.hls()) return;
            if (child == Kind.HLS) {
                if (!fact.hls()) return;
            } else {
                if (fact == Kind.CMAF_FMP4) fact = Kind.HLS_FMP4;
                else if (fact == Kind.MPEG_TS) fact = Kind.HLS_TS;
                else return;
                media.put(activeKey, fact);
                if (before == Kind.LL_HLS) return;
            }
        }
        if (fact == Kind.HLS && before != null && before.hls()) {
            if (before == Kind.LL_HLS && !DeliveryEvidence.mediaPlaylist(bytes,n)) return;
            if (media.containsKey(activeKey)) fact = media.get(activeKey);
        }
        if (!fact.hls()) media.remove(activeKey);
        learned.put(activeKey, fact);
        failed.remove(activeKey);
    }

    /** No reads in advance. Capture once on EOF, close or the bounded prefix limit. */
    public static synchronized InputStream wrap(String url, String mime, InputStream source) {
        if (source == null || activeKey == null) return source;
        String key = fingerprint(url);
        if (!key.equals(activeKey) && !children.containsKey(key)) return source;
        return new PassiveInput(source, url, mime, generation);
    }

    private static final class PassiveInput extends FilterInputStream {
        private final String url, mime;
        private final long session;
        private byte[] prefix = new byte[2048];
        private int used;
        PassiveInput(InputStream input, String url, String mime, long session) {
            super(input);
            this.url = url;
            this.mime = mime;
            this.session = session;
        }
        private void finish() {
            byte[] data = prefix;
            prefix = null;
            if (data != null && used > 0) accept(url, mime, data, used, session);
        }
        private void record(byte[] data, int off, int n) {
            if (prefix == null || n == 0) return;
            if (n < 0) { finish(); return; }
            int amount = Math.min(n, LIMIT - used);
            if (amount + used > prefix.length) prefix = java.util.Arrays.copyOf(prefix, LIMIT);
            if (data == null) prefix[used] = (byte)off;
            else System.arraycopy(data, off, prefix, used, amount);
            used += amount;
            if (used == LIMIT || used >= 576 && DeliveryEvidence.ts(prefix, used)) finish();
        }
        @Override public int read() throws IOException {
            int b = in.read();
            record(null, b, b < 0 ? -1 : 1);
            return b;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            int n = in.read(b, off, len);
            record(b, off, n);
            return n;
        }
        @Override public long skip(long n) throws IOException {
            long k = in.skip(n);
            if (k > 0) finish();
            return k;
        }
        @Override public synchronized void reset() throws IOException {
            in.reset();
            finish();
        }
        @Override public void close() throws IOException {
            try { finish(); } finally { super.close(); }
        }
    }
}
