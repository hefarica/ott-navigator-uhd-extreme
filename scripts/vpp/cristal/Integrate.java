// Local compatibility build for the owner's Cristal 45 LAB-BRAIN 9.5.6.
// The original package is a required input, never part of this repository.
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.jf.dexlib2.*;
import org.jf.dexlib2.builder.*;
import org.jf.dexlib2.builder.instruction.*;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.iface.instruction.*;
import org.jf.dexlib2.iface.reference.*;
import org.jf.dexlib2.iface.value.StringEncodedValue;
import org.jf.dexlib2.immutable.*;
import org.jf.dexlib2.immutable.reference.*;
import org.jf.dexlib2.immutable.value.ImmutableStringEncodedValue;

public final class Integrate {
    static final String ROOT = "Lcom/hfrc/ottnavigator/uhdextreme/";
    static final String CONTROLLER = ROOT + "playback/PlaybackController;";
    static final String SHADER = ROOT + "module/shaders/EasuProgram;";
    static final String BRIDGE = ROOT + "uhd/vpp/ChannelBridge;";
    static final String GL = "Landroidx/media3/common/util/GlProgram;";
    static final String PLAYER = "Landroidx/media3/exoplayer/ExoPlayer;";
    static final String CONTEXT = "Landroid/content/Context;";
    static final Set<String> patched = new TreeSet<>();
    static String fragment, next;

