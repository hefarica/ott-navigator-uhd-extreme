package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

import java.util.ArrayList;
import java.util.Locale;
import java.util.List;
import static com.hfrc.ottnavigator.uhdextreme.uhd.vpp.RefreshPlan.*;

/** Provides data for original picture menu rows. Does not create views or change focus. */
public final class RefreshMenu {
    private RefreshMenu() {}

    public static final class Entry {
        public final String section, label;
        public final boolean selected;
        public final Options options; // null for information-only entries
        private Entry(String section, String label, boolean selected, Options options) {
            this.section = section;
            this.label = label;
            this.selected = selected;
            this.options = options;
        }
    }

    private static String title(Mode m) {
        return String.format(Locale.ROOT,"%d × %d · %.3f Hz",m.width,m.height,m.hz);
    }

    private static Mode[] toggle(Options options, Mode mode) {
        List<Mode> next = new ArrayList<>();
        boolean found = false;
        for (Mode blocked : options.exclusions()) {
            if (blocked.matches(mode)) found = true;
            else next.add(blocked);
        }
        if (!found) next.add(mode);
        return next.toArray(new Mode[0]);
    }

    public static Entry[] entries(Options old, Mode[] modes, int row, boolean simplified, boolean expert) {
        if (simplified) return new Entry[0];
        List<Entry> entries = new ArrayList<>();
        Mode[] excluded = old.exclusions();
        int[] ids = RefreshCatalog.ROW_IDS;
        String[] rows = RefreshCatalog.ROWS, options = RefreshCatalog.OPTIONS;
        if (row == ids[0]) {
            for (int i=0; i<RefreshCatalog.POLICIES.length; ++i) {
                Policy p = Policy.valueOf(RefreshCatalog.POLICIES[i]);
                if (p == Policy.FIXED || (modes.length < 2 && p != Policy.OFF)) continue;
                boolean reset = p==Policy.OFF || p==Policy.SCALE;
                entries.add(new Entry(rows[0],RefreshCatalog.LABELS[i],p==old.policy,
                        new Options(p,old.allowTwins,reset?0:old.width,reset?0:old.height,null,excluded)));
            }
        } else if (row == ids[1]) {
            entries.add(new Entry(rows[1], RefreshCatalog.LABELS[0], old.fixed==null,
                    old.fixed==null ? old : new Options(Policy.OFF,old.allowTwins,0,0,null,excluded)));
            for (Mode m : modes) {
                if (!m.valid()) continue;
                if (toggle(old,m).length < excluded.length) continue;
                entries.add(new Entry(rows[1],title(m),m.matches(old.fixed),
                        new Options(Policy.FIXED,old.allowTwins,0,0,m,excluded)));
            }
        } else if (row == ids[2]) {
            if (old.policy != Policy.FIXED && old.policy != Policy.OFF) {
                entries.add(new Entry(options[0],"Automática",old.width==0,
                        new Options(old.policy,old.allowTwins,0,0,null,excluded)));
                List<String> sizes = new ArrayList<>();
                for (Mode m : modes) {
                    String size = m.width + " × " + m.height;
                    if (!m.valid() || sizes.contains(size)) continue;
                    sizes.add(size);
                    entries.add(new Entry(options[0],size,m.width==old.width && m.height==old.height,
                            new Options(old.policy,old.allowTwins,m.width,m.height,null,excluded)));
                }
            }
            entries.add(new Entry(rows[2],options[1],old.allowTwins,
                    new Options(old.policy,!old.allowTwins,old.width,old.height,old.fixed,excluded)));
            for (Mode m : modes) {
                if (!m.valid()) continue;
                if (expert && !m.matches(old.fixed)) {
                    Mode[] next = toggle(old,m);
                    entries.add(new Entry(options[2],title(m),next.length<excluded.length,
                            new Options(old.policy,old.allowTwins,old.width,old.height,old.fixed,next)));
                }
                entries.add(new Entry(options[3],title(m),false,null));
            }
        }
        return entries.toArray(new Entry[0]);
    }
}
