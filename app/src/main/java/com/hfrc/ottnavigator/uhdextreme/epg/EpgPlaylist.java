package com.hfrc.ottnavigator.uhdextreme.epg;

import java.io.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the panel catalogue once. Stream URLs are transient inputs to the sink. */
public final class EpgPlaylist {
    private EpgPlaylist() {}
    static final long MAX_BYTES = 32L * 1024L * 1024L;
    private static final int MAX_LINE = 65536;
    private static final Pattern ATTR = Pattern.compile(
        "(?i)(?:^|\\s)([a-zA-Z][a-zA-Z_0-9-]*)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"']+))");
    private static final Pattern URL_SEP = Pattern.compile("(?i)\\s*,\\s*(?=https?://)|\\s+");

    public interface Sink {
        void stream(String name, String tvgId, String url);
    }

    public static List<String> parse(InputStream source, Sink sink) throws EpgParser.Failure {
        Entry current = new Entry(sink);
        try (EpgParser.Document doc = new EpgParser.Document(source, MAX_BYTES)) {
            char[] chars = new char[8192];
            StringBuilder line = new StringBuilder(256);
            int n;
            while ((n=doc.text.read(chars,0,chars.length))!=-1) {
                for (int i=0;i<n;i++) {
                    if (chars[i]=='\n' || chars[i]=='\r') {
                        if (line.length()>0) current.read(line.toString().trim());
                        line.setLength(0);
                    } else {
                        if (line.length()>=MAX_LINE) throw new EpgParser.Failure("too_large");
                        line.append(chars[i]);
                    }
                }
            }
            if (line.length()>0) current.read(line.toString().trim());
            if (!current.playlist) throw new EpgParser.Failure("not_m3u");
            return new ArrayList<>(current.guides);
        } catch (IOException e) {
            throw EpgParser.asFailure(e);
        }
    }

    private static int comma(String text) {
        char quote = 0;
        for (int i=0;i<text.length();i++) {
            char ch = text.charAt(i);
            if (quote!=0) { if (quote==ch) quote=0; }
            else if (ch==',' ) return i;
            else if (ch=='"' || ch=='\'') quote=ch;
        }
        return -1;
    }

    private static final class Entry {
        final Sink sink;
        final Set<String> guides = new LinkedHashSet<>();
        boolean playlist;
        String id="", name;
        Entry(Sink sink) { this.sink=sink; }
        void read(String line) throws EpgParser.Failure {
            if (line.isEmpty()) return;
            boolean header = line.regionMatches(true,0,"#EXTM3U",0,7);
            boolean entry = line.regionMatches(true,0,"#EXTINF:",0,8);
            if (entry || header) {
                playlist = true;
                int pos = entry ? comma(line) : -1;
                String alias="";
                id=""; name=null;
                Matcher attrs = ATTR.matcher(pos<0 ? line : line.substring(0,pos));
                while (attrs.find()) {
                    String key=attrs.group(1).toLowerCase(Locale.ROOT);
                    String value = attrs.group(2)!=null ? attrs.group(2)
                            : attrs.group(3)!=null ? attrs.group(3) : attrs.group(4);
                    value = EpgParser.html(value.trim());
                    if (header && ("url-tvg".equals(key) || "x-tvg-url".equals(key))) {
                        for (String item : URL_SEP.split(value)) {
                            if (!item.isEmpty()) guides.add(item);
                            if (guides.size()>32) throw new EpgParser.Failure("too_large");
                        }
                    } else if (entry && "tvg-id".equals(key)) id=value;
                    else if (entry && "tvg-name".equals(key)) alias=value;
                }
                if (entry) {
                    name = pos>=0 ? EpgParser.html(line.substring(pos+1).trim()) : "";
                    if (name.isEmpty()) name=alias;
                }
            } else if (line.charAt(0)!='#' && name!=null) {
                sink.stream(name,id,line);
                name=null; id="";
            }
        }
    }
}
