package com.hfrc.ottnavigator.lab;

/**
 * Anatomía de la APK capturada AL ARRANQUE (antes de cualquier reproducción). Es la huella con la que
 * se elige/valida el JSON LAB BULLETPROOF. Serializable a JSON (claves fijas, ver schema.py).
 * No contiene credenciales ni rutas privadas.
 */
public final class Anatomy {
    // identidad de la APK
    public String apkSha256 = "";          // sha256 del APK instalado (medida sobre el archivo instalado)
    public String packageName = ""; public long versionCode = -1; public String versionName = "";
    public String signerSha256 = "";       // huella del certificado de firma
    public int minSdk = 0, targetSdk = 0;
    // capacidades del dispositivo (runtime)
    public boolean hevcDecoder = false; public boolean hevc10bit = false; public boolean av1Decoder = false;
    public boolean hdrPassthrough = false; public boolean mediaProjection = false;
    public String displayHz = ""; public String refreshModes = ""; public int memoryMb = 0;
    // capacidades de la propia APK (se leen del propio APK/assets/dex en tiempo de ejecución)
    public boolean hlsSource = false, dashSource = false, fmp4Extractor = false, tsExtractor = false, muxerPresent = false;
    public boolean llParserPresent = false, chainMarksPresent = false;
    public String media3Version = ""; public String kotlinRuntime = "";
    public String scannedAtUtc = ""; public long scanMs = 0;

    public boolean avcDecoder = false; public boolean selectorPresent = false; public String payloadSha256 = "";
    public boolean hevcUsable() { return hevcDecoder; }
}
