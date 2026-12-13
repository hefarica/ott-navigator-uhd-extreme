plugins {
    id("com.android.library")
    kotlin("android")
}

android {
    namespace = "com.hfrc.ottnavigator.uhdextreme.module.lua"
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
            // The tests read manifest/script bytes and java.io only; default values keep the
            // Android unit-test runner from failing on unrelated framework classes.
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
    // Only the built-in, numerics-only stream policy uses this JVM interpreter.
    implementation("org.luaj:luaj-jse:3.0.1")
    // The Module contract (id, availability, start/stop) and its contract-test template.
    implementation(project(":core:modules"))
    // The cooperative callback budget (Mechanics.Lua.callback_budget_ms) is policy.
    implementation(project(":core:mechanics"))
    testImplementation("junit:junit:4.13.2")
}
