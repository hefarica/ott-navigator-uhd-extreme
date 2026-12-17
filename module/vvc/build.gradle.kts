plugins {
    id("com.android.library")
    kotlin("android")
}

android {
    namespace = "com.hfrc.ottnavigator.uhdextreme.module.vvc"
    compileSdk = 36

    defaultConfig {
        minSdk = 21
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // Module contract (Module / ModuleAvailability / ModuleContext) + the DeviceProfile it reads.
    implementation(project(":core:modules"))

    testImplementation("junit:junit:4.13.2")
    testImplementation(project(":core:modules"))
}