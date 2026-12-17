package com.hfrc.ottnavigator.lab;

/** LUT de borde: 256 combinaciones x 8 módulos, 1 byte/celda (2048 B). Inmutable, consulta O(1).
 *  No guarda nada por fotograma; el cambio de combinación es inmediato (sin histéresis de fotogramas). */
public final class EdgeLut {
    public static final int MODULES = 8, COMBOS = 256, BYTES = COMBOS * MODULES;
    public static final String[] MODULE_NAMES = {"hevc_first", "ll_hls", "dash_ll", "hls_fmp4", "hdr_passthrough", "hw_10bit", "gpu_layers", "chain_marks"};
    public static final int PROHIBIDO = 0, PERMITIDO = 1, PREFERIDO = 2;
    public static final String[] BITS = {"hevc_runtime", "hevc_10bit_runtime", "hdr_runtime", "ll_connected", "fmp4_extractor", "dash_source", "hls_source", "chain_marks"};

    private final byte[] data;
    private EdgeLut(byte[] d) { data = d; }

    public static EdgeLut load(byte[] b) {
        if (b == null || b.length != BYTES) return null;
        for (byte x : b) if (x < 0 || x > 2) return null;
        return new EdgeLut(b.clone());
    }

    public int value(int combo, int module) {
        if (combo < 0 || combo > 255 || module < 0 || module > 7) return PROHIBIDO;
        return data[(combo << 3) | module];
    }
    public int moduleIndex(String name) { for (int i = 0; i < MODULES; i++) if (MODULE_NAMES[i].equals(name)) return i; return -1; }
    /** combo a partir de booleanos en el orden de BITS (bit 7 = BITS[0]). */
    public static int combo(boolean... b) {
        int v = 0; for (int i = 0; i < 8; i++) v = (v << 1) | (b != null && i < b.length && b[i] ? 1 : 0); return v;
    }
}
