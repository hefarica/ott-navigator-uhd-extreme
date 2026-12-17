package com.hfrc.ottnavigator.uhdextreme.epg;

import java.io.*;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipException;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;

import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Incremental XMLTV decoder. Callbacks execute on the calling worker and may arrive
 * before final validation. Commit the receiving transaction only after parse returns.
 * No channel map, network address, or complete XML document is retained here.
 */
public final class EpgParser {
    private EpgParser() {}
    public static final long MAX_BYTES = 256L * 1024L * 1024L;
    public static final long BAD_TIME = Long.MIN_VALUE;

    public interface Sink {
        void channel(String id, List<String> names, String icon);
        void programme(String channel, long start, long stop, String title, String descr,
                       String cat, String epi, String icon);
    }

    public static final class Stats {
        public long bytes, wireBytes, fetchMs;
        public int channels, programmes, badTimes, clipped;
    }

    /** Only public, stable error codes cross the transport / UI boundary. */
    public static final class Failure extends IOException {
        private static final long serialVersionUID = 1L;
        public final String code;
        public Failure(String code) {
            super(code != null && code.matches("[a-z_0-9]{1,32}") ? code : "error");
            this.code = getMessage();
        }
    }

    public static Stats parse(InputStream source, Sink sink) throws Failure {
        return parseLimited(source, sink, MAX_BYTES);
    }

