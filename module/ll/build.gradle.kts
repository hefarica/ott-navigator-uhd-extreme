plugins {
    id("com.android.library")
    kotlin("android")
}

android {
    namespace = "com.hfrc.ottnavigator.uhdextreme.module.ll"
    compileSdk = 36

    defaultConfig {
        minSdk = 21
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            // The Media3 LiveConfiguration builder touches Android-named classes; the pure
            // unit tests only read its fields, so default values are enough off-device.
            isReturnDefaultValues = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // Every live-policy number (target offsets, speed bounds, <6 s latency target) comes from
    // the mechanics contract; this module never repeats them.
    implementation(project(":core:mechanics"))
    // Media3 1.4.1 models live settings as MediaItem.LiveConfiguration.
    implementation("androidx.media3:media3-common:1.4.1")
    testImplementation("junit:junit:4.13.2")
}
