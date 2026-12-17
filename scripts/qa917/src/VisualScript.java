package cristal.krystal;

import java.nio.ByteBuffer;
import java.util.zip.CRC32;

/**
 * CVP1 scalar evaluator for packaged SDR control formulas. The compiler emits
 * a bounded, acyclic sequence of loads, stores and arithmetic. All operands
 * and stack effects are validated before the first frame. No dynamic code,
 * jumps, reflection, external names, frame copies or per-sample allocations.
 */
public strictfp final class VisualScript {
    private final byte[] ops;
    private final int[] index;
    private final double[] literals;
    private final double[] locals;
    private final double[] stack = new double[24];

    private static void require(boolean ok) {
        if (!ok) throw new IllegalArgumentException("Invalid CVP1 policy");
    }

    public VisualScript(byte[] code) {
        require(code != null && code.length >= 16 && code.length <= 12 + 9*512);
        byte[] program = code.clone();
        CRC32 crc = new CRC32();
        crc.update(program, 0, program.length - 4);
        ByteBuffer b = ByteBuffer.wrap(program);
        require((int) crc.getValue() == b.getInt(program.length - 4));
        require(b.getInt() == 0x43565031);
        int n = b.getShort() & 65535, cells = b.getShort() & 65535;
        require(n >= 4 && n <= 512 && cells >= 12 && cells <= 64);
        ops = new byte[n];
        index = new int[n];
        literals = new double[n];
        locals = new double[cells];
        int depth = 0, assigned = 12;
        for (int i = 0; i < n; i++) {
            require(b.remaining() > 4);
            byte op = ops[i] = b.get();
            switch (op) {
                case 1: // Read input or a previously assigned local
                    require(b.remaining() >= 5);
                    index[i] = b.get() & 255;
                    require(index[i] < assigned);
                    depth++;
                    break;
                case 2:
                    require(b.remaining() >= 12);
                    literals[i] = b.getDouble();
                    require(Math.abs(literals[i]) <= 4096.0);
                    depth++;
                    break;
                case 3: case 4: case 5: case 6: case 7:
                    require(depth >= 2);
                    depth--;
                    break;
                case 8: case 9:
                    require(depth >= 1);
                    break;
                case 10: // Write each new local exactly once, in order
                    require(b.remaining() >= 5 && depth == 1 && assigned < cells);
                    index[i] = b.get() & 255;
                    require(index[i] == assigned);
                    assigned++;
                    depth--;
                    break;
                default:
                    throw new IllegalArgumentException("Unknown CVP1 operation");
            }
            require(depth <= stack.length);
        }
        require(b.remaining() == 4 && assigned == cells && depth == 4);
    }

    private static float cap(double value, double hi) {
        return value > 0 && value <= Double.MAX_VALUE ? (float)Math.min(value, hi) : 0f;
    }

    private static void clear(float[] out) {
        out[0] = out[1] = out[2] = out[3] = 0f;
    }

    /** Uses only the first 12 input elements. Normal and invalid measurements are neutral. */
    public synchronized void apply(float[] in, float[] out) {
        if (out == null || out.length < 4) throw new IllegalArgumentException("Output size");
        if (in == null || in.length < 12) { clear(out); return; }
        for (int i = 0; i < 12; i++) {
            float x = in[i];
            if (!(x >= -65536f && x <= 65536f)) { clear(out); return; }
            locals[i] = x;
        }
        int mode = (int)locals[10];
        if (locals[10] != mode || mode < 1 || mode > 5) { clear(out); return; }
        if (locals[11] < -1 || locals[11] > 3 || locals[11] != (int)locals[11]) locals[11] = -1;
        int sp = 0;
        for (int i = 0; i < ops.length; i++) {
            switch (ops[i]) {
                case 1: stack[sp++] = locals[index[i]]; break;
                case 2: stack[sp++] = literals[i]; break;
                case 3: sp--; stack[sp-1] += stack[sp]; break;
                case 4: sp--; stack[sp-1] -= stack[sp]; break;
                case 5: sp--; stack[sp-1] *= stack[sp]; break;
                case 6: sp--; stack[sp-1] = Math.min(stack[sp-1],stack[sp]); break;
                case 7: sp--; stack[sp-1] = Math.max(stack[sp-1],stack[sp]); break;
                case 8: stack[sp-1] = Math.abs(stack[sp-1]); break;
                case 9: stack[sp-1] = -stack[sp-1]; break;
                case 10: locals[index[i]] = stack[--sp]; break;
                default: clear(out); return;
            }
        }
        // Independent hardware-facing envelope, even for an incorrect formula.
        boolean enhancement = mode >= 2 && mode <= 4;
        out[0] = mode == 3 ? 0f : cap(stack[0], .50);
        out[1] = enhancement ? cap(stack[1], .60) : 0f;
        out[2] = enhancement ? cap(stack[2], .15) : 0f;
        out[3] = enhancement ? cap(stack[3], .20) : 0f;
    }
}
