// pluginManagement has to be the first block in this file, so it comes before anything else.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ottnavigator-uhdextreme"

// ---- Kotlin/JVM modules (no Android SDK needed) ----
// :core:mechanics  generated value contract (golden suite)
// :core:compat     probe/profile/budget/quirk policy core
// :core:player     player contract shared by the player engines
// :core:modules    module registry / loader
// :core:uhd        pure UHD geometry/presentation policy (no Android deps)
// :qoe:api         QoE sink API shared by the QoE backends
include(":core:mechanics")
include(":core:compat")
include(":core:player")
include(":core:modules")
include(":core:uhd")
include(":qoe:api")

// ---- Android library modules (com.android.library, compileSdk 36, minSdk 21) ----
// :core:net        network / provider transport
// :player:media3   Media3 (ExoPlayer) LAN TS + HLS engine
// :player:mpv      libmpv engine (FULL flavor only)
// :qoe:otel        OpenTelemetry QoE sink
// :qoe:conviva     Conviva QoE sink (FULL flavor only)
// :module:shaders  GPU shader / upscaling module
// :module:vvc      VVC (H.266) decode chain
// :module:lua      Lua scripting module
// :module:ll       low-latency native module
include(":core:net")
include(":player:media3")
include(":player:mpv")
include(":qoe:otel")
include(":qoe:conviva")
include(":module:shaders")
include(":module:vvc")
include(":module:lua")
include(":module:ll")

// ---- Application ----
include(":app")
