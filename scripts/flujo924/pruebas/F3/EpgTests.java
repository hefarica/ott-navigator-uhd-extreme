package com.hfrc.ottnavigator.uhdextreme.epg;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.zip.GZIPOutputStream;

/** Standalone JVM checks. A synthetic HTTP handler isolates all connections in this process. */
public final class EpgTests {
    private static int checks;
    private static void ok(boolean test, String label) {
        checks++;
        if (!test) throw new AssertionError(label);
    }
    private static void eq(Object expected, Object got, String label) {
        ok(Objects.equals(expected,got),label);
    }
    private interface Case { void run() throws Exception; }
    private static void fail(String code, Case task) throws Exception {
        try { task.run(); }
        catch (EpgParser.Failure ex) {
            eq(code,ex.code,"error expected "+code);
            eq(code,ex.getMessage(),"redacted message");
            ok(ex.getCause()==null,"redacted cause");
            return;
        }
        throw new AssertionError("expected "+code);
    }
    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    private static InputStream xml(String s) { return new ByteArrayInputStream(bytes(s)); }
    private static byte[] gzip(byte[] b) throws IOException {
        ByteArrayOutputStream result=new ByteArrayOutputStream();
        try (GZIPOutputStream gz=new GZIPOutputStream(result)) { gz.write(b); }
        return result.toByteArray();
    }
    private static class Sink implements EpgParser.Sink {
        int count;
        String id,icon,ref,title,desc,cat,episode,image;
        long from,to;
        List<String> names;
        @Override public void channel(String id,List<String> names,String icon) {
            this.id=id; this.names=names; this.icon=icon;
        }
        @Override public void programme(String channel,long start,long stop,String title,String descr,
                                        String cat,String epi,String icon) {
            count++;
            this.ref=channel; this.from=start; this.to=stop; this.title=title;
            this.desc=descr; this.cat=cat; this.episode=epi; this.image=icon;
        }
    }
    private static final String HEADER="<?xml version='1.0' encoding='UTF-8'?>";
    private static final String BASIC="<tv><channel id='d'><display-name>Deportes</display-name></channel></tv>";
    private static final String TEST = "\ufeff"+HEADER
            +"<!DOCTYPE tv SYSTEM 'xmltv.dtd' [<!-- ] > -->"
            +"<!ENTITY ext SYSTEM 'file:///nonexistent-cristal-xmltv-test'>"
            +"<!ENTITY custom 'text > ]'><!ENTITY nested '&custom;&custom;'>]>"
            +"<tv><channel id='a&amp;b'><display-name>F&uacute;tbol&nbsp;TV</display-name>"
            +"<display-name>Fútbol &amp; Golf</display-name><icon src='a?x=1&y=2'/></channel>"
            +"<channel/><programme channel='a&amp;b' start='20260228013000 +0100' stop='20260227 20:30 -05:00'>"
            +"<title lang='en'>First</title><title lang='es-ES'>Baldur&eacute;s &#x26; Copa &#241;</title>"
            +"<desc>Señal 🎙 &ext; &nested; <![CDATA[&nbsp; <!DOCTYPE tv>]]></desc>"
            +"<category>Deportes</category><category>Resumen</category><episode-num>E7</episode-num>"
            +"<icon src='img.png'/></programme>"
            +"<programme channel='a' start='20260231000000Z' stop='20260328120000Z'/>"
            +"<programme channel='a' start='20261010120000' stop='20261010000000'/>"
            +"<programme channel='a' start='20261010120000Z' stop='20261010120000Z'/>"
            +"<programme channel='a' start='20261010120000Z'/><programme/><programme start='mal' stop='rot'/>"
            +"</tv>";

