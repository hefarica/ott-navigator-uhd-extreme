// Isolated cadence input for the existing 9.5.6 MatchCadence display policy.
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import org.jf.dexlib2.*;
import org.jf.dexlib2.builder.*;
import org.jf.dexlib2.builder.instruction.*;
import org.jf.dexlib2.iface.*;
import org.jf.dexlib2.iface.instruction.*;
import org.jf.dexlib2.iface.reference.*;
import org.jf.dexlib2.immutable.*;
import org.jf.dexlib2.immutable.reference.*;
import org.jf.dexlib2.writer.io.MemoryDataStore;
import org.jf.dexlib2.writer.pool.DexPool;

public final class IntegrateAfr {
    static final String BASE = "a6d71b184e3d5e003e24694ca433730e550ac0791ca7650a1342a9363dc986d0";
    static final String DEX = "classes13.dex";
    static final String ROOT = "Lcom/hfrc/ottnavigator/uhdextreme/";
    static final String CONTROLLER = ROOT + "playback/PlaybackController;";
    static final String BRIDGE = ROOT + "uhd/vpp/AfrBridge;";
    static final String FORMAT = "Landroidx/media3/common/Format;";
    static final String PLAYER = "Landroidx/media3/exoplayer/ExoPlayer;";
    static final String CONTEXT = "Landroid/content/Context;";
    static final String FRAME = "bindPlayer$lambda$34(" + CONTROLLER + "JJ" + FORMAT + "Landroid/media/MediaFormat;)V";
    static final String FPS = "getCadenceFps()F";
    static final String STATS = "emitStats()V";
    static final MethodReference RESET = bridge("reset", "V");
    static final Map<String, MethodReference> HOOKS = Map.of(
        FRAME, bridge("frame", "V", "J", "J", FORMAT),
        FPS, bridge("resolve", "F", "F"),
        STATS, bridge("observe", "V", CONTEXT, PLAYER),
        "applyPlayback(Ljava/lang/String;" + ROOT + "player/StreamFormat;Ljava/lang/String;)V", RESET,
        "bindPlayer()V", RESET, "stop()V", RESET, "release()V", RESET);

    static MethodReference bridge(String name, String result, String... parameters) {
        return new ImmutableMethodReference(BRIDGE, name, Arrays.asList(parameters), result);
    }

