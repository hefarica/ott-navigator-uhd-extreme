import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.jf.dexlib2.*;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.iface.reference.*;
import org.jf.dexlib2.iface.instruction.ReferenceInstruction;
import org.jf.dexlib2.immutable.ImmutableDexFile;

/** Use Cristal's own engine definitions; retain Gradle's entire library graph and generated resources. */
public final class Link {
    static final String ROOT="Lcom/hfrc/ottnavigator/uhdextreme/";
    static final String CONTROL=ROOT+"playback/LiveLoadControl;";
    static final Opcodes OP=Opcodes.forApi(34);
    static final Map<String,ClassDef> defs=new HashMap<>();
    static final Set<String> errors=new TreeSet<>();
    static int checked;
    static boolean app(String type){return type.startsWith(ROOT);}
    static void require(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
    static boolean has(String owner,Reference r,int depth) {
        if(owner==null || depth>25)return false;
        ClassDef d=defs.get(owner);
        if("Ljava/lang/Object;".equals(owner))
            return r instanceof MethodReference && Set.of("hashCode()I","equals(Ljava/lang/Object;)Z","toString()Ljava/lang/String;")
                .contains(r.toString().split("->",2)[1]);
        // Kotlin flavor-mangled app methods cannot come from Closeable or another platform type.
        if(d==null && r instanceof MethodReference m && m.getName().contains("$app_"))return false;
        if(d==null)return owner.startsWith("Landroid/")||owner.startsWith("Ljava/")||owner.startsWith("Ljavax/");
        if(r instanceof MethodReference m){
            for(Method f:d.getMethods()) if(f.getName().equals(m.getName()) &&
                f.getReturnType().equals(m.getReturnType()) && f.getParameterTypes().equals(m.getParameterTypes())) return true;
            if(m.getName().equals("<init>"))return false;
        }else if(r instanceof FieldReference f){
            for(Field a:d.getFields())if(a.getName().equals(f.getName())&&a.getType().equals(f.getType()))return true;
        }
        for(String i:d.getInterfaces()) if(has(i,r,depth+1))return true;
        return has(d.getSuperclass(),r,depth+1);
    }
    static void verify(ClassDef d) {
        for(Method m:d.getMethods()) {
            if(m.getImplementation()==null) continue;
            for(var i:m.getImplementation().getInstructions()){
                if(!(i instanceof ReferenceInstruction ri))continue;
                var r=ri.getReference();
                String owner=r instanceof MethodReference a?a.getDefiningClass():
                    r instanceof FieldReference f?f.getDefiningClass():r instanceof TypeReference t?t.getType():"";
                if(!app(owner)&&!owner.startsWith("Landroidx/media3/")&&!owner.startsWith("Lcom/ape/crystalagent/"))continue;
                checked++;
                if(!defs.containsKey(owner)||(!(r instanceof TypeReference)&&!has(owner,r,0)))
                    errors.add(d.getType()+" -> "+r);
            }
        }
    }
    public static void main(String[] args)throws Exception {
        var pinned=DexFileFactory.loadDexContainer(new File(args[0]),OP);
        var built=DexFileFactory.loadDexContainer(new File(args[1]),OP);
        Path output=Path.of(args[2]);
        Map<String,ClassDef> engines=new TreeMap<>();
        for(int j:new int[]{2,11,13,17}) {
            for(ClassDef d:pinned.getEntry("classes"+j+".dex").getDexFile().getClasses()){
                String t=d.getType();
                require(app(t)&&!t.contains("/R$"),"unexpected library or generated resource "+t);
                String owner=t.substring(ROOT.length(),t.indexOf('$')==-1 ? t.length()-1 : t.indexOf('$'));
                if(!t.equals(CONTROL) && !Set.of("playback/LiveReserve","ui/PlaybackVisibilityKt",
                    "playback/NativeLiveRouting","playback/PlaybackShaderController","ui/LabActivity",
                    "playback/LiveProgress","playback/LiveForecast",
                    "module/shaders/EasuProgram","playback/LabStore","playback/LiveReadAhead","playback/net/ResilientHttpEngine",
                    "playback/net/ResilientHttpConnection","playback/net/UrlConnectionHttpOpener","net/UrlConnectionHttpTransport",
                    "playback/net/SingleConnectionLimiter").contains(owner))require(engines.put(t,d)==null,"duplicate "+t);
            }
        }
        Set<String> missing=new TreeSet<>(engines.keySet());
        for(String dex:built.getDexEntryNames()){
            var src=built.getEntry(dex).getDexFile();
            List<ClassDef> copy=new ArrayList<>();
            int changed=0;
            for(ClassDef d:src.getClasses()){
                String t=d.getType();
                ClassDef x=engines.getOrDefault(t,d);
                if(t.equals(ROOT+"net/XtreamClient;")){
                    List<Method> combined=new ArrayList<>();
                    for(Method m:x.getMethods())if(!Set.of("requestText","sleepBackoff").contains(m.getName()))combined.add(m);
                    for(Method m:d.getMethods())if(Set.of("requestText","sleepBackoff").contains(m.getName()))combined.add(m);
                    x=new org.jf.dexlib2.immutable.ImmutableClassDef(t,x.getAccessFlags(),x.getSuperclass(),x.getInterfaces(),
                        x.getSourceFile(),x.getAnnotations(),x.getFields(),combined);
                }
                if(missing.remove(t))changed++;
                require(defs.put(t,x)==null,"duplicate "+t);
                copy.add(x);
            }
            if(changed>0){
                System.out.println(dex+" shared application definitions="+changed);
                DexFileFactory.writeDexFile(output.resolve(dex).toString(),new ImmutableDexFile(src.getOpcodes(),copy));
            }
        }
        List<ClassDef> added=new ArrayList<>();
        for(String t:missing){
            ClassDef x=engines.get(t);
            defs.put(t,x);
            added.add(x);
        }
        if(!added.isEmpty())DexFileFactory.writeDexFile(output.resolve("classes"+(built.getDexEntryNames().size()+1)+".dex").toString(),new ImmutableDexFile(OP,added));
        require(defs.containsKey(CONTROL)&&defs.containsKey(ROOT+"playback/RefreshHost;")&&
            defs.containsKey("Landroidx/media3/exoplayer/dash/DashMediaSource;"),"runtime incomplete");
        for(var d:defs.values()) if(app(d.getType())||d.getType().startsWith("Lcom/ape/crystalagent/"))verify(d);
        System.out.println("total="+defs.size()+" new="+added.size()+" references="+checked+" unresolved="+errors.size());
        errors.stream().limit(25).forEach(System.out::println);
        require(errors.isEmpty(),"unresolved references");
    }
}