    static Stats parseLimited(InputStream source, Sink sink, long maxBytes) throws Failure {
        long t0 = System.nanoTime();
        Rows rows = new Rows(sink);
        try (Document doc = new Document(source, maxBytes)) {
            SAXParserFactory f = SAXParserFactory.newInstance();
            f.setNamespaceAware(true);
            f.setValidating(false);
            XMLReader reader = f.newSAXParser().getXMLReader();
            // Android SAX implementations differ in supported feature names. The
            // scanner below drops DTDs before the reader can see any declarations.
            feature(reader, "http://xml.org/sax/features/external-general-entities", false);
            feature(reader, "http://xml.org/sax/features/external-parameter-entities", false);
            feature(reader, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            feature(reader, "http://apache.org/xml/features/disallow-doctype-decl", true);
            reader.setEntityResolver(rows);
            reader.setErrorHandler(rows);
            reader.setContentHandler(rows);
            reader.parse(new InputSource(new XmlText(doc.text)));
            if (!rows.closed) throw new Failure("not_xml");
            if (rows.stats.channels == 0) throw new Failure("no_channels");
            rows.stats.bytes = doc.body.count;
            rows.stats.wireBytes = doc.wire.count;
            rows.stats.fetchMs = (System.nanoTime() - t0) / 1_000_000L;
            return rows.stats;
        } catch (BadXml e) {
            throw new Failure(e.reason);
        } catch (SAXException e) {
            if (e.getException() instanceof IOException)
                throw asFailure((IOException)e.getException());
            throw new Failure("not_xml");
        } catch (ParserConfigurationException e) {
            throw new Failure("xml_reader");
        } catch (IOException e) {
            throw asFailure(e);
        }
    }

    private static void feature(XMLReader reader, String key, boolean value) {
        try { reader.setFeature(key, value); }
        catch (SAXNotSupportedException | SAXNotRecognizedException ignored) {}
    }

    static Failure asFailure(IOException error) {
        if (error instanceof Failure) return (Failure)error;
        if (error instanceof SocketTimeoutException) return new Failure("timeout");
        if (error instanceof InterruptedIOException) return new Failure("cancelled");
        if (error instanceof ZipException) return new Failure("not_xml");
        return new Failure("network");
    }

    private static final class BadXml extends SAXException {
        private static final long serialVersionUID = 1L;
        final String reason;
        BadXml(String reason) { super(reason); this.reason = reason; }
    }

    /** Independent caps for compressed traffic and decompressed content. */
    private static final class Counted extends InputStream {
        final InputStream source;
        final long limit;
        long count;
        Counted(InputStream source, long limit) { this.source = source; this.limit = limit; }
        private void add(int bytes) throws Failure {
            if (bytes > 0 && (count += bytes) > limit) throw new Failure("too_large");
        }
        @Override public int read(byte[] b, int p, int n) throws IOException {
            if (Thread.currentThread().isInterrupted()) throw new Failure("cancelled");
            int size = source.read(b, p, (int)Math.min(limit - count + 1L, (long)n));
            add(size);
            return size;
        }
        @Override public int read() throws IOException {
            int c = source.read();
            if (c >= 0) add(1);
            return c;
        }
        @Override public void close() throws IOException { source.close(); }
    }

    private static final Pattern ENCODING = Pattern.compile(
        "(?i)^\\s*<\\?xml\\s+[^>]*?\\bencoding\\s*=\\s*['\"]([a-z0-9._-]+)['\"]");

    static final class Document implements Closeable {
        final Counted wire, body;
        final Reader text;
        Document(InputStream source, long maxBytes) throws IOException {
            wire = new Counted(source, maxBytes);
            BufferedInputStream packet = new BufferedInputStream(wire, 16384);
            packet.mark(2);
            boolean compressed = packet.read() == 0x1f && packet.read() == 0x8b;
            packet.reset();
            body = new Counted(compressed ? new GZIPInputStream(packet, 16384) : packet, maxBytes);
            BufferedInputStream xml = new BufferedInputStream(body, 16384);
            xml.mark(512);
            byte[] head = new byte[512];
            int count = 0;
            while (count < head.length) {
                int c = xml.read();
                if (c < 0) break;
                head[count++] = (byte)c;
                if (c == '>' || c == '\n') break;
            }
            xml.reset();
            boolean bom = count >= 3 && head[0] == (byte)0xef && head[1] == (byte)0xbb && head[2] == (byte)0xbf;
            if (bom) { xml.read(); xml.read(); xml.read(); }
            Matcher m = ENCODING.matcher(new String(head, 0, count, StandardCharsets.ISO_8859_1));
            String encoding = !bom && m.find() ? m.group(1).toLowerCase(Locale.ROOT).replace("_","-") : "";
            boolean latin = encoding.equals("iso-8859-1") || encoding.equals("iso8859-1")
                    || encoding.equals("latin1") || encoding.equals("windows-1252") || encoding.equals("cp1252");
            if (!bom && count >= 2 && ((head[0] == -1 && head[1] == -2) || (head[0] == -2 && head[1] == -1)))
                text = new InputStreamReader(xml, StandardCharsets.UTF_16);
            else text = latin ? new InputStreamReader(xml, "windows-1252") : new UtfOrLatin(xml);
        }
        @Override public void close() throws IOException { text.close(); }
    }

    /**
     * Try UTF-8 first. A provider can label Latin-1 content as UTF-8 and the first
     * non-ASCII byte can be many MiB into the stream. Decode each malformed byte
     * with the Windows Latin extension without rewinding the download.
     */
    private static final class UtfOrLatin extends Reader {
        private static final String EXT = "€\ufffd‚ƒ„…†‡ˆ‰Š‹Œ\ufffdŽ\ufffd\ufffd‘’“”•–—˜™š›œ\ufffdžŸ";
        final InputStream source;
        final CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder();
        final ByteBuffer bytes = ByteBuffer.allocate(16384);
        boolean eof;
        int pending = -1;
        UtfOrLatin(InputStream source) { this.source = source; bytes.limit(0); }
        @Override public int read(char[] into, int at, int n) throws IOException {
            if (n == 0) return 0;
            if (pending != -1) {
                into[at] = (char)pending;
                pending = -1;
                return 1;
            }
            // The UTF-8 decoder needs two free positions for supplementary code points.
            if (n == 1) {
                char[] one = new char[2];
                int got = read(one, 0, 2);
                if (got > 0) into[at] = one[0];
                if (got == 2) pending = one[1];
                return Math.min(1, got);
            }
            CharBuffer out = CharBuffer.wrap(into, at, n);
            while (true) {
                CoderResult result = decoder.decode(bytes, out, eof);
                if (result.isError()) {
                    if (!out.hasRemaining()) break;
                    int b = bytes.get() & 255;
                    out.put(b >= 0x80 && b <= 0x9f ? EXT.charAt(b - 0x80) : (char)b);
                    continue;
                }
                if (result.isOverflow() || out.position() > at) break;
                if (eof) return -1;
                bytes.compact();
                int size = source.read(bytes.array(), bytes.position(), bytes.remaining());
                if (size < 0) eof = true;
                else bytes.position(bytes.position() + size);
                bytes.flip();
            }
            return out.position() - at;
        }
        @Override public void close() throws IOException { source.close(); }
    }

    private static final Map<String,String> ENTITIES = new HashMap<>();
    static {
        String latin = "nbsp iexcl cent pound curren yen brvbar sect uml copy ordf laquo not shy reg macr "
              + "deg plusmn sup2 sup3 acute micro para middot cedil sup1 ordm raquo frac14 frac12 frac34 iquest "
              + "Agrave Aacute Acirc Atilde Auml Aring AElig Ccedil Egrave Eacute Ecirc Euml Igrave Iacute Icirc Iuml "
              + "ETH Ntilde Ograve Oacute Ocirc Otilde Ouml times Oslash Ugrave Uacute Ucirc Uuml Yacute THORN szlig "
              + "agrave aacute acirc atilde auml aring aelig ccedil egrave eacute ecirc euml igrave iacute icirc iuml "
              + "eth ntilde ograve oacute ocirc otilde ouml divide oslash ugrave uacute ucirc uuml yacute thorn yuml";
        int cp = 160;
        for (String k : latin.split(" ")) ENTITIES.put(k, String.valueOf((char)cp++));
        String[] extra = {"amp","&","lt","<","gt",">","quot","\"","apos","'","nbsp"," ",
            "lsquo","‘","rsquo","’","ldquo","“","rdquo","”","ndash","–","mdash","—","hellip","…",
            "euro","€","bull","•","trade","™","ensp"," ","emsp"," ","thinsp"," ","laquo","«","raquo","»"};
        for (int i=0; i<extra.length; i+=2) ENTITIES.put(extra[i], extra[i+1]);
    }

    private static String resolve(String token) {
        if (!token.startsWith("#")) return ENTITIES.get(token);
        try {
            boolean hex = token.startsWith("#x") || token.startsWith("#X");
            int v = Integer.parseInt(token.substring(hex ? 2 : 1), hex ? 16 : 10);
            if (v == 9 || v == 10 || v == 13 || (v >= 32 && v <= 0xd7ff)
                    || (v >= 0xe000 && v <= 0xfffd) || (v >= 0x10000 && v <= 0x10ffff))
                return new String(Character.toChars(v));
        } catch (NumberFormatException ignored) {}
        return null;
    }

    private static final Pattern ENTITY = Pattern.compile("&([#a-zA-Z0-9]{1,32});");
    static String html(String source) {
        if (source.indexOf('&') < 0) return source;
        Matcher m = ENTITY.matcher(source);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String value = resolve(m.group(1));
            if (value != null) m.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern SEP = Pattern.compile("[^\\p{L}\\p{Nd}]+");
    private static final Pattern QUALITY = Pattern.compile(
        "\\b(?:full hd|en vivo|en directo|4k|8k|uhd|fhd|hd|sd|fullhd|hevc|h265|h264|h 265|h 264|avc|hdr10|hdr|sdr|tv|canal|live|25fps|50fps|60fps|1080p|720p|1080i|2160p)\\b");
    private static final Pattern SPACES = Pattern.compile(" +");

    public static String normalize(String name) {
        if (name == null || name.isEmpty()) return "";
        String v = Normalizer.normalize(html(name), Normalizer.Form.NFKD).toLowerCase(Locale.ROOT);
        v = SEP.matcher(DIACRITICS.matcher(v).replaceAll("")).replaceAll(" ");
        return SPACES.matcher(QUALITY.matcher(v).replaceAll(" ")).replaceAll(" ").trim();
    }

    /**
     * Bounded lexical pass. While in CDATA no entities are rewritten. DTDs
     * (including quoted brackets and comments in an internal subset) and
     * processing instructions are never delivered to the SAX implementation.
     */
    private static final class XmlText extends Reader {
        final Reader text;
        final char[] data = new char[16384];
        int pos, end;
        boolean exhausted, cdata, tag, prologue=true, dtdSeen;
        int quote, tagSize;
        String pending = "";
        int sent;
        XmlText(Reader text) { this.text = text; }

        private int peek(int distance) throws IOException {
            if (pos + distance >= end && !exhausted) {
                if (pos != 0) {
                    System.arraycopy(data, pos, data, 0, end - pos);
                    end -= pos; pos = 0;
                }
                while (end <= distance && !exhausted) {
                    int size = text.read(data, end, data.length - end);
                    if (size < 0) exhausted = true;
                    else end += size;
                }
            }
            return pos + distance < end ? data[pos + distance] : -1;
        }

        private boolean take(String s) throws IOException {
            for (int i=0;i<s.length();i++) if (peek(i) != s.charAt(i)) return false;
            pos += s.length();
            return true;
        }

        private void skipTo(String tail) throws IOException {
            while (peek(0) >= 0) {
                if (take(tail)) return;
                pos++;
            }
            throw new Failure("not_xml");
        }

        private void skipDtd() throws IOException {
            if (!prologue || dtdSeen || !Character.isWhitespace(peek(0))) throw new Failure("not_xml");
            dtdSeen = true;
            int quoted = 0, bracket = 0;
            while (true) {
                int c = peek(0);
                if (c < 0) throw new Failure("not_xml");
                if (quoted != 0) { if (c == quoted) quoted = 0; }
                else if (c == '"' || c == '\'') quoted = c;
                else if (c == '<' && take("<!--")) { skipTo("-->"); continue; }
                else if (c == '<' && take("<?")) { skipTo("?>"); continue; }
                else if (c == '[') bracket++;
                else if (c == ']' && --bracket < 0) throw new Failure("not_xml");
                else if (c == '>' && bracket == 0) { pos++; return; }
                pos++;
            }
        }

        private String entity() throws IOException {
            pos++; // '&'
            for (int n=0;n<=32;n++) {
                int c = peek(n);
                if (c == ';' && n>0) {
                    String token = new String(data, pos, n);
                    String value = resolve(token);
                    if (value == null) break; // unknown entity retained as inert text
                    pos += n+1;
                    if (value.equals("&")) return "&amp;";
                    if (value.equals("<")) return "&lt;";
                    if (value.equals(">")) return "&gt;";
                    if (value.equals("\"")) return "&quot;";
                    if (value.equals("'")) return "&apos;";
                    if (token.startsWith("#")) return "&#"+value.codePointAt(0)+";";
                    return value;
                }
                if (!((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                        || (c >= '0' && c <= '9') || c == '#')) break;
            }
            return "&amp;";
        }

        @Override public int read(char[] output, int offset, int n) throws IOException {
            if (n == 0) return 0;
            int o = offset, stop = offset + n;
            while (o < stop) {
                if (sent < pending.length()) {
                    int size = Math.min(pending.length() - sent, stop - o);
                    pending.getChars(sent, sent + size, output, o);
                    o += size; sent += size;
                    continue;
                }
                if (pos == end && o != offset) break;
                int c = peek(0);
                if (c < 0) {
                    if (cdata || tag) throw new Failure("not_xml");
                    break;
                }
                if (cdata) {
                    if (c == ']' && take("]]>")) { pending = "]]>"; sent=0; cdata=false; }
                    else output[o++] = data[pos++];
                    continue;
                }
                if (c == '<') {
                    if (tag) throw new Failure("not_xml");
                    if (take("<!--")) { skipTo("-->"); continue; }
                    if (take("<?")) { skipTo("?>"); continue; }
                    if (take("<!DOCTYPE")) { skipDtd(); continue; }
                    if (take("<![CDATA[")) { pending="<![CDATA["; sent=0; cdata=true; continue; }
                    if (peek(1) == '!') throw new Failure("not_xml");
                    prologue = false; tag = true; quote = 0; tagSize = 0;
                }
                if (tag && ++tagSize > 65536) throw new Failure("too_large");
                if (c == '&') { pending = entity(); sent=0; continue; }
                if (tag) {
                    if (quote != 0) { if (c == quote) quote=0; }
                    else if (c == '\'' || c == '"') quote=c;
                    else if (c == '>') tag=false;
                    output[o++] = data[pos++];
                } else {
                    int to = Math.min(end, pos + stop - o);
                    while (pos < to && data[pos] != '<' && data[pos] != '&') output[o++] = data[pos++];
                }
            }
            return o == offset ? -1 : o - offset;
        }
        @Override public void close() throws IOException { text.close(); }
    }

    private static final int[] MONTHS = {0,31,59,90,120,151,181,212,243,273,304,334};
    private static int digits(String s, int at, int count) {
        if (at + count > s.length()) return -1;
        int value = 0;
        for (int i = at; i < at + count; i++) {
            int digit = s.charAt(i) - '0';
            if (digit < 0 || digit > 9) return -1;
            value = value * 10 + digit;
        }
        return value;
    }
    private static char at(String s, int i) { return i < s.length() ? s.charAt(i) : 0; }

    /** UTC epoch seconds. Missing zone means UTC, as in the supplied adapter. */
    public static long parseTime(String input) {
        if (input == null) return BAD_TIME;
        String s = input.trim();
        int n = s.length();
        if (n < 12 || n > 48) return BAD_TIME;
        int year=digits(s,0,4), month=digits(s,4,2), day=digits(s,6,2), i=8;
        if (year < 1 || month < 1 || month > 12 || day < 1) return BAD_TIME;
        boolean leap = year % 4 == 0 && (year % 100 != 0 || year % 400 == 0);
        int maxDay = (month == 12 ? 365 : MONTHS[month]) - MONTHS[month-1] + (leap && month==2 ? 1 : 0);
        if (day > maxDay) return BAD_TIME;
        if (at(s,i) == 'T' || at(s,i)=='t' || at(s,i)==' ') i++;
        int hour=digits(s,i,2); i+=2;
        if (at(s,i)==':') i++;
        int min=digits(s,i,2); i+=2;
        int sec=0;
        if (at(s,i)==':' || (at(s,i)>='0' && at(s,i)<='9')) {
            if (at(s,i)==':') i++;
            sec=digits(s,i,2); i+=2;
        }
        if (hour<0 || hour>23 || min<0 || min>59 || sec<0 || sec>59) return BAD_TIME;
        while (i<n && Character.isWhitespace(s.charAt(i))) i++;
        int offset=0;
        if (at(s,i)=='+' || at(s,i)=='-') {
            int sign=at(s,i++)=='+' ? 1 : -1;
            int h=digits(s,i,2); i+=2;
            if (at(s,i)==':') i++;
            int m=digits(s,i,2); i+=2;
            if (h<0 || h>23 || m<0 || m>59 || i!=n) return BAD_TIME;
            offset=sign*(h*60+m);
        } else if (i<n && !((n-i==1 && s.regionMatches(true,i,"Z",0,1))
                || (n-i==3 && s.regionMatches(true,i,"UTC",0,3)))) return BAD_TIME;
        int y=year-1;
        long days = y*365L + y/4 - y/100 + y/400 - 719162L + MONTHS[month-1]
                + (leap && month>2 ? 1 : 0) + day-1;
        return days*86400L + (hour*60L+min-offset)*60L + sec;
    }

    private static final class Rows extends DefaultHandler {
        final Sink sink;
        final Stats stats = new Stats();
        final String language = Locale.getDefault().getLanguage();
        final StringBuilder text = new StringBuilder();
        int depth;
        boolean closed, row, isChannel, clipped, preferred, bestTitle, bestDescr;
        String id, title, descr, category, episode, icon;
        String field;
        List<String> names;
        long start, stop;

        Rows(Sink sink) { this.sink = sink; }

        @Override public InputSource resolveEntity(String publicId, String systemId) {
            return new InputSource(new StringReader(""));
        }

        static String attr(Attributes a, String name) {
            String v=a.getValue(name);
            return v == null ? "" : v.trim();
        }

        @Override public void startElement(String ns, String tag, String qname, Attributes attrs) throws SAXException {
            if (tag.isEmpty()) tag=qname;
            if (++depth > 64) throw new BadXml("too_large");
            if (depth == 1) {
                if (!"tv".equals(tag)) throw new BadXml("root_not_tv");
            } else if (depth == 2) {
                if (Thread.currentThread().isInterrupted()) throw new BadXml("cancelled");
                isChannel = "channel".equals(tag);
                if (!isChannel && !"programme".equals(tag)) return;
                id=attr(attrs,isChannel?"id":"channel");
                if (!isChannel) {
                    start=parseTime(attrs.getValue("start"));
                    stop=parseTime(attrs.getValue("stop"));
                    if (id.isEmpty() || start==BAD_TIME || stop==BAD_TIME || start>=stop) {
                        stats.badTimes++;
                        return;
                    }
                } else if (id.isEmpty()) return;
                row=true;
                names = isChannel ? new ArrayList<String>() : null;
                icon=title=descr=category=episode="";
                bestTitle=bestDescr=false;
            } else if (depth==3 && row) {
                switch (tag) {
                    case "icon":
                        if (icon.isEmpty()) icon=attr(attrs,"src");
                        return;
                    case "display-name": case "title": case "desc": case "category": case "episode-num":
                        field=tag;
                        String lang=attr(attrs,"lang");
                        preferred=!language.isEmpty() && (language.equalsIgnoreCase(lang)
                            || lang.regionMatches(true,0,language+"-",0,language.length()+1));
                        text.setLength(0); clipped=false;
                        break;
                    default: break;
                }
            }
        }

        @Override public void characters(char[] chars, int off, int len) {
            if (field == null || len == 0) return;
            int left=32768-text.length();
            if (len > left && !clipped) { stats.clipped++; clipped=true; }
            text.append(chars,off,Math.min(len,left));
        }

        @Override public void endElement(String ns, String tag, String qname) {
            if (depth == 3 && field != null) {
                if (clipped && text.length()>0 && Character.isHighSurrogate(text.charAt(text.length()-1)))
                    text.setLength(text.length()-1);
                String value=text.toString().trim();
                if (!value.isEmpty()) switch (field) {
                    case "display-name":
                        if (names!=null && names.size()<64) names.add(value);
                        else if (names!=null) stats.clipped++;
                        break;
                    case "title":
                        if (title.isEmpty() || (preferred && !bestTitle)) { title=value; bestTitle=preferred; }
                        break;
                    case "desc":
                        if (descr.isEmpty() || (preferred && !bestDescr)) { descr=value; bestDescr=preferred; }
                        break;
                    case "category":
                        if (category.isEmpty()) category=value;
                        else if (category.length()+value.length()<32768) category+=";"+value;
                        else stats.clipped++;
                        break;
                    case "episode-num":
                        if (episode.isEmpty()) episode=value;
                        break;
                    default: break;
                }
                field=null;
            } else if (depth==2 && row) {
                if (isChannel) {
                    sink.channel(id, names, icon);
                    stats.channels++;
                } else {
                    sink.programme(id,start,stop,title,descr,category,episode,icon);
                    stats.programmes++;
                }
                row=false;
            } else if (depth==1) closed=true;
            depth--;
        }
    }
}
