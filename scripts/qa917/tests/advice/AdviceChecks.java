package cristal.krystal;

import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.security.cert.Certificate;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.lang.reflect.Field;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import com.hfrc.ottnavigator.uhdextreme.playback.CoachOptions;
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackCoach;

/** Deterministic unit checks. The HTTPS handler intercepts every outbound request in this JVM. */
public final class AdviceChecks {
    static final String URL1 = "https://model.invalid/v1/chat/completions";
    static final String FAKE = "fake-for-unit-test";
    static int count;
    static volatile int calls, responses, code = 200;
    static volatile String reply;
    static volatile boolean timedOut, unexpected;
    static volatile Fake connection;
    static volatile CountDownLatch block, entered;
    static final Thread render = Thread.currentThread();
    static final Field BUSY;
    static {
        try { BUSY=VisualAdvice.class.getDeclaredField("busy"); BUSY.setAccessible(true); }
        catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
    }

    static final class Fake extends HttpsURLConnection {
        volatile boolean worker, closed;
        final ByteArrayOutputStream request = new ByteArrayOutputStream();
        Fake(URL url){ super(url); }
        public String getCipherSuite(){ return null; }
        public Certificate[] getLocalCertificates(){ return null; }
        public Certificate[] getServerCertificates(){ return null; }
        public void connect(){ throw new AssertionError("No real HTTPS allowed"); }
        public void disconnect(){ closed=true; }
        public boolean usingProxy(){ return false; }
        public OutputStream getOutputStream(){
            calls++; worker=Thread.currentThread()!=render;
            return request;
        }
        public int getResponseCode() throws IOException {
            if (timedOut) throw new SocketTimeoutException("fake test timeout");
            return code;
        }
        public int getContentLength(){ return -1; }
        public InputStream getInputStream() throws IOException {
            responses++;
            if (block!=null) {
                entered.countDown();
                try { if (!block.await(3,TimeUnit.SECONDS)) throw new AssertionError("blocked"); }
                catch (InterruptedException ex) { throw new AssertionError(ex); }
            }
            return new ByteArrayInputStream(reply.getBytes("UTF-8"));
        }
    }
    static void check(boolean ok,String why){ count++;if(!ok)throw new AssertionError(why); }
    static void options(boolean flag){ PlaybackCoach.INSTANCE.options = new CoachOptions(URL1,FAKE,flag); }
    static void sample(){ VisualAdvice.sample(127,3,0.2,9.4,17.1,.125,1); }
    static void window(){ for(int i=0;i<8;i++)sample(); }
    static void waitIdle() throws Exception {
        for(int n=0;n<1000;n++) {
            synchronized(VisualAdvice.class) { if(!BUSY.getBoolean(null))return; }
            Thread.sleep(2);
        }
        throw new AssertionError("job did not exit");
    }
    static void advance(){ SystemClock.now+=60000L; }
    static String response(String token) throws Exception {
        return new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",
            new JSONObject().put("content",token)))).toString();
    }
    static void expect(String json,int result)throws Exception{
        advance();reply=json;int before=calls;window();waitIdle();
        check(before+1==calls,"wrong send count for "+result);
        check(VisualAdvice.value()==result,"unexpected suggestion");
        check(connection.closed,"must disconnect");
    }
    public static void main(String[] args) throws Exception {
        URL.setURLStreamHandlerFactory(new URLStreamHandlerFactory(){
            public URLStreamHandler createURLStreamHandler(String scheme){
                if (!"https".equals(scheme) && !"http".equals(scheme)) return null;
                return new URLStreamHandler(){
                    protected URLConnection openConnection(URL url) {
                        if(!URL1.equals(url.toString())) unexpected=true;
                        return connection = new Fake(url);
                    }
                };
            }
        });
        options(true);window();waitIdle();check(calls==0,"default off");
        options(false);VisualAdvice.enable(true);window();waitIdle();
        check(calls==0 && VisualAdvice.value()<0,"dual permission");
        options(true);
        for(int i=0;i<8;i++) VisualAdvice.sample(0,1,.3,1,1,.2,0);
        check(calls==0,"normal");
        for(int i=0;i<8;i++) VisualAdvice.sample(0,Double.NaN,.3,1,1,.2,1);
        check(calls==0,"bad meter");
        reply=response("CLEAN");
        for(int i=0;i<7;i++)sample();
        waitIdle();check(calls==0,"warm-up");
        sample();waitIdle();
        check(calls==1 && VisualAdvice.value()==1,"active suggestion");
        check(connection.worker && connection.closed,"worker and cleanup");
        check(!connection.getInstanceFollowRedirects() && !connection.getUseCaches(),"redirect/cache");
        check(connection.getReadTimeout()==3500 && connection.getConnectTimeout()==2500,"timeouts");
        check(("Bearer "+FAKE).equals(connection.getRequestProperty("Authorization")),"only model token");
        check("POST".equals(connection.getRequestMethod()),"method");
        String payload=connection.request.toString("UTF-8");
        check(!payload.contains(FAKE) && !payload.contains("https://"),"private content");
        JSONObject root = new JSONObject(payload);
        check(root.length()==3 && root.getJSONArray("messages").length()==2,"envelope");
        JSONObject data=new JSONObject(root.getJSONArray("messages").getJSONObject(1).getString("content"));
        check(data.length()==8,"visual whitelist length");
        for(String field:Arrays.asList("mode","grain","edges","movement","chroma","staticEdges","turfFraction","darkFraction"))
            check(data.get(field) instanceof Number,field);
        check(data.getDouble("turfFraction")==1. && data.getDouble("grain")==3.,"arithmetic");
        SystemClock.now+=15000; check(VisualAdvice.value()==-1,"expiration");
        VisualAdvice.reset();VisualAdvice.enable(false);VisualAdvice.enable(true);window();waitIdle();
        check(calls==1,"no second call after toggle");
        SystemClock.now+=44999;window();waitIdle();check(calls==1,"limit");
        SystemClock.now+=1;window();waitIdle();check(calls==2,"minute");
        options(false);check(VisualAdvice.value()==-1,"permission revoked");options(true);
        expect(response("EDGE"),2);
        VisualAdvice.sample(0,1,0,64,1,0,1);
        check(VisualAdvice.value()==-1,"high-motion cut");
        expect(response("NEUTRAL"),0);expect(response("NATURAL"),3);
        options(true); check(VisualAdvice.value()==-1,"configuration changed");
        expect(response("CLEAN more"),-1);expect(response("EDGE\nDROP"),-1);
        expect(response("https://outside.invalid/"),-1);
        expect(response("CLEAN")+" trailing",-1);
        expect("{malformed",-1);
        expect(response("CLEAN").replace("\"message\"", "\"finish_reason\":\"length\",\"message\""),-1);
        expect(response("EDGE").replace("\"content\"", "\"tool_calls\":[],\"content\""),-1);
        expect(new String(new char[16385]).replace((char)0,' ')+response("EDGE"),-1);
        int returned=responses;
        code=302;expect(response("EDGE"),-1);
        code=429;expect(response("EDGE"),-1);
        code=200;timedOut=true;expect(response("EDGE"),-1);timedOut=false;
        check(responses==returned,"no redirect, retry or reading failed response");
        for(int scenario=0;scenario<4;scenario++) {
            advance(); reply=response("CLEAN");block=new CountDownLatch(1);entered=new CountDownLatch(1);
            window();check(entered.await(3,TimeUnit.SECONDS),"in-flight simulation");
            if(scenario==0)VisualAdvice.reset();
            if(scenario==1)VisualAdvice.enable(false);
            if(scenario==2)options(false);
            if(scenario==3)SystemClock.now+=8001;
            block.countDown();waitIdle();block=null;
            check(VisualAdvice.value()==-1,"stale result "+scenario);
            options(true);VisualAdvice.enable(true);
        }
        int old=calls;
        for(String bad:new String[]{"http://model.invalid/chat/completions",URL1+"?k=1",URL1+"#x",
            "https://usr@model.invalid/chat/completions","https://model.invalid/model",
            "https://model.invalid/../chat/completions","https://model.invalid:65536/chat/completions"}) {
            advance();PlaybackCoach.INSTANCE.options=new CoachOptions(bad,FAKE,true);
            window();waitIdle();check(old==calls,"unexpected destination");
        }
        advance();PlaybackCoach.INSTANCE.options=new CoachOptions(URL1,FAKE+"\r\nx: y",true);
        window();waitIdle();check(old==calls,"injected credential");
        VisualAdvice.enable(false);
        check(!unexpected,"wrong URL");
        System.out.println("PASS visual LLM mock, "+count+" checks, "+calls+" intercepted requests, zero network.");
    }
}
