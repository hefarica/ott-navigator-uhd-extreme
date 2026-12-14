package com.hfrc.ottnavigator.uhdextreme.playback;

import java.io.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicInteger;
import com.sun.net.httpserver.HttpServer;
import static com.hfrc.ottnavigator.uhdextreme.playback.Continuity.*;

/** Transport is real HTTP on loopback. Time, counters and the video source are simulated. */
public final class ContinuityTest {
    static int checks;
    static void check(boolean condition) {
        checks++;
        if (!condition) throw new AssertionError("case "+checks);
    }
    static void detector() {
        Progress p=new Progress();
        check(p.sample(1,0,true,10,10,1,2200)==NONE);
        check(p.sample(1,1999,true,10,10,1,201)==NONE);
        check(p.sample(1,2000,true,10,10,1,0)==STARVED);
        check(p.sample(1,3000,true,10,10,1,0)==NONE);
        check(p.sample(1,4000,true,13,10,3,1000)==NONE);
        check(p.sample(1,5000,true,15,11,4,1500)==RECOVERED);
        check(p.sample(1,7000,true,16,11,5,22000)==VIDEO);
        check(p.sample(1,10000,false,17,11,6,22000)==NONE);
        check(p.sample(1,15000,true,17,11,6,22000)==NONE);
        check(p.sample(2,17000,true,17,11,6,22000)==NONE);
        check(p.sample(2,19200,true,17,11,6,22000)==STALLED);
        check(p.sample(2,21400,true,0,0,0,0)==NONE);
        check(p.sample(2,27401,true,0,0,0,0)==NONE);
        check(p.sample(2,29401,true,99000,0,0,0)==NONE);
        check(p.sample(2,31401,true,99000,-1,-1,0)==NONE);
    }
    static void replay() {
        long cut=6002;
        check(closed("read") && closed("eof") && !closed("close_unknown"));
        check(!canPrepare(false,cut,0,0,23411,0,true,true));
        check(!canPrepare(true,cut,0,0,23411,1,true,true));
        check(!canPrepare(true,cut,0,0,23411,0,false,true));
        check(!canPrepare(true,cut,0,0,23411,0,true,false));
        check(!canPrepare(true,cut,cut+1,0,23411,0,true,true));
        check(!canPrepare(true,cut,0,cut+1,23411,0,true,true));
        check(!canPrepare(true,cut,0,0,0,0,true,true));
        check(canPrepare(true,cut+5,cut+5,0,23411,0,true,true));
        check(!switchNow(23411,0,0) && !switchNow(351,0,1999));
        check(switchNow(350,0,10) && switchNow(23411,0,2000));
        check(proxy(new IOException(new ProtocolException(
            "Received HTTP_PROXY_AUTH (407) code while not using proxy")),null));
        check(!proxy(new ProtocolException("route 4071 unavailable"),503));
        check(!proxy(new IOException("file /407"),null));
        check(proxy(null,407) && !proxy(null,408));
    }
    static int get(URL url) throws Exception {
        HttpURLConnection h=(HttpURLConnection)url.openConnection(Proxy.NO_PROXY);
        h.setInstanceFollowRedirects(false);
        h.setConnectTimeout(3000); h.setReadTimeout(3000);
        try {
            int result=h.getResponseCode();
            if(result==200) try(InputStream in=h.getInputStream()) { check(in.read()==71); }
            return result;
        } finally { h.disconnect(); }
    }
    static void transport() throws Exception {
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        AtomicInteger requests=new AtomicInteger(),open=new AtomicInteger(),peak=new AtomicInteger();
        server.createContext("/",x->{
            peak.accumulateAndGet(open.incrementAndGet(),Math::max);
            int status=requests.incrementAndGet()==1?407:200;
            try {
                x.sendResponseHeaders(status,1);
                x.getResponseBody().write(71);
            } finally { open.decrementAndGet(); x.close(); }
        });
        server.start();
        try {
            URL url=new URL("http://127.0.0.1:"+server.getAddress().getPort()+"/");
            boolean refused=false;
            for(int i=0;i<19;i++) if(!refused) refused=proxy(null,get(url));
            check(refused && requests.get()==1);
            for(int attempt=0;attempt<10;attempt++) {
                check(get(url)==200);
                Progress p=new Progress();
                for(int second=0; second<=30; second++)
                    check(p.sample(attempt,second*1000, true,second*1000,50*second,48*second,15000)==NONE);
            }
            check(peak.get()==1 && requests.get()==11);
            System.out.println("HTTP loopback: 1 refusal, 10 explicit restarts, peak="+peak.get()+
                ". Simulated 10 x 30 s counters. No HDMI or codec test.");
        } finally { server.stop(0); }
    }
    public static void main(String[] args) throws Exception {
        detector(); replay(); transport(); System.out.println(checks+" checks passed");
    }
}
