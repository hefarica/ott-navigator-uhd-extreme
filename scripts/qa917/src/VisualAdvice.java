package cristal.krystal;

import android.os.SystemClock;
import com.hfrc.ottnavigator.uhdextreme.playback.CoachOptions;
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackCoach;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

/**
 * Opt-in visual hints only. The renderer always owns its masks, limits and bypass.
 * No frame, account, source URI, channel, telemetry logs or playback data leaves here.
 * Network, JSON processing and timeouts run outside the sampling monitor.
 */
final class VisualAdvice {
    private VisualAdvice() {}
    private static final int N = 8, LIMIT = 16384;
    private static final long PERIOD = 60000L, LIFE = 15000L, RESPONSE = 8000L;
    private static final String LOCAL = "Imagen local";
    private static final String[] LABELS = {"Neutro","Limpieza","Contornos","Natural"};
    private static final String PROMPT =
        "Suggest one mild SDR picture adjustment. Return exactly NEUTRAL, CLEAN, EDGE or NATURAL. "
        +"No other text. Inputs are averages of eight low-resolution image samples. "
        +"grain is luma residual variance, edges and staticEdges are fractions, movement and "
        +"chroma are 0..255. Modes: 1 cleanup, 2 sports, 3 detail, 4 maximum, 5 automatic. "
        +"CLEAN only on flat noisy scenes. EDGE only on calm clean soft scenes. "
        +"Preserve natural texture, skin, grass and logos. When unsure return NEUTRAL.";

    private static boolean enabled, busy;
    private static long generation, next, validUntil, lastSample;
    private static int suggestion = -1, mode, count;
    private static String state = LOCAL;
    private static double grain, edges, motion, chroma, stationary;
    private static int turf, dark;
    private static ThreadPoolExecutor pool;
    // A changed configuration immediately invalidates a previous recommendation.
    // Store a weak identity only. No copied credentials are kept in a preference or cache.
    private static java.lang.ref.WeakReference<CoachOptions> owner;

