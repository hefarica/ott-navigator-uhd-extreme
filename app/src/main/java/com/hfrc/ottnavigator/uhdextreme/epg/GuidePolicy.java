package com.hfrc.ottnavigator.uhdextreme.epg;

import java.net.URI;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Pure decisions shared by the Android guide and the host JVM tests. Times in UTC seconds. */
public final class GuidePolicy {
    public static final long DATA_TTL = 6 * 3600L, NO_DATA_TTL = 15 * 60L;
    public static final long RETAIN = 3 * 86400L, LOOKAHEAD = 12 * 3600L;
    private GuidePolicy() {}

    public static long next(long now, long saved, boolean hasData) {
        if (saved <= 0 || saved > now) return 0;
        return Math.max(0L, (hasData ? DATA_TTL : NO_DATA_TTL) - (now - saved));
    }

    public static boolean due(long now,long next,boolean loading) {
        return !loading && next>0 && now>=next;
    }

    public static String source(boolean xml, boolean metadata, boolean shortEpg) {
        return xml ? "XMLTV" : metadata ? "metadata.php" : shortEpg ? "get_short_epg" : "";
    }

    /** Keep exact IDs even where a case-insensitive match would be ambiguous. */
    public static final class Index {
        private final Map<String,String> exact = new HashMap<>();
        private final Map<String,String> folded = new HashMap<>();
        private final Map<String,String> names = new HashMap<>();
        public void add(String id, Iterable<String> aliases) {
            if (id == null || id.trim().isEmpty()) return;
            exact.put(id, id);
            unique(folded, fold(id), id);
            for (String name : aliases) unique(names, EpgParser.normalize(name), id);
        }
        public String resolve(String epgId, String tvgId, String name) {
            String id = match(epgId);
            if (id == null) id = match(tvgId);
            return id != null ? id : nonempty(names.get(EpgParser.normalize(name)));
        }
        private String match(String key) {
            if (key == null || key.trim().isEmpty()) return null;
            String hit = exact.get(key.trim());
            return hit != null ? hit : nonempty(folded.get(fold(key)));
        }
    }

    /** Only IDs survive M3U input. No URL or opaque HTTP header is retained. */
    public static final class Playlist {
        private final Map<Integer,String> ids = new HashMap<>();
        private final Map<String,String> names = new HashMap<>();
        public void add(String name, String tvgId, String address) {
            if (tvgId == null || tvgId.trim().isEmpty() || tvgId.contains("://")) return;
            try {
                String path = new URI(address).getPath();
                if (path == null || path.contains("/movie/") || path.contains("/series/")) return;
                String last = path.substring(path.lastIndexOf('/')+1);
                int suffix = last.indexOf('.');
                if (suffix >= 0) last = last.substring(0, suffix);
                int streamId = Integer.parseInt(last);
                unique(ids, streamId, tvgId.trim());
            } catch (Exception ignored) {
                // Non-Xtream stream URI. Only allow a unique name match.
            }
            unique(names, EpgParser.normalize(name), tvgId.trim());
        }
        public String lookup(int streamId, String name) {
            if (ids.containsKey(streamId)) return nonempty(ids.get(streamId));
            return nonempty(names.get(EpgParser.normalize(name)));
        }
    }

    private static String nonempty(String s) { return s == null || s.isEmpty() ? null : s; }
    private static String fold(String s) { return s.trim().toLowerCase(Locale.ROOT); }
    private static <K> void unique(Map<K,String> map, K key, String id) {
        if (key == null || "".equals(key)) return;
        String old = map.get(key);
        map.put(key, old == null || old.equals(id) ? id : "");
    }
}
