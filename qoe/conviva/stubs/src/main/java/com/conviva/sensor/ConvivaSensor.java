package com.conviva.sensor;

/**
 * COMPILE-ONLY STUB of the proprietary Conviva sensor API used by
 * `ConvivaSdkSensorAdapter`.
 *
 * This file exists so `:qoe:conviva` compiles and its unit tests run with no proprietary AAR in
 * the repository. It is compiled into a compile-only jar (see `build.gradle.kts`) and is never
 * packaged into the app. The real class with the same FQCN and signatures comes from the AAR
 * dropped into `app/port/qoe/conviva/libs/`; real-SDK verification is BLOCKED until that AAR and
 * a customer key are supplied (see `docs/CONVIVA.md`).
 */
public final class ConvivaSensor {

    public ConvivaSensor(String customerKey, String applicationName) {
    }

    public void createSession(String sessionId, ContentMetadata metadata, CustomerKey customerKey) {
    }

    public void reportPlaybackStarted(String variant, int bitrateKbps) {
    }

    public void reportVariantChanged(String variant, int bitrateKbps, String reason) {
    }

    public void reportBufferLevel(long bufferMs) {
    }

    public void reportRebufferStarted() {
    }

    public void reportRebufferEnded(long rebufferMs) {
    }

    public void reportDroppedFrames(long droppedFrames) {
    }

    public void reportSeek(long fromMs, long toMs) {
    }

    public void reportError(String code, String category, boolean fatal) {
    }

    public void reportPlaybackFailed(String message, ErrorMetadata errorMetadata) {
    }

    public void reportPlaybackEnded(String reason, long watchedMs) {
    }

    public void release() {
    }
}