    static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }

    static String hash(Path path) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
    }

    public static void main(String[] args) throws Exception {
        Path input = Path.of(args[0]), out = Path.of(args[1]);
        require(hash(input).equals("a6d71b184e3d5e003e24694ca433730e550ac0791ca7650a1342a9363dc986d0"), "wrong base");
        var archive = DexFileFactory.loadDexContainer(input.toFile(), Opcodes.forApi(34));
        var shaderDex = archive.getEntry("classes2.dex").getDexFile();
        for (ClassDef c : shaderDex.getClasses()) if (c.getType().equals(SHADER)) {
            for (Field f : c.getStaticFields()) if (f.getName().equals("FRAGMENT")) {
                fragment = ((StringEncodedValue)f.getInitialValue()).getValue();
            }
        }
        require(fragment != null, "original shader missing");
        Files.writeString(out.resolve("fragment.glsl"), fragment);
        if (args.length == 2) return;
        require(args[2].equals("apply"), "unknown operation");
        next = Files.readString(out.resolve("candidate.glsl"));
        for (String file : List.of("classes2.dex", "classes13.dex")) {
            var dex = archive.getEntry(file).getDexFile();
            List<ClassDef> result = new ArrayList<>();
            for (ClassDef c : dex.getClasses()) {
                result.add(Set.of(SHADER, CONTROLLER).contains(c.getType()) ? edit(c) : c);
            }
            DexFileFactory.writeDexFile(out.resolve(file).toString(), new ImmutableDexFile(dex.getOpcodes(), result));
        }
        require(patched.equals(Set.of("FRAGMENT", "constructor", "drawFrame", "emitStats", "applyPlayback",
            "stop", "release", "bindPlayer")), "incomplete integration " + patched);
        System.out.println("Updated only PlaybackController and EasuProgram: " + patched);
    }

    static ClassDef edit(ClassDef c) {
        List<Field> fields = new ArrayList<>();
        for (Field f : c.getFields()) {
            if (c.getType().equals(SHADER) && f.getName().equals("FRAGMENT")) {
                patched.add("FRAGMENT");
                f = new ImmutableField(c.getType(), f.getName(), f.getType(), f.getAccessFlags(),
                    new ImmutableStringEncodedValue(next), f.getAnnotations(), f.getHiddenApiRestrictions());
            }
            fields.add(f);
        }
        List<Method> methods = new ArrayList<>();
        for (Method m : c.getMethods()) {
            String name = m.getName();
            boolean controller = c.getType().equals(CONTROLLER);
            if (controller ? Set.of("emitStats", "applyPlayback", "bindPlayer", "stop", "release").contains(name)
                           : Set.of("<init>", "drawFrame").contains(name)) {
                MutableMethodImplementation body = new MutableMethodImplementation(m.getImplementation());
                if (controller) hookPlayer(body, name);
                else {
                    if (name.equals("drawFrame")) {
                        require(m.getParameterTypes().toString().equals("[I, J]") &&
                            m.getReturnType().equals("V") && body.getRegisterCount() == 17 &&
                            !AccessFlags.STATIC.isSet(m.getAccessFlags()), "unexpected drawFrame(IJ)V");
                    }
                    hookShader(body, name);
                }
                m = new ImmutableMethod(c.getType(), name, m.getParameters(), m.getReturnType(),
                    m.getAccessFlags(), m.getAnnotations(), m.getHiddenApiRestrictions(), body);
            }
            methods.add(m);
        }
        return new ImmutableClassDef(c.getType(), c.getAccessFlags(), c.getSuperclass(), c.getInterfaces(),
            c.getSourceFile(), c.getAnnotations(), fields, methods);
    }

    static BuilderInstruction call(String name, String... args) {
        return new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, 0, args.length,
            new ImmutableMethodReference(BRIDGE, name, Arrays.asList(args), "V"));
    }

    static BuilderInstruction read(int target, String field, String type) {
        Opcode op = type.equals("Z") ? Opcode.IGET_BOOLEAN : type.equals("I") ? Opcode.IGET : Opcode.IGET_OBJECT;
        return new BuilderInstruction22c(op, target, 15, new ImmutableFieldReference(CONTROLLER, field, type));
    }

    static void hookPlayer(MutableMethodImplementation body, String name) {
        require(patched.add(name), "ambiguous " + name);
        if (!name.equals("emitStats")) {
            body.addInstruction(0, call("reset"));
            return;
        }
        // emitStats()V uses v15 as this. Its original registers are unmodified at entry.
        require(body.getRegisterCount() == 16, "register layout changed");
        var original = body.newLabelForIndex(0);
        List<BuilderInstruction> prologue = List.of(
            read(0, "active", "Z"), new BuilderInstruction21t(Opcode.IF_EQZ, 0, original),
            read(0, "context", CONTEXT),
            new BuilderInstruction35c(Opcode.INVOKE_VIRTUAL, 1, 15, 0, 0, 0, 0,
                new ImmutableMethodReference(CONTROLLER, "getExoPlayer", List.of(), PLAYER)),
            new BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 1),
            read(2, "liveStream", "Z"), read(3, "nativeOnly", "Z"),
            read(4, "surfaceWidth", "I"), read(5, "surfaceHeight", "I"),
            call("sample", CONTEXT, PLAYER, "Z", "Z", "I", "I"));
        for (int i = 0; i < prologue.size(); ++i) body.addInstruction(i, prologue.get(i));
    }

    static void hookShader(MutableMethodImplementation body, String name) {
        var code = body.getInstructions();
        int uniform = -1, draw = -1;
        boolean level = false, drawing = false;
        for (int i = 0; i < code.size(); i++) {
            var instruction = code.get(i);
            if (!(instruction instanceof ReferenceInstruction ref)) continue;
            if (ref.getReference() instanceof StringReference str) {
                if (str.getString().equals(fragment)) {
                    require(name.equals("<init>") && patched.add("constructor"), "ambiguous shader");
                    int reg = ((OneRegisterInstruction)instruction).getRegisterA();
                    body.replaceInstruction(i, new BuilderInstruction21c(Opcode.CONST_STRING, reg,
                        new ImmutableStringReference(next)));
                }
                if (str.getString().equals("uLevel")) level = true;
            }
            if (!(ref.getReference() instanceof MethodReference m)) continue;
            if (level && m.getDefiningClass().equals(GL) && m.getName().equals("setFloatUniform")) {
                var args = (FiveRegisterInstruction)instruction;
                require(args.getRegisterC() == 0 && args.getRegisterE() == 1 && uniform == -1,
                    "unexpected GL program or level register");
                uniform = i;
                level = false;
            }
            if (m.getName().equals("glDrawArrays")) drawing = true;
            if (drawing && m.getName().equals("checkGlError")) {
                draw = i;
                drawing = false;
            }
        }
        if (name.equals("drawFrame")) {
            require(uniform >= 0 && draw > uniform && patched.add(name), "GL call order");
            body.addInstruction(draw + 1, call("drawn"));
            body.addInstruction(uniform + 1, call("bind", GL, "F"));
            // Read the incoming presentationTimeUs before the method reuses its registers.
            body.addInstruction(0, new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, 15, 2,
                new ImmutableMethodReference(BRIDGE, "presentationTime", List.of("J"), "V")));
        }
    }
}