    static synchronized void enable(boolean active) {
        enabled = active;
        reset();
        if (!active) {
            if (pool != null) pool.shutdown();
            pool = null;
        } else if (pool == null) {
            // Called from the explicit menu preference. Prestart away from rendering.
            try {
                pool = new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
                    new ArrayBlockingQueue<Runnable>(1),new ThreadFactory() {
                        public Thread newThread(Runnable r) {
                            Thread t = new Thread(r,"Cristal-Visual");
                            t.setDaemon(true);
                            return t;
                        }
                    });
                pool.prestartCoreThread();
            } catch (RuntimeException error) { enabled = false; pool = null; state = LOCAL; }
        }
    }
    private static void clearStats() {
        grain = edges = motion = chroma = stationary = 0;
        count = turf = dark = 0;
    }
    static synchronized void reset() {
        // Never reset the rate limiter or the worker exclusion on a zap, cut or toggle.
        generation++;
        owner = null;
        suggestion = -1;
        mode = 0;
        lastSample = validUntil = 0;
        clearStats();
        state = enabled ? "Esperando escena" : LOCAL;
    }
    private static CoachOptions options() {
        if (!enabled) return null;
        CoachOptions o = PlaybackCoach.INSTANCE.getOptions();
        if (owner != null && owner.get() != o) reset();
        if (o == null || !o.getInference()) {
            state = "Configura el LLM";
            return null;
        }
        return o;
    }
    static synchronized int value() {
        if (options() == null) return -1;
        if (suggestion >= 0 && SystemClock.elapsedRealtime() >= validUntil) {
            suggestion = -1;
            state = LOCAL;
        }
        return suggestion;
    }
    static synchronized String status() {
        value();
        return state;
    }
    // Called only for fresh, eligible SDR meter samples. Scene cuts are reset by the caller.
    static synchronized void sample(int flags, double g, double e, double m, double c, double s, int selected) {
        CoachOptions o = options();
        if (o == null) return;
        long now = SystemClock.elapsedRealtime();
        if (mode != selected || now-lastSample > 2500 || now < lastSample) reset();
        if (selected < 1 || selected > 5 || !(g >= 0 && g <= 65025 && e >= 0 && e <= 1 &&
            m >= 0 && m <= 54 && c >= 0 && c <= 255 && s >= 0 && s <= 1)) {
            reset();
            return;
        }
        mode = selected;
        lastSample = now;
        if (busy || now < next || pool == null) return;
        if (owner == null) owner = new java.lang.ref.WeakReference<CoachOptions>(o);
        grain += g; edges += e; motion += m; chroma += c; stationary += s;
        if ((flags & 16) != 0) turf++;
        if ((flags & 2) != 0) dark++;
        if (++count < N) return;
        Window request = new Window(o,now);
        clearStats();
        busy = true;
        next = now+PERIOD;
        state = "Consulta visual";
        try { pool.execute(request); }
        catch (RuntimeException blocked) { state = LOCAL; busy = false; }
    }

    private static final class Window implements Runnable {
        final long epoch, at;
        final CoachOptions config;
        final int selected, green, shadows;
        final double g, e, m, c, s;
        Window(CoachOptions options, long now) {
            config = options; epoch = generation; at = now; selected = mode;
            g = grain/N; e = edges/N; m = motion/N; c = chroma/N; s = stationary/N;
            green = turf; shadows = dark;
        }
        private boolean validLocked() {
            return epoch == generation && enabled && config == PlaybackCoach.INSTANCE.getOptions()
                && config.getInference() && SystemClock.elapsedRealtime()-at < RESPONSE;
        }
        private boolean valid() {
            synchronized (VisualAdvice.class) { return validLocked(); }
        }
        public void run() {
            int hint = -1;
            try {
                if (valid()) hint = post();
            } catch (Exception | StackOverflowError ignored) {
                // Error messages may contain endpoint or authorization data.
            } finally {
                synchronized (VisualAdvice.class) {
                    busy = false;
                    if (epoch == generation) {
                        suggestion = validLocked() ? hint : -1;
                        validUntil = at+LIFE;
                        state = suggestion < 0 ? LOCAL : LABELS[suggestion];
                    }
                }
            }
        }
        private double round(double x) { return Math.round(x*1000)/1000.0; }
        private byte[] request() throws Exception {
            JSONObject facts = new JSONObject().put("mode",selected).put("grain",round(g))
                .put("edges",round(e)).put("movement",round(m)).put("chroma",round(c))
                .put("staticEdges",round(s)).put("turfFraction",green/(double)N)
                .put("darkFraction",shadows/(double)N);
            JSONArray messages = new JSONArray()
                .put(new JSONObject().put("role","system").put("content",PROMPT))
                .put(new JSONObject().put("role","user").put("content",facts.toString()));
            return new JSONObject().put("messages",messages).put("model",config.getModel())
                .put("max_tokens",12).toString().getBytes("UTF-8");
        }
        private int post() throws Exception {
            URI u = new URI(config.getUrl());
            if (!"https".equalsIgnoreCase(u.getScheme()) || u.getHost() == null ||
                u.getUserInfo() != null || u.getRawQuery() != null || u.getFragment() != null ||
                !u.getRawPath().endsWith("/chat/completions") || u.getPort() > 65535 ||
                u.getRawPath().contains("/../") || u.getRawPath().contains("%") ||
                u.getPort() == 0 || !u.normalize().equals(u)) return -1;
            String key = config.getKey();
            if (key.length() > 4096 || key.length() == 0 || config.getModel().trim().isEmpty()
                    || config.getModel().length() > 256) return -1;
            for (int j=0;j<key.length();j++) if (key.charAt(j)<=32 || key.charAt(j)>=127) return -1;
            byte[] body = request();
            if (!valid()) return -1;
            HttpsURLConnection conn = (HttpsURLConnection)u.toURL().openConnection();
            try {
                conn.setInstanceFollowRedirects(false);
                conn.setUseCaches(false);
                conn.setConnectTimeout(2500);
                conn.setReadTimeout(3500);
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setFixedLengthStreamingMode(body.length);
                conn.setRequestProperty("Content-Type","application/json; charset=utf-8");
                conn.setRequestProperty("Authorization","Bearer "+key);
                synchronized (VisualAdvice.class) {
                    if (!validLocked()) return -1;
                    next = SystemClock.elapsedRealtime()+PERIOD;
                }
                try (OutputStream out = conn.getOutputStream()) {
                    if (!valid()) return -1;
                    out.write(body);
                }
                if (!valid() || conn.getResponseCode() != 200 || conn.getContentLength() > LIMIT) return -1;
                try (InputStream in = conn.getInputStream()) {
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    byte[] block = new byte[1024];
                    while (valid()) {
                        int n = in.read(block);
                        if (n < 0) return parse(buffer.toString("UTF-8"));
                        if (n == 0 || buffer.size()+n > LIMIT) return -1;
                        buffer.write(block,0,n);
                    }
                    return -1;
                }
            } finally { conn.disconnect(); }
        }
    }

    private static int parse(String data) throws Exception {
        JSONTokener parser = new JSONTokener(data);
        JSONObject response = new JSONObject(parser);
        if (parser.nextClean() != 0 || response.has("error")) return -1;
        JSONArray choices = response.getJSONArray("choices");
        if (choices.length()!=1) return -1;
        JSONObject choice = choices.getJSONObject(0);
        if (!"stop".equals(choice.optString("finish_reason","stop"))) return -1;
        JSONObject msg = choice.getJSONObject("message");
        if (msg.has("tool_calls") || msg.has("function_call")) return -1;
        Object content = msg.get("content");
        if (!(content instanceof String)) return -1;
        String text = ((String)content).trim();
        if ("NEUTRAL".equals(text)) return 0;
        if ("CLEAN".equals(text)) return 1;
        if ("EDGE".equals(text)) return 2;
        if ("NATURAL".equals(text)) return 3;
        return -1;
    }
}