    private static void times() {
        String[] good = {"19700101000000","197001010000Z","19700101T00:00:00 UTC","19700101 00:00:00Z",
                "1970010100:00 utc","19700101053000 +0530","1969123119:00 -05:00","197001010000+0000"};
        for (String s:good) eq(0L,EpgParser.parseTime(s),"zero "+s);
        String[] bad={null,"","ts","1970","202600010000","202602290000","210002290000","202604310000",
                "202602000000","210001010060","2026010124:00:00","19700101000000+1260",
                "20260101000000Zjunk","20260101T01:00:0","200001010000:","123456789000","197001010000+2410",
                "19700101000000 UTC +0000","19700101000000--00","20260301T000060","00000101000000"};
        for (String s:bad) eq(EpgParser.BAD_TIME,EpgParser.parseTime(s),"invalid date");
        for (int y=1950; y<=2150; y++) for (int m=1; m<=12; m++) {
            LocalDate day=LocalDate.of(y,m,1);
            day=day.withDayOfMonth(day.lengthOfMonth());
            long expected=day.atTime(23,59,47).toEpochSecond(ZoneOffset.UTC);
            eq(expected,EpgParser.parseTime(day.toString().replace("-","")+"235947Z"),"calendar boundary");
        }
    }

    private static void fixture(InputStream input, int rawSize) throws Exception {
        Sink sink=new Sink();
        EpgParser.Stats s=EpgParser.parse(input,sink);
        eq(1,s.channels,"valid channels");
        eq(1,s.programmes,"valid programmes");
        eq(6,s.badTimes,"bad time or channel");
        eq((long)bytes(TEST).length,s.bytes,"bytes");
        eq((long)rawSize,s.wireBytes,"wire bytes");
        eq("a&b",sink.id,"channel id");
        eq(Arrays.asList("Fútbol TV","Fútbol & Golf"),sink.names,"names");
        eq("a?x=1&y=2",sink.icon,"raw ampersand");
        eq("a&b",sink.ref,"programme channel");
        eq(3600L,sink.to-sink.from,"zones");
        eq("Baldurés & Copa ñ",sink.title,"localized title");
        eq("Señal 🎙 &ext; &nested; &nbsp; <!DOCTYPE tv>",sink.desc,"entities remain inert");
        eq("Deportes;Resumen",sink.cat,"categories");
        eq("E7",sink.episode,"episode");
        eq("img.png",sink.image,"programme image");
    }

    private static void parse() throws Exception {
        byte[] raw=bytes(TEST), zipped=gzip(raw);
        fixture(new ByteArrayInputStream(raw),raw.length);
        fixture(new ByteArrayInputStream(zipped),zipped.length);
        for (int n:new int[]{1,2,3,5,17,31,127}) {
            fixture(new ByteArrayInputStream(raw) {
                @Override public synchronized int read(byte[] b,int pos,int len) {
                    return super.read(b,pos,Math.min(n,len));
                }
            },raw.length);
        }
        for (String codec:new String[]{"ISO-8859-1","windows-1252","CP1252","UTF-8"}) {
            String expected=codec.equals("ISO-8859-1") ? "Señal Ñandú" : "“Señal Ñandú” €";
            String latin="<?xml version='1.0' encoding='"+codec+"'?>"+BASIC.replace("Deportes",expected);
            Sink sink=new Sink();
            EpgParser.parse(new ByteArrayInputStream(latin.getBytes(codec.equals("UTF-8") ? "windows-1252":codec)),sink);
            eq(expected,sink.names.get(0),"encoding "+codec);
        }
        String namespaced="<x:tv xmlns:x='urn:xmltv'><x:channel id='e'><x:display-name>Ñ</x:display-name></x:channel></x:tv>";
        Sink n=new Sink();
        EpgParser.parse(new ByteArrayInputStream(namespaced.getBytes(StandardCharsets.UTF_16)),n);
        eq("Ñ",n.names.get(0),"namespace and BOM");
        for (int pad=16320; pad<=16400; pad++) {
            String xml="<tv>"+" ".repeat(pad)+"<channel id='ó'><display-name>♥&#x1F600;&eacute;</display-name></channel></tv>";
            Sink item=new Sink();
            EpgParser.parse(xml(xml),item);
            eq("♥😀é",item.names.get(0),"boundary entity");
        }
        Sink clipped=new Sink();
        String longName="x".repeat(32767)+"🎙";
        EpgParser.Stats limits=EpgParser.parse(xml(BASIC.replace("Deportes",longName)),clipped);
        eq(1,limits.clipped,"count long field once");
        eq(32767,clipped.names.get(0).length(),"avoid broken surrogate");
        fail("root_not_tv",()->EpgParser.parse(xml("<html/>"),new Sink()));
        fail("no_channels",()->EpgParser.parse(xml("<tv/>"),new Sink()));
        fail("no_channels",()->EpgParser.parse(xml("<tv><channel/></tv>"),new Sink()));
        fail("not_xml",()->EpgParser.parse(xml(""),new Sink()));
        fail("not_xml",()->EpgParser.parse(xml("[]"),new Sink()));
        fail("not_xml",()->EpgParser.parse(xml(BASIC+"junk"),new Sink()));
        fail("not_xml",()->EpgParser.parse(xml("<!DOCTYPE tv [<!ENTITY e '<'>"+BASIC),new Sink()));
        fail("not_xml",()->EpgParser.parse(xml("<tv><!DOCTYPE tv><channel id='x'/></tv>"),new Sink()));
        fail("not_xml",()->EpgParser.parse(xml("<tv><![CDATA[x</tv>"),new Sink()));
        fail("too_large",()->EpgParser.parseLimited(xml(BASIC),new Sink(),bytes(BASIC).length-1));
        EpgParser.parseLimited(xml(BASIC),new Sink(),bytes(BASIC).length);
        byte[] expanded=gzip(bytes(BASIC.replace("Deportes","a".repeat(65536))));
        fail("too_large",()->EpgParser.parseLimited(new ByteArrayInputStream(expanded),new Sink(),8192));
        fail("too_large",()->EpgParser.parse(xml("<tv>"+"<x>".repeat(65)),new Sink()));
        fail("too_large",()->EpgParser.parse(xml("<tv><channel id='"+"a".repeat(70000)+"'/></tv>"),new Sink()));
        fail("timeout",()->EpgParser.parse(new InputStream() {
            @Override public int read() throws IOException {throw new SocketTimeoutException("private");}
        },new Sink()));
        eq("error",new EpgParser.Failure("private?query").code,"redaction");
        eq("deportes 1",EpgParser.normalize(" Canal D&eacute;portes 1 HD 4K h.265 En vivo (TV)"),"quality");
        eq("ziggo sport 1",EpgParser.normalize("ZIGGO┃Sport 1 UHD H264 HD HEVC FHD HDR SD"),"tokens");
        eq("tv5 monde",EpgParser.normalize("TV5 MONDE"),"preserve channel name");
        eq("",EpgParser.normalize(null),"missing channel");
    }

