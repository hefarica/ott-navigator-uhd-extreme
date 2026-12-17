package com.hfrc.ottnavigator.lab;
// JVM only. No synthetic data from either Android bootstrap or EGL.
final class DisplayStamps {
    static void attach(OutputClocks c){}
    static void detach(OutputClocks c){}
}
final class LabBoot {
    static final class Resolved { boolean labActive; Loaded loaded; }
    static final class Loaded { org.json.JSONObject manifest; }
}
final class Arranque { static LabBoot.Resolved current(){return null;} }
