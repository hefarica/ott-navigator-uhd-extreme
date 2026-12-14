package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.Surface;
import android.view.Window;
import androidx.media3.exoplayer.ExoPlayer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import static com.hfrc.ottnavigator.uhdextreme.uhd.vpp.RefreshPlan.*;

/**
 * Boundary between the existing player settings and the separate F6 session.
 * No writes on construction or playback. No access to OTT's application data.
 */
public final class RefreshSettings {
    private static final String MASTER = RefreshCatalog.KEYS[0];
    private static final String POLICY = RefreshCatalog.KEYS[1];
    private static final String TWINS = RefreshCatalog.KEYS[2];
    private static final String WIDTH = RefreshCatalog.KEYS[3];
    private static final String HEIGHT = RefreshCatalog.KEYS[4];
    private static final String FIXED = RefreshCatalog.KEYS[5];
    private static final String EXCLUDE = RefreshCatalog.KEYS[6];
    private final SharedPreferences catalog;
    private final SharedPreferences detail;

    public RefreshSettings(Context context) {
        Context app = context.getApplicationContext();
        catalog = app.getSharedPreferences("uhd_settings", Context.MODE_PRIVATE);
        detail = app.getSharedPreferences("cristal.refresh", Context.MODE_PRIVATE);
    }

    private static String key(Mode m) {
        return m.width + "x" + m.height + "@" + Float.toString(m.hz);
    }

    private static Mode decode(String value) {
        String[] parts = value.split("[x@]", -1);
        if (parts.length != 3) throw new IllegalArgumentException("invalid display setting");
        // The ID is deliberately ignored here. Re-resolve against the attached display.
        return new Mode(1, Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                        Float.parseFloat(parts[2]), false);
    }

    /** Explicit menu action only. FIXED is independent and mutually exclusive with AFR. */
    public void save(Options options) {
        Set<String> blocked = new HashSet<>();
        for (Mode m : options.exclusions()) blocked.add(key(m));
        SharedPreferences.Editor edit = detail.edit().putString(POLICY, options.policy.name())
                .putBoolean(TWINS, options.allowTwins).putInt(WIDTH, options.width)
                .putInt(HEIGHT, options.height).putStringSet(EXCLUDE, blocked);
        if (options.fixed == null) edit.remove(FIXED);
        else edit.putString(FIXED, key(options.fixed));
        edit.apply();
        boolean enabled = options.policy != Policy.OFF && options.policy != Policy.FIXED;
        catalog.edit().putString(MASTER, Boolean.toString(enabled)).apply();
    }

    public Options read() {
        try {
            boolean automatic = Options.legacyEnabled(catalog.getAll().get(MASTER));
            Policy selected = Policy.valueOf(detail.getString(POLICY, RefreshCatalog.DEFAULTS[1]));
            if (!automatic && selected != Policy.FIXED) return Options.defaults();
            if (automatic && (selected == Policy.FIXED || selected == Policy.OFF))
                selected = Policy.MULTIPLE;
            ArrayList<Mode> blocked = new ArrayList<>();
            for (String value : detail.getStringSet(EXCLUDE, new HashSet<String>()))
                blocked.add(decode(value));
            Mode fixed = selected == Policy.FIXED ? decode(detail.getString(FIXED, "")) : null;
            return new Options(selected, detail.getBoolean(TWINS,Boolean.parseBoolean(RefreshCatalog.DEFAULTS[2])),
                    detail.getInt(WIDTH,Integer.parseInt(RefreshCatalog.DEFAULTS[3])),
                    detail.getInt(HEIGHT,Integer.parseInt(RefreshCatalog.DEFAULTS[4])),
                    fixed, blocked.toArray(new Mode[0]));
        } catch (IllegalArgumentException | ClassCastException invalid) {
            return Options.defaults();
        }
    }

    /** Call only from the preserved menu dispatcher. No writes for informational rows. */
    public RefreshMenu.Entry[] choices(Window window, int row, boolean simplified, boolean expert) {
        return RefreshMenu.entries(read(), AndroidRefresh.supported(window), row, simplified, expert);
    }

    public boolean select(RefreshMenu.Entry entry) {
        if (entry == null || entry.options == null) return false;
        save(entry.options);
        return true;
    }

    /** Recreate at a channel boundary. A settings change releases the old request immediately. */
    public final class Session implements AutoCloseable, SharedPreferences.OnSharedPreferenceChangeListener {
        private final AndroidRefresh controller;
        private boolean closed;
        private Session(Window window, Surface surface, ExoPlayer player, boolean replacesLegacySelector) {
            controller = new AndroidRefresh(window, surface, player, read(), replacesLegacySelector);
            catalog.registerOnSharedPreferenceChangeListener(this);
            detail.registerOnSharedPreferenceChangeListener(this);
        }
        public void frame(long ptsUs, float declared) { controller.frame(ptsUs, declared); }
        public void tick(int width, int height, boolean sdr) { controller.tick(width, height, sdr); }
        @Override public void onSharedPreferenceChanged(SharedPreferences p, String name) {
            if (name == null || p == detail || MASTER.equals(name)) close();
        }
        @Override public void close() {
            if (closed) return;
            closed = true;
            catalog.unregisterOnSharedPreferenceChangeListener(this);
            detail.unregisterOnSharedPreferenceChangeListener(this);
            controller.close();
        }
    }

    public Session open(Window window, Surface output, ExoPlayer player, boolean replacesLegacySelector) {
        return new Session(window, output, player, replacesLegacySelector);
    }
}