    private static final String M3U = "\ufeff#EXTM3U x-tvg-url='https://fixture.invalid/a.xml' url-tvg=\"https://fixture.invalid/b.xml?x=1&amp;y=2,https://fixture.invalid/c.xml\"\r\n"
            +"#EXTINF:-1 TVG-ID=\"SPORT1\" tvg-name=\"Name, full\",F&uacute;tbol, Deportes\n#EXTVLCOPT:foo=bar\ns1\n"
            +"#EXTINF:-1 tvg-id='EXTRA' tvg-name='Sin nombre',\ns2\n"
            +"#EXTINF:-1 tvg-id=FALLBACK,Resumen\ns3";
    private static void playlist() throws Exception {
        List<String> channels=new ArrayList<>();
        List<String> urls=EpgPlaylist.parse(new ByteArrayInputStream(gzip(bytes(M3U))),
          (name,id,address)->channels.add(id+" "+name+" "+address));
        eq(Arrays.asList("SPORT1 Fútbol, Deportes s1","EXTRA Sin nombre s2","FALLBACK Resumen s3"),channels,"M3U entries");
        eq(3,urls.size(),"guide headers");
        ok(urls.get(1).endsWith("b.xml?x=1&y=2"),"guide metadata");
        fail("not_m3u",()->EpgPlaylist.parse(xml("Not a playlist"),(a,b,c)->{}));
        fail("too_large",()->EpgPlaylist.parse(xml("x".repeat(65537)),(a,b,c)->{}));
    }

