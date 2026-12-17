package cristal.flujo;

import org.json.JSONObject;

/** Reserva para el catálogo TOMA 3 con Voraz y su ampliación LAB 4.
 * El llamador valida el archivo, elige el perfil y resuelve LL y ajustes del usuario.
 * No convierte la reserva histórica del laboratorio en una medición de la sesión. */
public final class ReservaLab {
    public final int nativeTargetS, targetS, maxS, startMs, resumeMs, prefetch, refillS;
    public final double margin, factor, abr;

    private static final String[] IDS = {"P0","P0.5","P1","P1.5","P2","P2.5",
                                         "P3","P3.5","P4","P4.5","P5","P5.5"};
    private static final String BASE_SHA =
        "d42cbdeacab28e30a810ddb09f6ce8e76c082cb4945939711900c50bfbc738c0";

    /** Ante una combinación incompleta o incompatible, deja la política previa intacta. */
    public static ReservaLab read(JSONObject lab4, String id) {
        if (lab4 == null || id == null) return null;
        try {
            JSONObject meta = object(lab4, "_meta");
            JSONObject profiles = object(lab4, "profiles");
            boolean extended = meta.has("apk_policy");
            check(profiles.length() == IDS.length);
            for (String key : IDS) {
                JSONObject p = object(profiles, key);
                check(key.equals(p.opt("id")) && p.has("_lab_bulletproof") == extended);
            }
            JSONObject profile = object(profiles, id);
            JSONObject network = object(meta, "network_pressure");
            check("ape.net.pressure/1".equals(network.opt("schema")));
            check(Boolean.TRUE.equals(network.opt("enabled")) && Boolean.TRUE.equals(network.opt("ts_force_serial")));
            JSONObject burst = object(network, "burst");
            check("cristal.voraz/1".equals(burst.opt("schema")));
            check(Boolean.TRUE.equals(burst.opt("serial_ts")) && Boolean.FALSE.equals(burst.opt("change_variant")));
            check(Boolean.TRUE.equals(burst.opt("until_target_only")) && Boolean.TRUE.equals(burst.opt("stop_at_target")));
            integer(burst, "write_parallel", 1, 1);
            integer(burst, "parallel", 1, integer(network, "max_sockets_per_host", 1, 4));
            return new ReservaLab(profile, burst, extended ? object(meta, "apk_policy") : null);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private ReservaLab(JSONObject profile, JSONObject burst, JSONObject apk) {
        JSONObject buffer = object(profile, "buffer_policy");
        JSONObject eff = object(buffer, "effective");
        JSONObject policy = object(buffer, "policy");
        JSONObject ahead = object(profile, "prefetch_config");
        nativeTargetS = integer(eff, "target_s", 3, 180);
        int ms = nativeTargetS * 1000;
        integer(eff, "target_ms", ms, ms);
        integer(eff, "min_ms", 0, ms);
        integer(policy, "cap_s", nativeTargetS, nativeTargetS);
        integer(ahead, "buffer_target_seconds", nativeTargetS, nativeTargetS);
        int maxMs = integer(eff, "max_ms", ms, 360000);
        check(maxMs % 1000 == 0);
        maxS = maxMs / 1000;
        prefetch = integer(eff, "prefetch_segments", 1, 64);
        integer(ahead, "prefetch_segments", prefetch, prefetch);
        integer(ahead, "segments_ahead", prefetch, prefetch);
        integer(ahead, "parallel_downloads", 1, 1);
        integer(eff, "parallel_downloads", 1, 1);
        targetS = apk == null ? nativeTargetS : limitedTarget(profile, apk, nativeTargetS);
        startMs = integer(policy, "startup_ms", 300, 8000);
        resumeMs = integer(policy, "resume_ms", Math.max(500, startMs), Math.min(12000, targetS * 1000));
        refillS = integer(burst, "refill_s", 1, 3600);
        margin = number(burst, "steady_margin", 0, 5);
        factor = number(burst, "prefetch_mul", 1, 10);
        abr = number(burst, "abr_up_margin", 0, 1);
    }

    // Sólo se limita el objetivo. El techo de transporte y el prefetch siguen siendo
    // los efectivos de TOMA 3, sin importar valores nominales de LABMaestro.
    private static int limitedTarget(JSONObject profile, JSONObject apk, int nativeTarget) {
        check("lab.bulletproof.apk.v2".equals(apk.opt("schema")));
        check(BASE_SHA.equals(object(apk, "fingerprints_originales").opt("assets/lab-3.json")));
        JSONObject rule = object(object(apk, "playback"), "buffer");
        double measured = number(rule, "measured_reserve_s", 0, 3600);
        number(object(object(apk, "gates"), "measured_reserve_s"), "value", measured, measured);
        double safety = number(rule, "safety", 0.8, 0.8);
        double cap = number(rule, "effective_buffer_s", 3, 3600);
        // El generador guarda décimas de segundo. Nunca redondear el límite hacia arriba.
        check(Math.abs(measured * safety - cap) <= 0.050000001);
        JSONObject overlay = object(profile, "_lab_bulletproof");
        number(overlay, "buffer_effective_s_lab", cap, cap);
        JSONObject clamp = object(overlay, "buffer_clamped");
        JSONObject knobs = object(object(overlay, "lab_maestro"), "optimized_knobs");
        double planned = number(knobs, "buffer_seconds", 3, cap);
        if (clamp.length() > 0) {
            number(clamp, "buffer_clamped_to", cap, cap);
            check(number(clamp, "buffer_clamped_from", cap, 3600) > cap && planned == cap);
        }
        return Math.min(nativeTarget, (int) planned);
    }

    private static void check(boolean ok) {
        if (!ok) throw new IllegalArgumentException();
    }

    private static JSONObject object(JSONObject src, String key) {
        JSONObject result = src.optJSONObject(key);
        check(result != null);
        return result;
    }

    private static double number(JSONObject src, String key, double min, double max) {
        Object value = src.opt(key);
        check(value instanceof Number);
        double n = ((Number) value).doubleValue();
        check(n >= min && n <= max);
        return n;
    }

    private static int integer(JSONObject src, String key, int min, int max) {
        double n = number(src, key, min, max);
        check((int) n == n);
        return (int) n;
    }
}
