package cristal.entrega;

import cristal.entrega.KrystalDeliverySelector.Kind;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bounded, passive signatures. Never dereferences an address or processes XML entities. */
final class DeliveryEvidence {
    private DeliveryEvidence() {}
    private static final int[] PACKET_LENGTHS = {188, 192, 204};
    private static final Pattern URI_ATTR = Pattern.compile("(?:^|[,:])\\s*URI=\"([^\"]+)\"");
    private static final Pattern MPD = Pattern.compile("^<(?:[A-Za-z0-9_.-]+:)?MPD(?:\\s[^>]*)?>");
    private static final Pattern DYNAMIC = Pattern.compile("\\stype\\s*=\\s*['\"]dynamic['\"]");
    private static final Pattern SEGMENT = Pattern.compile("<(?:[A-Za-z0-9_.-]+:)?(?:SegmentTemplate|SegmentBase|SegmentList|BaseURL)\\s[^>]*>");
    private static final Pattern INCOMPLETE = Pattern.compile("\\savailabilityTimeComplete\\s*=\\s*['\"](?:false|0)['\"]");
    private static final Pattern OFFSET = Pattern.compile("\\savailabilityTimeOffset\\s*=\\s*['\"]([0-9]+(?:\\.[0-9]+)?)['\"]");

    static boolean ts(byte[] data, int n) {
        for (int size : PACKET_LENGTHS) {
            int start = size == 192 ? 4 : 0;
            if (n >= start + 2*size + 4 && data[start] == 0x47 && data[start + size] == 0x47
                    && data[start + 2*size] == 0x47) return true;
        }
        return false;
    }

    private static int word(byte[] data, int i) {
        return (data[i] & 255) << 24 | (data[i+1] & 255) << 16 | (data[i+2] & 255) << 8 | (data[i+3] & 255);
    }

    private static Kind boxes(byte[] data, int n, boolean inMovie) {
        boolean fileType = false;
        for (int i=0; i<=n-8;) {
            int size = word(data,i);
            int tag = word(data,i+4);
            int header = 8;
            if (size == 1) {
                if (i > n-16 || word(data,i+8) != 0) break;
                size = word(data,i+12);
                header = 16;
            }
            if (size < header) break;
            if (!inMovie && tag == 0x6d6f6f66 || inMovie && tag == 0x6d766578) return Kind.CMAF_FMP4; // moof, mvex
            if (tag == 0x66747970 && size >= header + 8 && n-i >= header + 8) fileType = true; // ftyp
            if (!inMovie && tag == 0x6d6f6f76) { // moov
                int length = Math.min(size,n-i);
                byte[] movie = java.util.Arrays.copyOfRange(data,i+header,i+length);
                if (boxes(movie,movie.length,true) == Kind.CMAF_FMP4) return Kind.CMAF_FMP4;
            }
            if (size > n-i) break;
            i += size;
        }
        return fileType ? Kind.PROGRESSIVE_MP4 : Kind.UNKNOWN;
    }

    static boolean mediaPlaylist(byte[] bytes, int count) {
        return new String(bytes, 0, count, StandardCharsets.UTF_8).contains("#EXT-X-TARGETDURATION:");
    }

    private static Kind playlist(URI base, String text) {
        boolean hls=false, part=false, info=false, variant=false, media=false;
        for (String line : text.split("\n")) {
            line = line.trim();
            if (line.isEmpty()) continue;
            if (line.charAt(0) != '#') {
                if (variant || media) KrystalDeliverySelector.child(base, line, variant ? Kind.HLS : Kind.PROGRESSIVE);
                variant = media = false;
                continue;
            }
            if (line.startsWith("#EXT-X-STREAM-INF:")) { variant = true; hls = true; }
            else if (line.startsWith("#EXT-X-TARGETDURATION:")) hls = true;
            else if (line.startsWith("#EXTINF:")) media = true;
            else if (line.startsWith("#EXT-X-PART-INF:") && line.contains("PART-TARGET=")) info = true;
            else if (line.startsWith("#EXT-X-MAP:") || line.startsWith("#EXT-X-PART:")) {
                Matcher uri = URI_ATTR.matcher(line);
                if (uri.find()) {
                    KrystalDeliverySelector.child(base, uri.group(1), Kind.PROGRESSIVE);
                    if (line.startsWith("#EXT-X-PART:") && line.contains("DURATION=")) part = true;
                }
            }
        }
        if (info && part) return Kind.LL_HLS;
        return hls ? Kind.HLS : Kind.UNKNOWN;
    }

