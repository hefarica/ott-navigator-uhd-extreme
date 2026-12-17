import com.hfrc.ottnavigator.uhdextreme.net.TomaNet;
import com.hfrc.ottnavigator.uhdextreme.playback.net.ResilientHttpEngine;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

/** Exercise the full-release classes with the exact virtual method called by the pinned reader. */
public final class ReaderLoopback {
    static void check(boolean ok, String msg) { if(!ok) throw new IllegalStateException(msg); }
    public static void main(String[] args) throws Exception {
        var body = Files.readAllBytes(Path.of(args[0]));
        check(body.length > 8192 && body[0] == 0x47, "synthetic TS required");
        var requests = new AtomicInteger();
        var valid = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),1);
        server.createContext("/local.ts", x -> {
            requests.incrementAndGet();
            var h = x.getRequestHeaders();
            if ("GET".equals(x.getRequestMethod()) && "identity".equalsIgnoreCase(h.getFirst("Accept-Encoding"))
                && h.getFirst("Range")==null && h.getFirst("Authorization")==null && h.getFirst("Cookie")==null
                && "u=3".equals(h.getFirst("Priority"))) valid.incrementAndGet();
            x.getResponseHeaders().set("Content-Type","video/mp2t");
            x.sendResponseHeaders(200,body.length);
            try(var stream=x.getResponseBody()){stream.write(body);}
        });
        server.start();
        TomaNet.INSTANCE.setEnabled(true);
        try {
            String url="http://127.0.0.1:"+server.getAddress().getPort()+"/local.ts";
            var engine=new ResilientHttpEngine();
            var connection=engine.open(url,0,-1);
            int samples=0;
            var result=new ByteArrayOutputStream();
            try(connection) {
                byte[] chunk=new byte[4096];
                for(int n;(n=connection.read(chunk,0,chunk.length))!=-1;){
                    result.write(chunk,0,n);
                    check(connection.availableBytes$app_baseDebug()>=0,"negative read-ahead");
                    samples++;
                }
            }
            check(connection.availableBytes$app_baseDebug()==0,"closed reader");
            check(requests.get()==1 && valid.get()==1,"unexpected H3 request");
            check(Arrays.equals(body,result.toByteArray()),"byte mismatch");
            System.out.println("HTTP TEST PASSED bytes="+body.length+" readerChecks="+samples+" requests="+requests.get());
        } finally {
            TomaNet.INSTANCE.setEnabled(false);
            server.stop(0);
        }
    }
}