    static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }

    static Method insert(Method m, String signature, boolean trace) {
        var body = new MutableMethodImplementation(m.getImplementation());
        var call = HOOKS.get(signature);
        require(AccessFlags.STATIC.isSet(m.getAccessFlags()) == signature.equals(FRAME), signature);
        switch (signature) {
            case FRAME -> {
                // v0 controller, v1:v2 presentationTimeUs, v3:v4 releaseTimeNs, v5 Format.
                require(body.getRegisterCount() == 7, FRAME);
                body.addInstruction(0, new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, 1, 5, call));
            }
            case FPS -> {
                var code = body.getInstructions();
                require(body.getRegisterCount() == 2 && code.size() == 12 &&
                    code.get(1).getOpcode() == Opcode.IF_EQZ && code.get(3).getOpcode() == Opcode.IF_EQZ &&
                    code.get(7) instanceof ReferenceInstruction ref &&
                    ref.getReference() instanceof MethodReference measured && measured.getName().equals("getMeasuredFps") &&
                    code.get(8).getOpcode() == Opcode.MOVE_RESULT && ((OneRegisterInstruction)code.get(8)).getRegisterA() == 0 &&
                    code.get(9).getOpcode() == Opcode.GOTO, FPS);
                // Only the live, first-frame-rendered branch reaches this instruction.
                body.addInstruction(9, new BuilderInstruction35c(Opcode.INVOKE_STATIC, 1, 0, 0, 0, 0, 0, call));
                // F1 observes the prediction but leaves the original measured FPS in v0.
                if (!trace) body.addInstruction(10, new BuilderInstruction11x(Opcode.MOVE_RESULT, 0));
            }
            case STATS -> {
                require(body.getRegisterCount() == 16, STATS);
                var original = body.newLabelForIndex(0);
                List<BuilderInstruction> entry = List.of(
                    new BuilderInstruction22c(Opcode.IGET_BOOLEAN, 0, 15, new ImmutableFieldReference(CONTROLLER, "active", "Z")),
                    new BuilderInstruction21t(Opcode.IF_EQZ, 0, original),
                    new BuilderInstruction22c(Opcode.IGET_OBJECT, 0, 15, new ImmutableFieldReference(CONTROLLER, "context", CONTEXT)),
                    new BuilderInstruction35c(Opcode.INVOKE_VIRTUAL, 1, 15, 0, 0, 0, 0,
                        new ImmutableMethodReference(CONTROLLER, "getExoPlayer", List.of(), PLAYER)),
                    new BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 1),
                    new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, 0, 2, call));
                for (int i = 0; i < entry.size(); ++i) body.addInstruction(i, entry.get(i));
            }
            default -> body.addInstruction(0, new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, 0, 0, call));
        }
        return new ImmutableMethod(CONTROLLER, m.getName(), m.getParameters(), m.getReturnType(),
            m.getAccessFlags(), m.getAnnotations(), m.getHiddenApiRestrictions(), body);
    }

    static void checkCall(Method m, String signature, boolean trace) {
        int count = 0;
        boolean afterResolve = false;
        for (var ins : m.getImplementation().getInstructions()) {
            if (afterResolve) {
                require(trace ? ins.getOpcode() == Opcode.GOTO :
                    ins.getOpcode() == Opcode.MOVE_RESULT && ((OneRegisterInstruction)ins).getRegisterA() == 0,
                    "Incorrect FPS result handling");
                afterResolve = false;
            }
            if (ins instanceof ReferenceInstruction ref && ref.getReference() instanceof MethodReference call &&
                call.getDefiningClass().equals(BRIDGE)) {
                require(call.equals(HOOKS.get(signature)) && (ins.getOpcode() == Opcode.INVOKE_STATIC ||
                    ins.getOpcode() == Opcode.INVOKE_STATIC_RANGE), "Unexpected call in " + signature);
                if (signature.equals(FRAME)) {
                    require(ins.getOpcode() == Opcode.INVOKE_STATIC_RANGE && ins instanceof RegisterRangeInstruction range &&
                        range.getStartRegister() == 1 && range.getRegisterCount() == 5, "Expected frame registers v1..v5");
                }
                afterResolve = signature.equals(FPS);
                count++;
            }
        }
        require(count == 1 && !afterResolve, "Expected one complete AFR call in " + signature);
    }

    enum Pass { PATCH, ORIGINAL, CANDIDATE }

    // During comparison omit exactly seven full method signatures on both sides.
    // Re-serializing the remainder cancels changes in string and method indices.
    static ImmutableDexFile transform(DexFile dex, Pass pass, boolean trace) {
        List<ClassDef> classes = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ClassDef c : dex.getClasses()) {
            if (!c.getType().equals(CONTROLLER)) {
                classes.add(c);
                continue;
            }
            List<Method> methods = new ArrayList<>();
            for (Method m : c.getMethods()) {
                String signature = m.getName() + "(" + String.join("", m.getParameterTypes()) + ")" + m.getReturnType();
                if (!HOOKS.containsKey(signature)) methods.add(m);
                else {
                    require(seen.add(signature), "Duplicate " + signature);
                    if (pass == Pass.PATCH) methods.add(insert(m, signature, trace));
                    if (pass == Pass.CANDIDATE) checkCall(m, signature, trace);
                }
            }
            classes.add(new ImmutableClassDef(c.getType(), c.getAccessFlags(), c.getSuperclass(), c.getInterfaces(),
                c.getSourceFile(), c.getAnnotations(), c.getFields(), methods));
        }
        require(seen.equals(HOOKS.keySet()), "Incomplete hooks " + seen);
        return new ImmutableDexFile(dex.getOpcodes(), classes);
    }

    static byte[] normalize(DexFile dex, Pass pass, boolean trace) throws Exception {
        var store = new MemoryDataStore();
        DexPool.writeTo(store, transform(dex, pass, trace));
        return store.getData();
    }

    public static void main(String[] args) throws Exception {
        boolean trace = args.length == 3 && args[2].equals("trace");
        require(args.length == 2 || trace, "Usage: IntegrateAfr.java PREVIOUS_APK OUT_DIR [trace]");
        Path input = Path.of(args[0]), out = Path.of(args[1]);
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(input));
        require(HexFormat.of().formatHex(digest).equals(BASE), "Expected restored 9.5.6");
        var opcodes = Opcodes.forApi(34);
        var original = DexFileFactory.loadDexContainer(input.toFile(), opcodes).getEntry(DEX).getDexFile();
        Files.createDirectories(out);
        Path target = out.resolve(DEX);
        require(!Files.exists(target), "Output already exists " + target);
        Path temp = Files.createTempFile(out, "afr-", ".dex");
        try {
            DexFileFactory.writeDexFile(temp.toString(), transform(original, Pass.PATCH, trace));
            var candidate = DexFileFactory.loadDexFile(temp.toFile(), opcodes);
            require(Arrays.equals(normalize(original, Pass.ORIGINAL, trace), normalize(candidate, Pass.CANDIDATE, trace)),
                "Unexpected changes outside the seven PlaybackController methods");
            Files.move(temp, target);
            System.out.println("classes13.dex verified. Seven AFR calls and all other methods unchanged. " +
                (trace ? "F1 uses original FPS." : "AFR uses resolved FPS."));
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
