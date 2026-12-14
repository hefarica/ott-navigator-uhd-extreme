import java.io.File;
import java.util.*;
import org.jf.dexlib2.*;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.iface.reference.MethodReference;
import org.jf.dexlib2.iface.instruction.ReferenceInstruction;
import org.jf.dexlib2.immutable.*;
import org.jf.dexlib2.writer.io.MemoryDataStore;
import org.jf.dexlib2.writer.pool.DexPool;

/** Compare normalized DEX bytes excluding just the permitted methods and the GLSL literal.
 * Remove the same members in both builds to avoid differences due to string indices. */
public final class Audit {
    static final String APP = "Lcom/hfrc/ottnavigator/uhdextreme/";
    static final String PLAYER = APP + "playback/PlaybackController;";
    static final String PASS = APP + "module/shaders/EasuProgram;";
    static final String BRIDGE = APP + "uhd/vpp/ChannelBridge;";
    static final Map<String, Set<String>> CHANGES = Map.of(
        PLAYER, Set.of("emitStats", "applyPlayback", "bindPlayer", "stop", "release"),
        PASS, Set.of("<init>", "drawFrame"));
    static final Set<String> hooks = new HashSet<>();
    static int resets;

    static byte[] normalize(DexFile dex, boolean candidate) throws Exception {
        List<ClassDef> classes = new ArrayList<>();
        for (ClassDef c : dex.getClasses()) {
            if (!CHANGES.containsKey(c.getType())) {
                classes.add(c);
                continue;
            }
            List<Field> fields = new ArrayList<>();
            for (Field f : c.getFields()) {
                if (!c.getType().equals(PASS) || !f.getName().equals("FRAGMENT")) fields.add(f);
            }
            List<Method> methods = new ArrayList<>();
            for (Method m : c.getMethods()) {
                if (!CHANGES.get(c.getType()).contains(m.getName())) {
                    methods.add(m);
                    continue;
                }
                if (candidate) for (var instruction : m.getImplementation().getInstructions()) {
                    if (instruction instanceof ReferenceInstruction ref &&
                        ref.getReference() instanceof MethodReference call && call.getDefiningClass().equals(BRIDGE)) {
                        hooks.add(call.getName());
                        if (call.getName().equals("reset")) ++resets;
                    }
                }
            }
            classes.add(new ImmutableClassDef(c.getType(), c.getAccessFlags(), c.getSuperclass(), c.getInterfaces(),
                c.getSourceFile(), c.getAnnotations(), fields, methods));
        }
        var bytes = new MemoryDataStore();
        DexPool.writeTo(bytes, new ImmutableDexFile(dex.getOpcodes(), classes));
        return bytes.getData();
    }

    public static void main(String[] args) throws Exception {
        var old = DexFileFactory.loadDexContainer(new File(args[0]), Opcodes.forApi(34));
        var updated = DexFileFactory.loadDexContainer(new File(args[1]), Opcodes.forApi(34));
        for (String name : List.of("classes2.dex", "classes13.dex")) {
            byte[] a = normalize(old.getEntry(name).getDexFile(), false);
            byte[] b = normalize(updated.getEntry(name).getDexFile(), true);
            if (!Arrays.equals(a,b)) throw new AssertionError("Other logic changed: " + name);
            System.out.println(name + " normalized unchanged code OK");
        }
        if (resets != 4 || !hooks.equals(Set.of("sample", "reset", "presentationTime", "bind", "drawn")))
            throw new AssertionError("Missing integration " + hooks);
        System.out.println("All five VPP hooks found");
    }
}
