import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.jf.dexlib2.*;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.iface.instruction.*;
import org.jf.dexlib2.iface.instruction.formats.Instruction35c;
import org.jf.dexlib2.iface.reference.*;
import org.jf.dexlib2.immutable.*;
import org.jf.dexlib2.immutable.reference.ImmutableMethodReference;
import org.jf.dexlib2.builder.MutableMethodImplementation;
import org.jf.dexlib2.builder.instruction.*;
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
    static final String P="Lcom/hfrc/ottnavigator/uhdextreme/playback/";
    static final String FLOW=P+"Flujo;";
    static final String HOST=P+"RefreshHost;";
    static final String STRING="Ljava/lang/String;";
    static final String FROM="Landroidx/media3/common/MediaItem;->fromUri(Ljava/lang/String;)Landroidx/media3/common/MediaItem;";
    static final String CONTAINS="Lkotlin/text/StringsKt;->contains$default(Ljava/lang/CharSequence;Ljava/lang/CharSequence;ZILjava/lang/Object;)Z";

    static ImmutableMethodReference reference(String c, String n, String r, String ... args) {
        return new ImmutableMethodReference(c,n,List.of(args),r);
    }
    static Method body(Method old, MutableMethodImplementation impl) {
        return new ImmutableMethod(old.getDefiningClass(),old.getName(),old.getParameters(),old.getReturnType(),
            old.getAccessFlags(),old.getAnnotations(),old.getHiddenApiRestrictions(),impl);
    }
    static int index(MutableMethodImplementation impl,String ref) {
        int result=-1,i=0;
        for(Instruction ins:impl.getInstructions()){
            if(ins instanceof ReferenceInstruction ri && ri.getReference().toString().equals(ref)){
                require(result==-1,"Multiple anchors "+ref);result=i;
            }
            i++;
        }
        require(result>=0,"Missing anchor "+ref);
        return result;
    }
    static void replaceStatic(MutableMethodImplementation impl,String target,String name) {
        int at=index(impl,target);
        var i=(Instruction35c)impl.getInstructions().get(at);
        var m=(MethodReference)i.getReference();
        require(i.getOpcode()==Opcode.INVOKE_STATIC,target);
        impl.replaceInstruction(at,new BuilderInstruction35c(Opcode.INVOKE_STATIC,i.getRegisterCount(),
            i.getRegisterC(),i.getRegisterD(),i.getRegisterE(),i.getRegisterF(),i.getRegisterG(),
            new ImmutableMethodReference(FLOW,name,m.getParameterTypes(),m.getReturnType())));
    }
    // Retain all pre-existing transport and route hooks. Reject a mismatching
    // instruction layout rather than guessing Dalvik registers in a new base.
    static final String ZAP="Lcom/hfrc/ottnavigator/lab/ZapSession;";
    static final String ZAP_FRAME=P+"PlaybackController$bindPlayer$3;";
    static final String ZAP_OBJ="Ljava/lang/Object;";
    static void zapGuard(MutableMethodImplementation b, int self, String method, boolean bool) {
        require(self > 0,"Zap guard needs one local");
        var normal=b.newLabelForIndex(0);
        b.addInstruction(0,new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE,self,1,reference(ZAP,method,"Z",ZAP_OBJ)));
        b.addInstruction(1,new BuilderInstruction11x(Opcode.MOVE_RESULT,0));
        b.addInstruction(2,new BuilderInstruction21t(Opcode.IF_NEZ,0,normal));
        if(bool)b.addInstruction(3,new BuilderInstruction11x(Opcode.RETURN,0));
        else b.addInstruction(3,new BuilderInstruction10x(Opcode.RETURN_VOID));
    }
    static ClassDef zapController(ClassDef old) {
        var methods=new ArrayList<Method>();
        var need=new TreeSet<>(List.of("startPlayback","stop","release","buildMediaSource","requestLiveReturn",
            "handleLiveEnded","monitorProgress","emitStats","syncSourceFromFormat","playerState"));
        for(Method m:old.getMethods()) {
            String name=m.getName();
            if(!need.remove(name)){methods.add(m); continue;}
            var b=new MutableMethodImplementation(m.getImplementation());
            int regs=b.getRegisterCount();
            if(name.equals("startPlayback")){
                int at=-1;
                for(int k=0;k<b.getInstructions().size();k++){
                    var i=b.getInstructions().get(k);
                    if(i.getOpcode()==Opcode.IPUT_WIDE && i instanceof ReferenceInstruction ri &&
                       ri.getReference().toString().equals(PC+"->playbackGeneration:J")){
                        require(at<0 && i instanceof TwoRegisterInstruction r &&
                                r.getRegisterA()==0 && r.getRegisterB()==9 && regs==13,"Zap request layout");
                        at=k;
                    }
                }
                require(at>=0,"No generation update");
                b.addInstruction(at+1,new BuilderInstruction35c(Opcode.INVOKE_STATIC,4,9,0,1,12,0,
                    reference(ZAP,"request","V",ZAP_OBJ,"J",STRING)));
            }else if(name.equals("buildMediaSource")){
                String factory="Landroidx/media3/datasource/DataSource$Factory;";
                int at=index(b,PC+"->linearLive()"+factory);
                var move=b.getInstructions().get(at+1);
                require(move.getOpcode()==Opcode.MOVE_RESULT_OBJECT && ((OneRegisterInstruction)move).getRegisterA()==5,
                    "TS factory capture layout");
                b.addInstruction(at+2,new BuilderInstruction35c(Opcode.INVOKE_STATIC,1,5,0,0,0,0,
                    reference(FLOW,"zapLinear",factory,factory)));
                b.addInstruction(at+3,new BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT,5));
            }else if(name.equals("stop") || name.equals("release")){
                require(m.getParameters().isEmpty(),"Zap close signature");
                b.addInstruction(0,new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE,regs-1,1,
                    reference(ZAP,"close","V",ZAP_OBJ)));
            }else if(name.equals("playerState")){
                String state="Lcom/hfrc/ottnavigator/uhdextreme/player/PlayerState;";
                int at=index(b,state+"->PLAYING:"+state);
                var get=b.getInstructions().get(at);
                require(get.getOpcode()==Opcode.SGET_OBJECT,"Zap PLAYING layout");
                int out=((OneRegisterInstruction)get).getRegisterA();
                b.replaceInstruction(at,new BuilderInstruction35c(Opcode.INVOKE_STATIC,0,0,0,0,0,0,
                    reference(ZAP,"playing",state)));
                b.addInstruction(at+1,new BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT,out));
            }else if(name.equals("requestLiveReturn")){
                require(shortName(m).equals("requestLiveReturn(Ljava/lang/String;Z)Z"),"Retry ticket signature");
                zapGuard(b,regs-3,"opened",true);
            }else{
                require(m.getParameters().isEmpty() && m.getReturnType().equals("V"),"Zap gate signature "+name);
                zapGuard(b,regs-1,name.equals("handleLiveEnded")?"ended":"opened",false);
            }
            methods.add(body(m,b));
        }
        require(need.isEmpty(),"Incomplete zap wiring "+need);
        return replaceMethods(old,methods);
    }
    static ClassDef zapRenderer(ClassDef old) {
        var methods=new ArrayList<Method>();
        int count=0;
        for(Method m:old.getMethods()){
            if(!m.getName().equals("onRenderedFirstFrame")){methods.add(m);continue;}
            var b=new MutableMethodImplementation(m.getImplementation());
            String ev="Landroidx/media3/exoplayer/analytics/AnalyticsListener$EventTime;";
            require(b.getRegisterCount()==21 && shortName(m).equals("onRenderedFirstFrame("+ev+ZAP_OBJ+"J)V"),
                "Zap frame signature");
            var code=b.getInstructions();
            int at=-1;
            for(int k=0;k<code.size();k++) {
                var i=code.get(k);
                if(i instanceof ReferenceInstruction ref && ref.getReference().toString().equals(
                    PC+"->access$getRenderedFirstFrame$p("+PC+")Z")){at=k;break;}
            }
            require(at>0 && code.get(at) instanceof Instruction35c call && call.getRegisterC()==1 &&
                code.get(at-1) instanceof ReferenceInstruction r && r.getReference().toString().equals(ZAP_FRAME+"->this$0:"+PC) &&
                ((OneRegisterInstruction)code.get(at-1)).getRegisterA()==1,"Zap listener owner");
            var normal=b.newLabelForIndex(at);
            b.addInstruction(at++,new BuilderInstruction22x(Opcode.MOVE_OBJECT_FROM16,2,17));
            b.addInstruction(at++,new BuilderInstruction22x(Opcode.MOVE_WIDE_FROM16,4,19));
            b.addInstruction(at++,new BuilderInstruction35c(Opcode.INVOKE_STATIC,4,1,2,4,5,0,
                reference(ZAP,"first","Z",ZAP_OBJ,ev,"J")));
            b.addInstruction(at++,new BuilderInstruction11x(Opcode.MOVE_RESULT,6));
            b.addInstruction(at++,new BuilderInstruction21t(Opcode.IF_NEZ,6,normal));
            b.addInstruction(at,new BuilderInstruction10x(Opcode.RETURN_VOID));
            methods.add(body(m,b)); count++;
        }
        require(count==1,"Missing Analytics first-frame callback");
        return replaceMethods(old,methods);
    }

    static ClassDef player(ClassDef old,ClassDef edit) {
        // 923AP already contains all four hooks. Never insert them again.
        Map<String,Method> updates=new HashMap<>();
        for(Method m:edit.getMethods()) if(m.getName().startsWith("flujo")||m.getName().equals("updateLab"))
            updates.put(shortName(m),m);
        require(updates.size()==4,"Missing compiled Flujo hooks");
        List<Method> methods=new ArrayList<>();
        for(Method m:old.getMethods()){
            Method n=updates.remove(shortName(m));
            methods.add(n==null?m:n);
        }
        require(updates.isEmpty(),"923AP Flujo hook mismatch "+updates.keySet());
        return replaceMethods(old,methods);
    }
    // This release uses one final Media3 EGL swap. Keep every PTS and the
    // existing swap; fail the build if the register contract ever changes.
    static final String GL="Landroidx/media3/effect/FinalShaderProgramWrapper;";
    static ClassDef stamp(ClassDef old) {
        List<Method> methods=new ArrayList<>();
        int hits=0;
        for(Method m:old.getMethods()){
            if(!m.getName().equals("renderFrameToOutputSurface")) {methods.add(m);continue;}
            var b=new MutableMethodImplementation(m.getImplementation());
            String d="Landroid/opengl/EGLDisplay;",s="Landroid/opengl/EGLSurface;";
            int swap=index(b,"Landroid/opengl/EGL14;->eglSwapBuffers("+d+s+")Z");
            Instruction35c op=(Instruction35c)b.getInstructions().get(swap);
            require(b.getRegisterCount()==12 && op.getRegisterC()==7 && op.getRegisterD()==0 &&
              shortName(m).endsWith("GlTextureInfo;JJ)V"),"GL final output layout");
            b.replaceInstruction(swap,new BuilderInstruction35c(Opcode.INVOKE_STATIC,4,7,0,8,9,0,
                 reference("Lcom/hfrc/ottnavigator/lab/DisplayStamps;","swap","Z",d,s,"J")));
            methods.add(body(m,b));hits++;
        }
        require(hits==1,"final surface hook");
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
    static final Set<String> retired=new TreeSet<>();
    static void retireOldLambdas(Set<String> roots,Set<String> modified) {
        // Compose regenerates private lambda owners as the composable changes.
        // Only retire nested classes from complete, explicitly rebuilt families.
        for (String root:roots) {
            if (!(root.startsWith("Lcom/hfrc/ottnavigator/uhdextreme/ui/") ||
                root.endsWith("/ingest/IngestController;") || root.endsWith("/settings/SettingsStore;"))) continue;
            String prefix=root.substring(0,root.length()-1)+"$";
            for(String t: new ArrayList<>(defs.keySet())) if(t.startsWith(prefix)&&!changed.contains(t)){
                retired.add(t); modified.add(where.remove(t)); defs.remove(t);
            }
        }
        System.out.println("Retired nested classes="+retired.size());
    }
    static void validate() {
        Set<String> errors=new TreeSet<>();
        int inbound=0,outbound=0,wire=0,before=0,dash=0;
        for(ClassDef c:defs.values()){
            String owner=c.getType();
            if(!internal(owner)) continue;
            if(retired.contains(c.getSuperclass()==null?"":c.getSuperclass()) ||
                c.getInterfaces().stream().anyMatch(retired::contains)) errors.add("retired super "+owner);
            for(Field f:c.getFields()) if(retired.contains(f.getType())) errors.add("retired field "+f);
            for(Method m:c.getMethods()){
                if(retired.contains(m.getReturnType()) || m.getParameterTypes().stream().anyMatch(n->retired.contains(n.toString())))
                    errors.add("retired signature "+m);
                if(m.getImplementation()==null) continue;
                boolean edited=changed.contains(owner);
                for(Instruction i:m.getImplementation().getInstructions()){
                    if(!(i instanceof ReferenceInstruction ri)) continue;
                    Reference r=ri.getReference();
                    if(r instanceof TypeReference tr && (edited || retired.contains(tr.getType())) && internal(tr.getType()) &&
                        !defs.containsKey(tr.getType())) errors.add("type "+tr.getType());
                    boolean field=r instanceof FieldReference;
                    if(!field && !(r instanceof MethodReference)) continue;
                    String t=field?((FieldReference)r).getDefiningClass():((MethodReference)r).getDefiningClass();
                    if(owner.equals(HOST) && t.equals(FLOW)){
                        if(r.toString().equals(FLOW+"->beforeFrame(JJ)V")) before++;
                        if(r.toString().equals(FLOW+"->dash(Ljava/lang/String;)Z")) dash++;
                    }
                    if(owner.equals(PC)&&t.equals("Lcristal/voraz/Wire;")) wire++;
                    if(retired.contains(t)) errors.add("retired call "+m+" to "+t);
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
        require(before==1 && dash==1,"923AP output and DASH anchors "+before+" "+dash);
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
                if (root.endsWith("-IA;")) root=root.substring(0,root.length()-4)+";";
                if(root.equals(PC)&&!t.equals(root)) continue;
                if(t.contains("/ComposableSingletons$")){
                    int end=t.indexOf('$',t.indexOf('$')+1);
                    root=end<0?t:t.substring(0,end)+";";
                }
                require(roots.contains(root),"Unexpected D8 dependency "+t);
                String dex=where.getOrDefault(t,where.get(root));
                if(dex==null && root.startsWith("Lcristal/krystal/")) dex=where.get("Lcristal/krystal/Render;");
                if(dex==null && root.startsWith("Lcristal/voraz/")) dex=where.get("Lcristal/voraz/Wire;");
                if(dex==null && (root.startsWith(P) || root.startsWith("Lcom/hfrc/ottnavigator/lab/") || root.startsWith("Lcristal/") ||
                      root.startsWith("Lcom/hfrc/ottnavigator/uhdextreme/"))) dex=where.get(PC);
                require(dex!=null,"No original placement for "+t);
                where.put(t,dex);
                defs.put(t,t.equals(PC)?player(defs.get(t),c):c);
                modified.add(dex); changed.add(t);
            }
            require(defs.containsKey(HOST) && defs.containsKey(BUDGET),"923AP missing host");
            require(changed.containsAll(roots),"Missing compiled class");
            require(changed.contains(ZAP) && changed.contains(P+"SerialSwitchQueue;") &&
                changed.contains(P+"LiveBody;") && changed.contains(FLOW),"Missing atomic source implementation");
            defs.put(PC,zapController(defs.get(PC)));
            defs.put(ZAP_FRAME,zapRenderer(defs.get(ZAP_FRAME)));
            modified.add(where.get(ZAP_FRAME));changed.add(ZAP_FRAME);
            defs.put(GL,stamp(defs.get(GL)));modified.add(where.get(GL));changed.add(GL);
            require(changed.contains(P+"ProbeRenderersFactory;") && changed.contains(P+"ChannelAudioSync;")
                && changed.contains("Lcom/hfrc/ottnavigator/lab/OutputClocks;"),"Clock adapters missing");
            retireOldLambdas(roots,modified);
            Files.write(out.resolve("retired.txt"),retired);
            for(String dex:modified){
                DexPool pool=new DexPool((dex.equals("classes7.dex")||dex.equals("classes6.dex"))?Opcodes.forApi(23):API);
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
