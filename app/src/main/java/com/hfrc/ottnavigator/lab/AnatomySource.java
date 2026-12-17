package com.hfrc.ottnavigator.lab;

/** Fuente de anatomía: Android real (PackageManager/MediaCodecList) o JVM (pruebas). */
public interface AnatomySource {
    Anatomy read();
}
