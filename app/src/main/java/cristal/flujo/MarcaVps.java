package cristal.flujo;

import java.util.ArrayDeque;
import java.util.regex.Pattern;

/**
 * Registro transitorio de respuestas de un VPS que ofrece X-Cristal-Trace.
 * No inicia peticiones. Todos los tiempos son milisegundos monotónicos.
 */
public final class MarcaVps {
    private static final int CAPACITY = 128;
    private static final ArrayDeque<String> EVENTS = new ArrayDeque<>(CAPACITY);
    private static final Pattern ID = Pattern.compile("[0-9a-f]{32}");
    private static final Pattern NUMBER = Pattern.compile("-1|0|[1-9][0-9]{0,18}");
    private static long sinceMs;

    private MarcaVps() {}

    private static long number(String text) {
        if (!NUMBER.matcher(text).matches()) throw new NumberFormatException();
        return Long.parseLong(text);
    }

    private static String stamp(long value) {
        return value < 0 ? "null" : Long.toString(value);
    }

    /** El emisor solo entrega el valor de la cabecera, jamás la solicitud ni la URL. */
    public static synchronized void capture(String header, long reqMs, long headersMs, int status) {
        if (header == null || header.length() > 120 || reqMs < sinceMs || headersMs < reqMs
                || status < 100 || status > 599) return;
        String[] parts = header.split(";",-1);
        if (parts.length != 6 || !"v1".equals(parts[0]) || !ID.matcher(parts[1]).matches()) return;
        long seq, recv, store, serve;
        try {
            seq = number(parts[2]);
            recv = number(parts[3]);
            store = number(parts[4]);
            serve = number(parts[5]);
        } catch (NumberFormatException invalid) {
            return;
        }
        if (store >= 0 && (recv < 0 || store < recv)) return;
        if (serve >= 0 && (serve < store || serve < recv)) return;
        // El instante de envío remoto está entre la petición y los encabezados locales.
        // Es un intervalo de desfase VPS menos APK. No es una latencia medida.
        String low = serve < 0 ? "null" : Long.toString(serve - headersMs);
        String high = serve < 0 ? "null" : Long.toString(serve - reqMs);
        String event = "{\"tipo\":\"apk\",\"timeline_id\":\"" + parts[1] + "\",\"seq\":" + stamp(seq)
                + ",\"t_recv\":" + stamp(recv) + ",\"t_store\":" + stamp(store) + ",\"t_serve\":" + stamp(serve)
                + ",\"status\":" + status + ",\"t_apk_req\":" + reqMs + ",\"t_apk_headers\":" + headersMs
                + ",\"offset_min_ms\":" + low + ",\"offset_max_ms\":" + high
                + ",\"t_decode\":null,\"t_render\":null}";
        if (EVENTS.size() == CAPACITY) EVENTS.removeFirst();
        EVENTS.addLast(event);
    }

    /** Devuelve y vacía la ventana en orden de llegada de respuestas. */
    public static synchronized String drain() {
        StringBuilder out = new StringBuilder("[");
        while (!EVENTS.isEmpty()) {
            if (out.length() > 1) out.append(',');
            out.append(EVENTS.removeFirst());
        }
        return out.append(']').toString();
    }

    public static synchronized void reset() { reset(0L); }

    /** Con el mismo reloj usado en capture también descarta respuestas tardías del canal anterior. */
    public static synchronized void reset(long zapMs) {
        EVENTS.clear();
        sinceMs = Math.max(0L,zapMs);
    }
}
