import java.nio.file.Files;
import java.nio.file.Paths;
import com.hfrc.ottnavigator.uhdextreme.playback.Lectura4;
import cristal.flujo.ReservaLab;
import org.json.JSONObject;

public class PruebaLectura {
    public static void main(String[] args) throws Exception {
        byte[] raw=Files.readAllBytes(Paths.get("scripts/flujo923/lab/lab-4.json"));
        var pair=Lectura4.INSTANCE.parse(raw);
        var receipt=pair.getSecond();
        if(!receipt.getSha().equals(Lectura4.PIN)||receipt.getRules().size()!=12 ||
                pair.getFirst().getRules().size()!=12 || receipt.getPlan()==null) throw new AssertionError();
        JSONObject doc=new JSONObject(new String(raw,java.nio.charset.StandardCharsets.UTF_8));
        for(var name:receipt.getRules().keySet()){
            var r=ReservaLab.read(doc,name);
            if(r==null||r.targetS!=12||pair.getFirst().getRules().get(name).getTargetMs()!=1000*r.nativeTargetS)
                throw new AssertionError(name);
        }
        raw[3]^=1;
        try {Lectura4.INSTANCE.parse(raw);throw new AssertionError("modified");}
        catch(IllegalArgumentException expected) {}
        System.out.println("TOMA NATIVE PASS version="+receipt.getVersion()+" profiles=12 override=12s invalid=rejected");
    }
}
