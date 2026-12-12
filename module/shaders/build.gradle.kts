plugins {
    id("com.android.library")
    kotlin("android")
}

android {
    namespace = "com.hfrc.ottnavigator.uhdextreme.module.shaders"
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
            // The GLES guard reads Build.VERSION; the pure unit tests inject the level instead.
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
    // Mechanics.Shader holds the frame-budget policy (window, p95 quantile, ratio); the shader
    // module consumes it symbolically and never repeats those numbers.
    implementation(project(":core:mechanics"))
    // ShaderChain.toPlayerChain() returns the :core:player contract type, so it is part of the
    // public API of this module.
    api(project(":core:player"))
    // Media3 effect classes for GlesEffectFactory. Pinned to the same Media3 train as :app
    // (G4 moved :app to 1.8.1); mixing media3-effect 1.4.1 with media3-common 1.8.1 at runtime
    // is not a supported combination. The used API is identical on both versions.
    implementation("androidx.media3:media3-effect:1.8.1")
    testImplementation("junit:junit:4.13.2")
}
