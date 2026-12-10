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

// Phase 1 contains only :core:mechanics. It is a plain Kotlin/JVM module, so it compiles
// and its golden suite runs with nothing but a JDK - no Android SDK needed.
// :app, :core:player, :core:net, :core:quality, :core:image, :core:data, the feature
// modules and :tv are added as each later phase lands.
include(":core:mechanics")