    private static int calls, open, status=200;
    private static String field, response=BASIC;
    private static boolean retry, interrupt, stall;
    private static int partial;
    private static final String HOST="https://fixture.invalid";
    private static void transport() throws Exception {
        // Dedicated JVM process. Never contact a provider or a DNS service.
        URL.setURLStreamHandlerFactory(protocol -> {
            if (!"http".equals(protocol) && !"https".equals(protocol)) return null;
            return new URLStreamHandler() {
                @Override protected int getDefaultPort() { return "https".equals(protocol) ? 443 : 80; }
                @Override protected URLConnection openConnection(URL address) {
                    ++calls; ++open;
                    return new HttpURLConnection(address) {
                        @Override public void connect() {}
                        @Override public boolean usingProxy(){ return false; }
                        @Override public void disconnect(){ --open; }
                        @Override public int getResponseCode() throws IOException {
                            ok(!getInstanceFollowRedirects(),"forbid redirects");
                            eq(120000, getConnectTimeout(),"connect deadline");
                            eq(120000, getReadTimeout(),"read deadline");
                            eq("gzip",getRequestProperty("Accept-Encoding"),"gzip header");
                            ok(getRequestProperty("Authorization")==null && getRequestProperty("Cookie")==null,"no manual credentials");
                            if (stall) throw new SocketTimeoutException("private");
                            if (interrupt) throw new InterruptedIOException("private");
                            if (retry && calls<3) return 502;
                            return status;
                        }
                        @Override public String getHeaderField(String name) {
                            return name.equals(field) ? "999999999" : null;
                        }
                        @Override public InputStream getInputStream() throws IOException {
                            if (partial-- > 0) return new InputStream() {
                                @Override public int read() throws IOException { throw new IOException("private"); }
                            };
                            return new ByteArrayInputStream(gzip(bytes(response)));
                        }
                    };
                }
            };
        });
        ok(EpgDownload.samePanel(HOST,HOST+":443/path"),"same effective port");
        ok(EpgDownload.sameOrigin(HOST,HOST+"/path"),"HTTPS");
        ok(EpgDownload.samePanel("http://fixture.invalid","http://FIXTURE.invalid:80/path"),"HTTP");
        for (String other:new String[]{"https://different.invalid/","https://x@fixture.invalid","http://fixture.invalid",
                "file:///unreachable","https://fixture.invalid:444","https://fixture.invalid/#frag",
                "https://fixture.invalid\\@unrelated.invalid","https://fixture.invalid\nx","bad"}) {
            ok(!EpgDownload.samePanel(HOST,other),"reject other origin");
        }
        EpgDownload.Reader reader=in->EpgParser.parse(in,new Sink());
        fail("invalid_url",()->EpgDownload.fetch("broken",reader));
        for (int code:new int[]{301,302,401,403,404,429}) {
            calls=0; status=code;
            fail("http_"+code,()->EpgDownload.fetch(HOST,reader));
            eq(1,calls,"terminal status");
            eq(0,open,"socket closed");
        }
        status=503; field="Retry-After"; calls=0;
        fail("http_503_retry_after",()->EpgDownload.fetch(HOST,reader));
        eq(1,calls,"honor retry-after");
        status=200;field="Content-Length";
        fail("too_large",()->EpgDownload.fetch(HOST,reader));
        field=null;stall=true;calls=0;
        fail("timeout",()->EpgDownload.fetch(HOST,reader));
        eq(3,calls,"timeout limit");
        stall=false;interrupt=true;calls=0;
        fail("cancelled",()->EpgDownload.fetch(HOST,reader));
        eq(1,calls,"do not retry interruption");
        interrupt=false;retry=true; calls=0;
        EpgParser.Stats stats=EpgDownload.fetch(HOST,reader);
        eq(3,calls,"two retries on transient");
        eq(1,stats.channels,"retry success");
        ok(stats.fetchMs>=890,"clock includes retries");
        retry=false; partial=1; calls=0;
        EpgDownload.fetch(HOST,reader);
        eq(2,calls,"retry full transaction");
        calls=0;
        EpgDownload.fetch(HOST,input->{
            try { EpgDownload.fetch(HOST, reader); throw new AssertionError("concurrent read"); }
            catch (EpgParser.Failure e) { eq("busy",e.code,"serialize"); }
            return reader.read(input);
        });
        eq(1,calls,"only one request active");
        response=M3U;
        eq(3,EpgDownload.playlist(HOST,(a,b,c)->{}).size(),"catalogue");
        eq(0,open,"released connection");
    }

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.forLanguageTag("es-CO"));
        times(); parse(); playlist(); transport();
        System.out.println("PASS EPG checks="+checks+" JVM, HTTP simulado sin red");
    }
}