    private static Kind mpd(String text) {
        // Only the MPD opening tag and elementary segment attributes are read.
        // Strip comments first so pasted configuration examples do not authorize LL.
        int start = text.indexOf("<!--");
        if (start >= 0) {
            StringBuilder clean = new StringBuilder();
            int pos = 0;
            while (start >= 0) {
                clean.append(text, pos, start);
                int end = text.indexOf("-->", start + 4);
                if (end < 0) { pos = text.length(); break; }
                pos = end + 3;
                start = text.indexOf("<!--",pos);
            }
            text = clean.append(text,pos,text.length()).toString().trim();
        }
        if (text.startsWith("<?xml")) {
            int end = text.indexOf("?>");
            if (end < 0) return Kind.UNKNOWN;
            text = text.substring(end+2).trim();
        }
        Matcher root = MPD.matcher(text);
        if (!root.find()) return Kind.UNKNOWN;
        if (text.contains("<![CDATA[") || !DYNAMIC.matcher(root.group()).find()) return Kind.DASH;
        Matcher segment = SEGMENT.matcher(text);
        while (segment.find()) {
            String tag = segment.group();
            if (!INCOMPLETE.matcher(tag).find()) continue;
            Matcher offset = OFFSET.matcher(tag);
            if (offset.find() && offset.group(1).length() <= 20 && Double.parseDouble(offset.group(1)) > 0)
                return Kind.LL_DASH;
        }
        return Kind.DASH;
    }

    static Kind identify(URI base, String mime, byte[] bytes, int n, boolean manifest) {
        if (n <= 0 || n > bytes.length) return Kind.UNKNOWN;
        if (ts(bytes,n)) return Kind.MPEG_TS;
        Kind file = boxes(bytes, n,false);
        if (file != Kind.UNKNOWN) return file;
        if (n >= 4 && (word(bytes,0) == 0x1a45dfa3 || word(bytes,0) == 0x000001ba ||
                word(bytes,0) >>> 8 == 0x464c56)) return Kind.PROGRESSIVE;
        if (!manifest) return Kind.UNKNOWN;
        int start = 0;
        if (n >= 3 && bytes[0] == (byte)0xef && bytes[1] == (byte)0xbb && bytes[2] == (byte)0xbf) start = 3;
        while (start < n && (bytes[start] == ' ' || bytes[start] == '\t' || bytes[start] == '\r' || bytes[start] == '\n')) start++;
        if (start < n && (bytes[start] == '<' || bytes[start] == '#')) {
            String text = new String(bytes,start,n-start, StandardCharsets.UTF_8);
            if (text.startsWith("<")) return mpd(text);
            if (text.startsWith("#EXTM3U\n") || text.startsWith("#EXTM3U\r")) return playlist(base,text);
            return Kind.UNKNOWN;
        }
        if (mime == null) return Kind.UNKNOWN;
        String type = mime.split(";",2)[0].trim().toLowerCase(Locale.ROOT);
        if (type.equals("application/dash+xml")) return Kind.DASH;
        if (type.equals("application/vnd.apple.mpegurl") || type.equals("application/x-mpegurl")
                || type.equals("audio/mpegurl") || type.equals("audio/x-mpegurl")) return Kind.HLS;
        if (type.equals("video/mp2t")) return Kind.MPEG_TS;
        if (type.equals("video/mp4")) return Kind.PROGRESSIVE_MP4;
        return Kind.UNKNOWN;
    }
}
