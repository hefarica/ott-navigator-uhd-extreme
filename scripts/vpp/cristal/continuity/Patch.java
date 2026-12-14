import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.jf.dexlib2.*;
import org.jf.dexlib2.builder.*;
import org.jf.dexlib2.builder.instruction.*;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.iface.reference.*;
import org.jf.dexlib2.immutable.*;
import org.jf.dexlib2.immutable.reference.*;
import org.jf.dexlib2.writer.io.MemoryDataStore;
import org.jf.dexlib2.writer.pool.DexPool;
import static org.jf.dexlib2.Opcode.*;

/** Offline transformer for one pinned 9.5.6. Each edit must match once, in the expected register frame. */
public final class Patch {
    static final String BASE="a6d71b184e3d5e003e24694ca433730e550ac0791ca7650a1342a9363dc986d0";
    static final String P="Lcom/hfrc/ottnavigator/uhdextreme/playback/", C=P+"PlaybackController;",
        B=P+"LiveBridge;", F=P+"LiveFault;", R=P+"PlaybackController$requestLiveReturn$retry$1;",
        S="Ljava/lang/String;", H=P+"net/LiveHandoff;", A=P+"LiveCandidate;";
    static final String G="Lcom/hfrc/ottnavigator/uhdextreme/module/shaders/LiveFrameBudget;",
        GPU=P+"GpuBridge;", AFR=P+"RefreshHost;", O="Ljava/lang/Object;";
    static final String NET="Lcom/hfrc/ottnavigator/uhdextreme/net/", XT=P+"XtreamHints;", SET="Ljava/util/Set;";
    static boolean refresh;
    static void require(boolean b,String what) { if (!b) throw new IllegalStateException(what); }
    static BuilderInstruction call(String owner,String name,List<String> types,String result,int...regs) {
        int[] v=Arrays.copyOf(regs,5);
        return new BuilderInstruction35c(owner.equals(C)?INVOKE_DIRECT:INVOKE_STATIC,regs.length,
            v[0],v[1],v[2],v[3],v[4],new ImmutableMethodReference(owner,name,types,result));
    }
    static int at(MutableMethodImplementation body,int pc,Opcode expected) {
        int i=0;
        for(var ins:body.getInstructions()) {
            if (ins.getLocation().getCodeAddress()==pc) {
                require(ins.getOpcode()==expected,"unexpected opcode at "+pc+" expected "+expected);
                return i;
            }
            i++;
        }
        throw new IllegalStateException("missing offset "+pc);
    }
    static void add(MutableMethodImplementation b,int i,BuilderInstruction... instructions) {
        for (var ins:instructions) b.addInstruction(i++,ins);
    }
    static void branch(MutableMethodImplementation b,int i,BuilderInstruction call,BuilderInstruction... handled) {
        Label next=b.newLabelForIndex(i);
        add(b,i,call,new BuilderInstruction11x(MOVE_RESULT,0),new BuilderInstruction21t(IF_EQZ,0,next));
        add(b,i+3,handled);
    }
    static final Map<String,Integer> methods=new LinkedHashMap<>();
    static void configure(String stage,boolean shader) {
        methods.clear();
        if(shader && refresh) {
            methods.put(NET+"XtreamLiveStream$Companion;parse",22);
            methods.put(NET+"XtreamClient;livePlaybackUrl",10);
            return;
        }
        if(shader) {
            methods.put(G+"newStream",5);
            methods.put(G+"dropped",7);
            methods.put(G+"sample",7);
            return;
        }
        if (refresh) {
            methods.put(C+"bindPlayer",8);
            methods.put(C+"getCadenceFps",2);
            methods.put(C+"bindPlayer$lambda$34",7);
            methods.put(C+"pausePlayback",2);
            methods.put(C+"applyPlayback",16);
        }
        boolean nativeTrial=stage.equals("F2");
        methods.put(P+"LiveBody;finish",5);
        methods.put(C+"linearLive$lambda$19$lambda$18$lambda$17",14);
        methods.put(R+"run",16);
        methods.put(C+"warmReturn$lambda$62$lambda$61",29);
        methods.put(P+"LiveReconnect;classify",19);
        methods.put(C+"refuseLive",3);
        methods.put(C+"emitStats",16);
        methods.put(P+"UhdPlayerViewConfig;apply",10);
        methods.put(C+"stop",5);
        methods.put(C+"release",5);
        if(nativeTrial) { methods.put(C+"applyPlayback",16); methods.put(C+"syncSourceFromFormat",7); }
    }
    static Method patch(Method m) {
        var b=new MutableMethodImplementation(m.getImplementation());
        require(b.getRegisterCount()==methods.get(m.getDefiningClass()+m.getName()),"registers "+m);
        var ret=new BuilderInstruction10x(RETURN_VOID);
        switch (m.getName()) {
            case "parse" -> {
                add(b,at(b,0x14c,RETURN_OBJECT),call(XT,"record",List.of(O,O),"V",4,2));
                // Keep the original required key set, extend only optional metadata.
                add(b,at(b,0x21,INVOKE_STATIC),call(XT,"optional",List.of(SET),SET,4),
                    new BuilderInstruction11x(MOVE_RESULT_OBJECT,4));
            }
            case "livePlaybackUrl" -> add(b,at(b,0x2a,RETURN_OBJECT),call(XT,"bind",List.of(O,S),"V",8,9));
            case "newStream" -> add(b,0,call(P+"Pressure;","reset",List.of(O),"V",3));
            case "dropped" -> add(b,at(b,1,IF_GTZ),call(GPU,"drops",List.of(O,"I"),"I",5,6),
                    new BuilderInstruction11x(MOVE_RESULT,6));
            case "sample" -> {
                // v0 is the stock reset value. Skip restoration until one full healthy minute.
                int i=at(b,0x42,IPUT);
                Label exit=b.newLabelForIndex(at(b,0x75,MONITOR_EXIT));
                add(b,i,call(GPU,"allow",List.of(O),"Z",5),new BuilderInstruction11x(MOVE_RESULT,3),
                    new BuilderInstruction21t(IF_EQZ,3,exit));
                add(b,at(b,1,CONST_4),new BuilderInstruction22c(IGET_WIDE,3,5,new ImmutableFieldReference(G,"limitNs","J")),
                    call(GPU,"sample",List.of(O,"Ljava/lang/Long;","J"),"V",5,6,3,4));
            }
            case "bindPlayer" -> add(b,at(b,4,NEW_INSTANCE),
                call(AFR,"configure",List.of("Landroidx/media3/exoplayer/ExoPlayer;"),"V",0));
            case "pausePlayback" -> add(b,0,call(AFR,"close",List.of(C),"V",1));
            case "bindPlayer$lambda$34" -> add(b,0,new BuilderInstruction3rc(INVOKE_STATIC_RANGE,0,6,
                new ImmutableMethodReference(AFR,"frame",List.of(C,"J","J","Landroidx/media3/common/Format;"),"V")));
            case "getCadenceFps" -> branch(b,0,call(AFR,"replaces",List.of(C),"Z",1),
                new BuilderInstruction11n(CONST_4,0,0),new BuilderInstruction11x(RETURN,0));
            case "finish" -> {
                // Only fall-through from the catch block. The successful close jumps over this instruction.
                int i=at(b,0xd,MOVE_EXCEPTION);
                add(b,i+1,new BuilderInstruction21c(CONST_STRING,3,new ImmutableStringReference("close_unknown")));
            }
            case "linearLive$lambda$19$lambda$18$lambda$17" -> {
                int i=at(b,0x85,CONST_4);
                b.replaceInstruction(i,call(P+"Continuity;","closed",List.of(S),"Z",10));
                add(b,i+1,new BuilderInstruction11x(MOVE_RESULT,0));
            }
            case "run" -> {
                int i=at(b,0x6c,INVOKE_INTERFACE);
                add(b,i,new BuilderInstruction22c(IGET_BOOLEAN,0,15,new ImmutableFieldReference(R,"$canWarm","Z")),
                    new BuilderInstruction22c(IGET_WIDE,2,15,new ImmutableFieldReference(R,"$due","J")));
                branch(b,i+2,call(B,"prepare",List.of(C,"Z","J"),"Z",8,0,2,3),ret);
            }
            case "warmReturn$lambda$62$lambda$61" ->
                b.replaceInstruction(at(b,0xd5,INVOKE_DIRECT),call(B,"hold",List.of(C,H,A),"V",0,3,4));
            case "classify" -> {
                var ref=new ImmutableMethodReference(B,"proxy",List.of("Ljava/lang/Throwable;","Ljava/lang/Integer;"),"Z");
                branch(b,0,new BuilderInstruction3rc(INVOKE_STATIC_RANGE,16,2,ref),
                    new BuilderInstruction21c(SGET_OBJECT,0,new ImmutableFieldReference(F,"DENIED",F)),
                    new BuilderInstruction11x(RETURN_OBJECT,0));
            }
            case "refuseLive" -> {
                int i=at(b,0x1a,INVOKE_VIRTUAL);
                branch(b,i,call(B,"refused",List.of(C),"Z",2),ret);
            }
            case "apply" -> add(b,at(b,5,CONST_4),
                call(B,"bind",List.of("Landroidx/media3/ui/PlayerView;"),"V",9));
            case "stop","release" -> {
                add(b,0,call(B,"clear",List.of(C),"V",4));
                if(refresh) add(b,0,call(AFR,"close",List.of(C),"V",4));
            }
            case "emitStats" -> branch(b,0,call(B,"watch",List.of(C),"Z",15),
                new BuilderInstruction21c(CONST_STRING,0,new ImmutableStringReference("no_progress")),
                new BuilderInstruction11n(CONST_4,1,0),call(C,"requestLiveReturn",List.of(S,"Z"),"Z",15,0,1));
            // Isolated 2x2 comparison arm. The model, live and tunnel checks still precede these branches.
            case "applyPlayback" -> {
                if(refresh) add(b,0,call(AFR,"close",List.of(C),"V",12));
                else b.replaceInstruction(at(b,0xa6,IGET_BOOLEAN),new BuilderInstruction11n(CONST_4,4,1));
            }
            case "syncSourceFromFormat" -> b.replaceInstruction(at(b,0x40,MOVE_RESULT),new BuilderInstruction11n(CONST_4,1,1));
            default -> throw new IllegalArgumentException(m.toString());
        }
        if(refresh && "emitStats".equals(m.getName())) add(b,0,
            new BuilderInstruction22c(IGET_BOOLEAN,1,15,new ImmutableFieldReference(C,"nativeOnly","Z")),
            call(AFR,"tick",List.of(C,"Z"),"V",15,1));
        return new ImmutableMethod(m.getDefiningClass(),m.getName(),m.getParameters(),m.getReturnType(),
            m.getAccessFlags(),m.getAnnotations(),m.getHiddenApiRestrictions(),b);
    }
    static ImmutableDexFile transform(DexFile file,boolean apply) {
        List<ClassDef> classes=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for (ClassDef cls:file.getClasses()) {
            List<Method> kept=new ArrayList<>();
            for (Method method:cls.getMethods()) {
                String key=cls.getType()+method.getName();
                if (!methods.containsKey(key)) kept.add(method);
                else {
                    require(seen.add(key),"ambiguous "+key);
                    if (apply) kept.add(patch(method));
                }
            }
            classes.add(new ImmutableClassDef(cls.getType(),cls.getAccessFlags(),cls.getSuperclass(),cls.getInterfaces(),
                cls.getSourceFile(),cls.getAnnotations(),cls.getFields(),kept));
        }
        require(seen.equals(methods.keySet()),"incomplete edits "+seen);
        return new ImmutableDexFile(file.getOpcodes(),classes);
    }
    static byte[] normalized(DexFile dex) throws Exception {
        var store=new MemoryDataStore();
        DexPool.writeTo(store,transform(dex,false));
        return store.getData();
    }
    static String key(MethodReference m) {
        return m.getDefiningClass()+"->"+m.getName()+m.getParameterTypes()+m.getReturnType();
    }
    public static void main(String[] args) throws Exception {
        require(args.length==3 && Set.of("C1","F2","F4","F6").contains(args[2]),"base out C1|F2|F4|F6");
        Path input=Path.of(args[0]),out=Path.of(args[1]);
        require(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(input))).equals(BASE),"base");
        refresh="F6".equals(args[2]);
        var opcodes=Opcodes.forApi(34);
        var apk=DexFileFactory.loadDexContainer(input.toFile(),opcodes);
        for (String DEX : (refresh || args[2].equals("F4")) ? List.of("classes13.dex","classes2.dex") : List.of("classes13.dex")) {
        boolean shader=DEX.equals("classes2.dex");
        configure(args[2],shader);
        var original=apk.getEntry(DEX).getDexFile();
        var target=out.resolve(DEX);
        require(!Files.exists(target),"occupied");
        DexFileFactory.writeDexFile(target.toString(),transform(original,true));
        var trial=DexFileFactory.loadDexFile(target.toFile(),opcodes);
        require(Arrays.equals(normalized(original),normalized(trial)),"other code changed");
        var bridge=DexFileFactory.loadDexFile(out.resolve("classes17.dex").toFile(),opcodes);
        var signatures=new HashSet<String>();
        for (DexFile d: List.of(trial,apk.getEntry("classes11.dex").getDexFile(),apk.getEntry("classes13.dex").getDexFile(),apk.getEntry("classes2.dex").getDexFile(),bridge))
            for (var c:d.getClasses()) for (var m:c.getMethods())
                if ((m.getAccessFlags() & 1)!=0) signatures.add(key(m));
        int checked=0;
        for (var d: List.of(trial,bridge)) for (var c:d.getClasses()) for (var m:c.getMethods()) {
            if(m.getImplementation()==null) continue;
            for (var ins:m.getImplementation().getInstructions()) {
                if (!(ins instanceof org.jf.dexlib2.iface.instruction.ReferenceInstruction r) ||
                    !(r.getReference() instanceof MethodReference ref)) continue;
                String owner=ref.getDefiningClass();
                if ((d==bridge && (owner.equals(C)||owner.startsWith(NET+"JsonValue")||owner.equals(H)||owner.equals(A)||owner.equals(P+"LiveEdgeClock;")||owner.equals(P+"net/SingleConnectionLimiter;"))) ||
                    (d==trial && (owner.equals(B)||owner.equals(P+"Continuity;")||owner.equals(AFR)||owner.equals(XT)||owner.equals(GPU)||owner.equals(P+"Pressure;")))) {
                    require(signatures.contains(key(ref)),"unresolved "+ref); checked++;
                }
            }
        }
        require(checked>=(shader?4:25),"missing links");
        System.out.println(args[2]+" checked "+methods.size()+" methods, "+checked+" references");
        }
    }
}
