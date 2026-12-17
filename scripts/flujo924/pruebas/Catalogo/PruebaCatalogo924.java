package cristal.metadata;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipFile;

public final class PruebaCatalogo924 {
    static int n;
    static void ok(boolean flag, String name) {
        if (!flag) throw new AssertionError(name);
        System.out.println("PASS "+(++n)+" "+name);
    }
    static void reject(Runnable action, String name) {
        try {action.run();} catch(IllegalArgumentException expected){ok(true,name);return;}
        throw new AssertionError("Accepted "+name);
    }
    static byte[] asset(ZipFile file,String name) throws Exception {
        return CatalogStore.bytes(file.getInputStream(file.getEntry("assets/"+name)));
    }
    static byte[] bad(byte[] original) { byte[] data=original.clone();data[0]^=1;return data; }
    static byte[] json(int build,String toma,String contour,String visual) {
        return ("""
        {"schema":"cristal.metadata/2","base":{"build":%d,"toma":"%s","contours":"%s","visual":"%s"},
        "viewer":{"program":"football","taste":"natural","mode":"normal","effective_mode":0,
                  "profile":"AUTO","transport":"auto","reserve":"profile"},
        "headers":{"h1":{"timeout_ms":7000,"retries":2,"encoding":"default"},
                   "h2":{"timeout_ms":7000,"retries":2,"encoding":"default"},
                   "h3":{"timeout_ms":7000,"retries":2,"encoding":"identity"}},
        "profiles":{"custom":{"target_s":12,"max_s":18,"startup_ms":500,"resume_ms":1000,
            "prefetch_segments":2,"denoiseMilli":45,"detailMilli":30,"intensity":0.5,
            "weights":[[0,0,0,0],[0,0,0,0],[0,0,0,0],[0,0,0,0],[0,0,0,0]]}}}
        """).formatted(build,toma,contour,visual).getBytes(StandardCharsets.UTF_8);
    }
    public static void main(String[] args)throws Exception {
        Path root=Files.createTempDirectory("metadata-test-");
        try(ZipFile zip=new ZipFile(args[0])) {
            Path lab=Paths.get(args[1]);
            byte[] legacy=asset(zip,"lab-3.json"), contour=asset(zip,"contours.json"), visual=asset(zip,"qa917/visual.json");
            byte[] modern=Files.readAllBytes(lab.resolve("lab-4.json"));
            byte[] contour4=Files.readAllBytes(lab.resolve("contours-4.json"));
            byte[] lut=Files.readAllBytes(lab.resolve("lut.bin"));
            File dir=root.toFile();
            CatalogStore old=new CatalogStore(dir,90524,legacy,contour,visual);
            CatalogStore live=new CatalogStore(dir,90524,legacy,contour,visual,modern,contour4,lut);
            String v=CristalMetadata.VISUAL_SHA256,t3=CristalMetadata.TOMA_SHA256,c3=CristalMetadata.CONTOURS_SHA256;
            String t4=CristalMetadata.LAB4_SHA256,c4=CristalMetadata.CONTOURS4_SHA256;
            byte[] current=json(90524,t4,c4,v);
            CristalMetadata m=live.verify(current);
            ok(m.base.isLab4() && m.profiles.size()==1,"LAB4 verified 90524");
            ok(CristalMetadata.parseVerified(current,90524,modern,contour4,visual).base.isLab4(),"public verifier");
            for(int version:new int[]{90521,90523,90524}){
                byte[] data=json(version,t3,c3,v);
                ok(live.verify(data).base.isLegacy() && old.verify(data).base.isLegacy(),"legacy "+version);
            }
            reject(()->old.verify(current),"LAB4 not installed");
            reject(()->live.verify(json(90523,t4,c4,v)),"modern wrong 90523");
            reject(()->live.verify(json(90521,t4,c4,v)),"modern wrong 90521");
            reject(()->live.verify(json(90524,t4,c3,v)),"mixed contours");
            reject(()->live.verify(json(90524,t3,c4,v)),"mixed LAB");
            reject(()->live.verify(json(90524,t4,c4,t3)),"foreign visual");
            reject(()->live.verify(json(90524,"","","")),"empty pins");
            reject(()->live.verify(json(90525,t3,c3,v)),"unknown legacy version");
            reject(()->new CatalogStore(dir,90524,legacy,contour,visual,bad(modern),contour4,lut),"damaged LAB");
            reject(()->new CatalogStore(dir,90524,legacy,contour,visual,modern,bad(contour4),lut),"damaged contours");
            reject(()->new CatalogStore(dir,90524,legacy,contour,visual,modern,contour4,bad(lut)),"damaged LUT");
            reject(()->new CatalogStore(dir,90524,legacy,contour,bad(visual),modern,contour4,lut),"damaged visual");
            reject(()->new CatalogStore(dir,90524,bad(legacy),contour,visual,modern,contour4,lut),"damaged backup");
            reject(()->new CatalogStore(dir,90523,legacy,contour,visual,modern,contour4,lut),"wrong running app");
            reject(()->new CatalogStore(dir,90524,legacy,contour,visual,modern,contour4,null),"missing LUT");
            try(CatalogStore.Pending pending=live.prepare(m,"custom",true)){pending.commit();}
            ok(live.load().active().base.isLab4(),"atomic save and load modern");
            ok(live.load().active().viewer.profile.equals("custom"),"profile retained");
            try {old.load();throw new AssertionError("legacy reader accepted LAB4");}
            catch(IllegalArgumentException yes){ok(true,"no downgrade on load");}
            try(CatalogStore.Pending pending=live.prepare(live.verify(json(90523,t3,c3,v)),"AUTO",true)){pending.commit();}
            ok(old.load().active().base.isLegacy(),"explicit legacy catalog");
            System.out.println("PASS CatalogStore 924 "+n);
        } finally {
            Files.deleteIfExists(root.resolve("cristal-catalog.bin"));
            Files.deleteIfExists(root);
        }
    }
}
