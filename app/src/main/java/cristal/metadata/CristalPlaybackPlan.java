package cristal.metadata;

import java.util.Map;
import cristal.metadata.CristalMetadata.Buffer;
import cristal.metadata.CristalMetadata.Network;
import cristal.metadata.CristalMetadata.Profile;

/** Adaptador de referencia en memoria. No modifica el transporte, la red ni los filtros. */
public final class CristalPlaybackPlan {
    public enum Capacity { UNKNOWN, BELOW_SOURCE, BELOW_PLAN, SUFFICIENT }
    public enum Basis { PROFILE, GLOBAL }

    public final Profile profile;
    public final CristalMetadata.Viewer viewer;
    public final int effectiveMode;
    public final Map<String, CristalMetadata.Header> headers;
    public final CristalMetadata.Http http;
    public final Sample sample;
    /** Ausente si ni el perfil ni el documento declaran cómo recuperar la reserva. */
    public final Refill refill;
    private final CristalMetadata snapshot;

    /** Instante monotónico en ms. La ausencia se indica con null. Un caudal medido de cero representa un corte. */
    public static final class Sample {
        public final long atMs;
        public final Double sourceMbps, reserveS, availableMbps;
        public Sample(long atMs, Double sourceMbps, Double reserveS, Double availableMbps) {
            if (atMs < 0 || !valid(sourceMbps,100000) || (sourceMbps != null && sourceMbps == 0)
                    || !valid(reserveS,3600) || !valid(availableMbps,100000))
                throw new IllegalArgumentException("Medición inválida");
            this.atMs = atMs;
            this.sourceMbps = sourceMbps;
            this.reserveS = reserveS;
            this.availableMbps = availableMbps;
        }
        private static boolean valid(Double n, int max) { return n == null || (n >= 0 && n <= max); }
    }

    public static final class Refill {
        public final Basis basis;
        public final double sourceMbps, reserveS, missingS, margin, availableMbps, requiredMbps;
        public final int targetS, refillS;
        public final Capacity capacity;

        private Refill(Profile p, Buffer b, Sample sample) {
            Network n = p.network;
            basis = n != null ? Basis.PROFILE : Basis.GLOBAL;
            sourceMbps = sample.sourceMbps != null ? sample.sourceMbps : n != null ? n.sourceMbps : b.sourceMbps;
            reserveS = sample.reserveS != null ? sample.reserveS : n != null ? n.reserveS : b.reserveS;
            availableMbps = sample.availableMbps != null ? sample.availableMbps : n != null ? n.availableMbps : 0.0;
            margin = n != null ? n.margin : b.margin;
            refillS = n != null ? n.refillS : b.refillS;
            targetS = p.targetS;
            missingS = Math.max(0.0,targetS-reserveS);
            requiredMbps = CristalMetadata.required(sourceMbps,margin,targetS,reserveS,refillS);
            if (sample.availableMbps == null && availableMbps == 0) capacity = Capacity.UNKNOWN;
            else if (availableMbps < sourceMbps) capacity = Capacity.BELOW_SOURCE;
            else if (availableMbps < requiredMbps) capacity = Capacity.BELOW_PLAN;
            else capacity = Capacity.SUFFICIENT;
        }
    }

    private CristalPlaybackPlan(CristalMetadata data, Profile selected, Sample measurements) {
        if (measurements == null) throw new IllegalArgumentException("Falta el instante de medición");
        snapshot = data;
        profile = selected;
        sample = measurements;
        viewer = data.viewer;
        effectiveMode = viewer.effectiveMode;
        headers = data.headers;
        http = data.http;
        refill = selected.network == null && data.buffer == null ? null : new Refill(selected,data.buffer,sample);
    }

    public static CristalPlaybackPlan forProfile(CristalMetadata data, String id, Sample sample) {
        return new CristalPlaybackPlan(data,data.profile(id),sample);
    }

    /** Respeta el perfil fijado por el visor. En AUTO exige resolución exacta y FPS más próximos únicos. */
    public static CristalPlaybackPlan forVideo(CristalMetadata data, String resolution, double fps, Sample sample) {
        if (!"AUTO".equals(data.viewer.profile)) return forProfile(data,data.viewer.profile,sample);
        if (resolution == null || !resolution.matches("[1-9][0-9]{1,4}p") || !(fps > 0 && fps <= 240))
            throw new IllegalArgumentException("Resolución o FPS inválidos");
        double best = Double.POSITIVE_INFINITY;
        Profile selected = null;
        boolean tie = false;
        for (Profile p : data.profiles.values()) {
            if (p.network == null || !resolution.equals(p.network.resolution)) continue;
            double delta = Math.abs(p.network.fps - fps);
            if (delta < best - 1e-9) {
                best = delta;
                selected = p;
                tie = false;
            } else if (Math.abs(delta-best) <= 1e-9) tie = true;
        }
        if (selected == null || tie) throw new IllegalArgumentException("Seleccioná un perfil por ID");
        return new CristalPlaybackPlan(data,selected,sample);
    }

    /** La aplicación define la vigencia. Usar el mismo reloj monotónico para la medición y la consulta. */
    public boolean isCurrent(CristalMetadata current, String activeId, long nowMs, long validityMs) {
        return snapshot == current && profile.id.equals(activeId) && nowMs >= sample.atMs
                && validityMs >= 0 && nowMs - sample.atMs <= validityMs;
    }
}
