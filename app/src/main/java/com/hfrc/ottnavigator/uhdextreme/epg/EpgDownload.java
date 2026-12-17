package com.hfrc.ottnavigator.uhdextreme.epg;

import java.io.*;
import java.net.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Single in-flight download across panel XMLTV and catalogue. No URL leaves this
 * class in an exception or log. The repository supplies the already-built URL.
 */
public final class EpgDownload {
    private EpgDownload() {}
    private static final int TIMEOUT_MS = 120000;
    private static final int RETRIES = 2;
    private static final AtomicBoolean BUSY = new AtomicBoolean();

    public interface Reader {
        /** Start a new transaction on each invocation. Roll back on any exception. */
        EpgParser.Stats read(InputStream input) throws IOException;
    }

    public static EpgParser.Stats fetch(String url, Reader reader) throws EpgParser.Failure {
        if (!BUSY.compareAndSet(false,true)) throw new EpgParser.Failure("busy");
        try {
            long t0=System.nanoTime();
            URL endpoint = endpoint(url);
            for (int attempt = 0; ;attempt++) {
                try {
                    EpgParser.Stats result = transfer(endpoint, reader::read, EpgParser.MAX_BYTES);
                    result.fetchMs = (System.nanoTime() - t0)/1_000_000L;
                    return result;
                } catch (EpgParser.Failure e) {
                    if (attempt >= RETRIES || !transientError(e.code)) throw e;
                    try { Thread.sleep(300L << attempt); }
                    catch (InterruptedException stop) {
                        Thread.currentThread().interrupt();
                        throw new EpgParser.Failure("cancelled");
                    }
                }
            }
        } finally { BUSY.set(false); }
    }

    public static List<String> playlist(String url, EpgPlaylist.Sink sink) throws EpgParser.Failure {
        if (!BUSY.compareAndSet(false,true)) throw new EpgParser.Failure("busy");
        try {
            URL endpoint = endpoint(url);
            return transfer(endpoint, input -> EpgPlaylist.parse(input, sink), EpgPlaylist.MAX_BYTES);
        } finally { BUSY.set(false); }
    }

    /** Match scheme, host and effective port. Do not pass credentials to a playlist URL. */
    public static boolean samePanel(String base, String target) {
        try {
            URL a=endpoint(base), b=endpoint(target);
            return a.getProtocol().equalsIgnoreCase(b.getProtocol()) &&
                    a.getHost().equalsIgnoreCase(b.getHost()) && port(a)==port(b);
        } catch (EpgParser.Failure e) {
            return false;
        }
    }

    public static boolean sameOrigin(String base, String target) {
        return samePanel(base,target) && target.regionMatches(true,0,"https://",0,8);
    }

    private static URL endpoint(String address) throws EpgParser.Failure {
        try {
            if (address!=null && address.indexOf('\\')<0 && address.indexOf('\n')<0 && address.indexOf('\r')<0) {
                URL url=new URI(address).parseServerAuthority().toURL();
                String proto=url.getProtocol();
                if (("http".equalsIgnoreCase(proto) || "https".equalsIgnoreCase(proto))
                        && url.getHost()!=null && !url.getHost().isEmpty()
                        && url.getUserInfo()==null && url.getRef()==null && port(url)>0 && port(url)<=65535) return url;
            }
        } catch (IllegalArgumentException | MalformedURLException | URISyntaxException ignored) {}
        throw new EpgParser.Failure("invalid_url");
    }

    private static int port(URL u) { return u.getPort()<0 ? u.getDefaultPort() : u.getPort(); }

    private static boolean transientError(String code) {
        switch (code) {
            case "network": case "timeout": case "http_408":
            case "http_500": case "http_502": case "http_503": case "http_504":
                return true;
            default: return false;
        }
    }

    private interface Response<T> { T read(InputStream input) throws IOException; }
    private static <T> T transfer(URL endpoint, Response<T> reader, long maxBytes)
            throws EpgParser.Failure {
        if (Thread.currentThread().isInterrupted()) throw new EpgParser.Failure("cancelled");
        HttpURLConnection conn=null;
        try {
            conn=(HttpURLConnection)endpoint.openConnection();
            conn.setRequestMethod("GET");
            conn.setUseCaches(false);
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            conn.setRequestProperty("Accept-Encoding","gzip");
            conn.setRequestProperty("User-Agent","Cristal-EPG/924");
            int code=conn.getResponseCode();
            if (code!=200) {
                // 401/403/404/429 and redirects are terminal. A server Retry-After
                // also suppresses immediate retries. The scheduler can retry later.
                if (code == 503 && conn.getHeaderField("Retry-After") != null)
                    throw new EpgParser.Failure("http_503_retry_after");
                throw new EpgParser.Failure(code>0 ? "http_"+code : "network");
            }
            String length=conn.getHeaderField("Content-Length");
            if (length!=null) {
                try {
                    if (Long.parseLong(length)> maxBytes)
                        throw new EpgParser.Failure("too_large");
                } catch (NumberFormatException ignored) {}
            }
            InputStream input=conn.getInputStream();
            try {
                return reader.read(input);
            } finally {
                // A close error cannot invalidate a transaction already committed by the sink.
                try { input.close(); } catch (IOException ignored) {}
            }
        } catch (IOException e) {
            throw EpgParser.asFailure(e);
        } catch (SecurityException e) {
            throw new EpgParser.Failure("network_policy");
        } finally {
            if (conn!=null) conn.disconnect();
        }
    }
}
