import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.jf.dexlib2.*;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.iface.instruction.*;
import org.jf.dexlib2.iface.reference.*;
import org.jf.dexlib2.immutable.ImmutableClassDef;
import org.jf.dexlib2.rewriter.*;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;
import org.jf.dexlib2.writer.pool.DexPool;
import org.jf.dexlib2.writer.io.FileDataStore;

/** Build only the affected DEX files, with the original player and transport hooks. */
class Select {
    static final String PC = "Lcom/hfrc/ottnavigator/uhdextreme/playback/PlaybackController;";
    static final Set<String> ONLY = Set.of("monitorProgress()V");
    static final Opcodes API = Opcodes.forApi(28);
    static final Map<String,ClassDef> defs = new HashMap<>();
    static final Map<String,String> where = new HashMap<>();
    static final Set<String> changed = new TreeSet<>();

    static void require(boolean ok,String why) {
        if (!ok) throw new IllegalStateException(why);
    }
    static String shortName(Method m) {
        return m.toString().substring(m.getDefiningClass().length()+2);
    }
    static final String BUDGET="Lcom/hfrc/ottnavigator/uhdextreme/module/shaders/LiveFrameBudget;";
    static ClassDef replaceMethods(ClassDef old,List<Method> methods) {
        return new ImmutableClassDef(old.getType(),old.getAccessFlags(),old.getSuperclass(),
            old.getInterfaces(),old.getSourceFile(),old.getAnnotations(),old.getFields(),methods);
    }
    // Retain the 921 handoff, audio, pacing, thermal forecast, native and transport hooks.
    // Substitute just the predicate rate used for the automatic sports fallback.
    static ClassDef player(ClassDef old) {
        var original=BUDGET+"->getMeasuredFps()F";
        var refs=new DexRewriter(new RewriterModule(){
            @Override public Rewriter<MethodReference> getMethodReferenceRewriter(Rewriters r){
                return ref->ref.toString().equals(original)?
                    new org.jf.dexlib2.immutable.reference.ImmutableMethodReference(BUDGET,"nativeFallbackRate",
                          Collections.emptyList(),"F"):ref;
            }
        });
        int hits=0;
        List<Method> methods=new ArrayList<>();
        for(Method m:old.getMethods()){
            boolean select=ONLY.contains(shortName(m));
            if(select)for(Instruction i:m.getImplementation().getInstructions())
                if(i instanceof ReferenceInstruction ref && ref.getReference().toString().equals(original))hits++;
            methods.add(select?refs.getMethodRewriter().rewrite(m):m);
        }
        require(hits==1,"Unexpected native fallback references "+hits);
        return replaceMethods(old,methods);
    }
    static ClassDef budget(ClassDef old,ClassDef edit) {
        Set<String> keep=Set.of("getLevel","getSharpness","nativeFallbackRate");
        List<Method> methods=new ArrayList<>();
        int removed=0,added=0;
        for(Method m:old.getMethods()){
            if(keep.contains(m.getName()))removed++;
            else methods.add(m);
        }
        for(Method m:edit.getMethods())if(keep.contains(m.getName())){methods.add(m);added++;}
        require(removed==2&&added==3,"Budget hooks");
        return replaceMethods(old,methods);
    }
    static boolean internal(String t) {
        return t.startsWith("Lcom/hfrc/") || t.startsWith("Lcristal/") ||
            t.startsWith("Landroidx/media3/") || t.startsWith("Lcom/google/common/");
    }
    static boolean resolves(String t,String sig,boolean field,boolean stat,Set<String> seen) {
        if(t==null || !seen.add(t)) return false;
        ClassDef c=defs.get(t);
        // Android and JVM ancestors are supplied by the platform.
        if(c==null) return !internal(t) && !sig.startsWith("-><init>(");
        if(field) {
            for(Field f:c.getFields()) if(f.toString().equals(t+sig)) return ((f.getAccessFlags()&8)!=0)==stat;
        } else {
            for(Method m:c.getMethods()) if(m.toString().equals(t+sig)) return ((m.getAccessFlags()&8)!=0)==stat;
        }
        if(sig.startsWith("-><init>(")) return false;
        if(!field && !stat && Set.of("->equals(Ljava/lang/Object;)Z","->hashCode()I",
                "->toString()Ljava/lang/String;","->getClass()Ljava/lang/Class;").contains(sig)) return true;
        if(!"Ljava/lang/Object;".equals(c.getSuperclass()) &&
            resolves(c.getSuperclass(),sig,field,stat,seen)) return true;
        for(String i:c.getInterfaces()) if(resolves(i,sig,field,stat,seen)) return true;
        return false;
    }
    static void validate() {
        Set<String> errors=new TreeSet<>();
        int inbound=0,outbound=0,wire=0;
        for(ClassDef c:defs.values()){
            String owner=c.getType();
            if(!internal(owner)) continue;
            for(Method m:c.getMethods()){
                if(m.getImplementation()==null) continue;
                boolean edited=changed.contains(owner) && (!owner.equals(PC)||ONLY.contains(shortName(m)));
                for(Instruction i:m.getImplementation().getInstructions()){
                    if(!(i instanceof ReferenceInstruction ri)) continue;
                    Reference r=ri.getReference();
                    if(r instanceof TypeReference tr && edited && internal(tr.getType()) &&
                        !defs.containsKey(tr.getType())) errors.add("type "+tr.getType());
                    boolean field=r instanceof FieldReference;
                    if(!field && !(r instanceof MethodReference)) continue;
                    String t=field?((FieldReference)r).getDefiningClass():((MethodReference)r).getDefiningClass();
                    if(owner.equals(PC)&&t.equals("Lcristal/voraz/Wire;")) wire++;
                    if(!internal(t)||(!edited&&!changed.contains(t))) continue;
                    if(edited) outbound++; else inbound++;
                    String op=i.getOpcode().name();
                    boolean stat=op.startsWith("INVOKE_STATIC")||op.startsWith("SGET")||op.startsWith("SPUT");
                    if(!resolves(t,r.toString().substring(t.length()),field,stat,new HashSet<>()))
                        errors.add(m+" calls "+r);
                }
            }
        }
        require(errors.isEmpty(),"Unresolved visual references "+errors);
        require(outbound>0&&inbound>0&&wire>=8,"Missing inbound, outbound or Voraz calls");
        System.out.println("References OK incoming="+inbound+" outgoing="+outbound+" Voraz="+wire);
    }
    static void load(String name,byte[] data,boolean original) {
        for(ClassDef c:new DexBackedDexFile(API,data).getClasses()){
            String t=c.getType();
            require(defs.put(t,c)==null,"Duplicate "+t);
            if(original) where.put(t,name); else require(name.equals(where.get(t)),"Placement "+t);
        }
    }
    public static void main(String[] args) throws Exception {
        Path out=Paths.get(args[2]);
        Set<String> modified=new TreeSet<>();
        try(ZipFile zip=new ZipFile(args[0])){
            for(ZipEntry e:Collections.list(zip.entries()))
                if(e.getName().matches("classes[0-9]*[.]dex")) load(e.getName(),zip.getInputStream(e).readAllBytes(),true);
            Set<String> roots=new HashSet<>(Files.readAllLines(Paths.get(args[3])));
            for(ClassDef c:DexFileFactory.loadDexFile(args[1],API).getClasses()){
                String t=c.getType(),root=t.split("[$]",2)[0].replace(";","")+";";
                if((root.equals(PC)||root.equals(BUDGET))&&!t.equals(root)) continue;
                require(roots.contains(root),"Unexpected D8 dependency "+t);
                String dex=where.getOrDefault(t,where.get(root));
                if(dex==null && root.startsWith("Lcristal/krystal/")) dex=where.get("Lcristal/krystal/Render;");
                if(dex==null && root.endsWith("/ThermalWindow;")) dex=where.get(PC);
                require(dex!=null,"No original placement for "+t);
                where.put(t,dex);
                defs.put(t,t.equals(PC)?player(defs.get(t)):t.equals(BUDGET)?budget(defs.get(t),c):c);
                modified.add(dex); changed.add(t);
            }
            require(changed.containsAll(roots),"Missing compiled class");
            for(String dex:modified){
                DexPool pool=new DexPool(dex.equals("classes7.dex")?Opcodes.forApi(23):API);
                for(String t:new TreeSet<>(defs.keySet())) if(dex.equals(where.get(t)))pool.internClass(defs.get(t));
                FileDataStore dest=new FileDataStore(out.resolve(dex).toFile());
                try{pool.writeTo(dest);}finally{dest.close();}
            }
            defs.clear();
            for(String dex:new TreeSet<>(where.values()))
                load(dex,modified.contains(dex)?Files.readAllBytes(out.resolve(dex)):zip.getInputStream(zip.getEntry(dex)).readAllBytes(),false);
            require(defs.keySet().equals(where.keySet()),"Lost class");
            validate();
            Files.write(out.resolve("classes.txt"),changed);
            System.out.println("DEX "+modified+" classes="+defs.size()+" selected="+changed.size());
        }
    }
}
