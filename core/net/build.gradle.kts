plugins {
    id("com.android.library")
    kotlin("android")
}

android {
    namespace = "com.hfrc.ottnavigator.uhdextreme.net"
    compileSdk = 36

    defaultConfig {
        minSdk = 21
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // Pure JVM unit tests (strict JSON/models/parsers/URL builders and the PHP contract test).
    // The main code intentionally uses only java.* / javax.* APIs, so these tests run on the
    // local JVM under :core:net:testDebugUnitTest without Robolectric.
    testImplementation("junit:junit:4.13.2")
}

