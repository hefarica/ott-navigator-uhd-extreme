package cristal.krystal;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.zip.CRC32;

public final class VisualCheck {
    private static int rejected;
    private static final float[] CAPS = {.50f,.60f,.15f,.20f};

    private static void require(boolean b,String name) {
        if (!b) throw new AssertionError(name);
    }
    private static void invalid(byte[] b,boolean newChecksum) {
        if (newChecksum) {
            CRC32 crc = new CRC32();
            crc.update(b,0,b.length-4);
            ByteBuffer.wrap(b).putInt(b.length-4,(int)crc.getValue());
        }
        try { new VisualScript(b); } catch (IllegalArgumentException ok) {
            rejected++;
            return;
        }
        throw new AssertionError("Corrupt program accepted");
    }
    private static void corrupt(byte[] b) {
        invalid(null,false);
        for (int i=0;i<b.length;i++) {
            byte[] x = b.clone();
            x[i] ^= 1;
            invalid(x,false);
            invalid(Arrays.copyOf(b,i),i>=16);
        }
        for (int[] c : new int[][]{
                {0,0}, {4,3}, {6,1}, {7,11}, {8,0}, {8,3}, {8,8}, {8,10}, {8,127}}) {
            byte[] x = b.clone();
            x[c[0]] = (byte)c[1];
            invalid(x,true);
        }
        invalid(Arrays.copyOf(b,b.length+1),true);
        byte[] x = new byte[24];
        ByteBuffer.wrap(x).putInt(0x43565031).putShort((short)4).putShort((short)12)
            .put((byte)2).putDouble(Double.NaN).put(new byte[]{1,1,1});
        invalid(x,true);
        byte[] z = new byte[20];
        ByteBuffer.wrap(z).putInt(0x43565031).putShort((short)4).putShort((short)12)
            .put(new byte[]{1,12,1,0,1,0,1,0});
        invalid(z,true);
    }
    public static void main(String[] args) throws Exception {
        byte[] script = Files.readAllBytes(Paths.get(args[0]));
        corrupt(script);
        VisualScript vm = new VisualScript(script);
        Arrays.fill(script,(byte)0);
        float[] in = new float[12], out = new float[4], base = new float[4];
        int count = 0;
        try (DataInputStream s = new DataInputStream(new BufferedInputStream(
                Files.newInputStream(Paths.get(args[1]))))) {
            int rows = s.readInt();
            for (int r=0;r<rows;r++) {
                for (int i=0;i<in.length;i++) in[i] = s.readFloat();
                vm.apply(in,out);
                for (int i=0;i<4;i++) {
                    float expected = s.readFloat();
                    if (out[i] != expected) throw new AssertionError("Row "+r+" channel "+i+
                            " VM "+out[i]+" Python "+expected);
                    require(out[i]>=0 && out[i]<=CAPS[i],"physical envelope");
                    if (in[11]==-1) base[i]=out[i];
                    if (in[11]==0) require(base[i]==out[i],"neutral advice");
                    if (base[i]==0) require(out[i]==0,"mode gate");
                    require(out[i]<=base[i]*1.080001 && out[i]>=base[i]*.919999,"advice trim");
                    count++;
                }
            }
            require(s.read()==-1,"input length");
        }
        for (float bad : new float[]{-1f,0f,1.25f,6f,Float.NaN,Float.POSITIVE_INFINITY}) {
            Arrays.fill(out,1f);in[10]=bad;
            vm.apply(in,out);
            for (float a:out) require(a==0,"invalid mode");
        }
        in[10]=4;in[11]=-1;vm.apply(in,base);
        in[11]=4.25f;vm.apply(in,out);require(Arrays.equals(base,out),"invalid advice");
        for (int i=0;i<in.length;i++) {
            float saved = in[i];in[i]=Float.NaN;
            vm.apply(in,out);
            for (float a:out) require(a==0,"signal missing");
            in[i]=saved;
        }
        System.out.println("PASS "+count+" exact float32 outputs across "+count/4+
            " samples. Invalid modes, missing signal, zero gates and 8% trim covered.");
        System.out.println("PASS "+rejected+" malformed CVP1 programs rejected.");
    }
}
