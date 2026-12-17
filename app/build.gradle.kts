import java.util.Properties

plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// ---- Release signing ----------------------------------------------------------------------
// Reads app/port/keystore.properties (git-ignored; produced by the release tooling described
// in docs/SIGNING.md). When the file is absent the release build stays unsigned exactly as
// before, so CI and the device harness can build without secrets. The credentials are only
// handed to AGP: they never reach BuildConfig, a log line or a committed file.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.isFile) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}

// Build the exact same Voraz sources in Gradle and in the offline lab.
// The old header-only compiler uses JVM binary names for nested classes.
val materializarVoraz by tasks.registering(Sync::class) {
    from("../scripts/voraz/src") { include("*.java") }
    from("../scripts/flujo923") { include("Catalog.java") }
    into(layout.buildDirectory.dir("generated/voraz923"))
    filteringCharset = "UTF-8"
    filter { line: String -> line.replace("DataSource\$Factory","DataSource.Factory")
        .replace("HlsMediaPlaylist\$SegmentBase","HlsMediaPlaylist.SegmentBase") }
}
tasks.named("preBuild").configure { dependsOn(materializarVoraz) }

android {
    sourceSets.getByName("main").java.srcDir(layout.buildDirectory.dir("generated/voraz923"))
    sourceSets.getByName("main").java.srcDir("../scripts/qa917/src")
    namespace = "com.hfrc.ottnavigator.uhdextreme"
    compileSdk = 36
    // Pin the installed 36.0.0. AGP 8.9.2 defaults to build-tools 35.0.0 and would install it;
    // the task installed 36.0.0, so that is what the build uses.
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.hfrc.ottnavigator.cristal957"
        // Product floor: API 23. The old 21 floor forced dead branches in
        // EncryptedSharedPreferences and Media3; no target stick/box is below 23.
        minSdk = 23
        targetSdk = 36
        versionCode = 90511
        versionName = "9.5.7"
    }

    // Real native packaging: the hello-world is a smoke library, not a player engine.
    // It proves that each ABI split carries its own .so (and therefore a distinct hash)
    // before the FFmpeg/mpv tasks replace it with a real native component.
    externalNativeBuild {
        cmake {
            path = file("../native/helloworld/CMakeLists.txt")
            version = "3.31.6"
        }
    }
    ndkVersion = "27.3.13750724"

    // ------------------------------------------------------------------------------------
    // Flavors: "modules" dimension.
    //   base : open/compliance build. NO mpv, NO Conviva, NO ffmpeg/mpv native artifacts,
    //          NO NDK / externalNativeBuild. This is the build that can ship on the sticks
    //          with the stock Media3 pipeline.
    //   full : adds the closed/optional engines (:player:mpv, :qoe:conviva). Those modules
    //          are placeholders today, so the flavor currently differs only in its module
    //          graph; the native artifacts land with the native tasks.
    // ------------------------------------------------------------------------------------
    flavorDimensions += "modules"
    productFlavors {
        create("base") {
            dimension = "modules"
            // No applicationIdSuffix: both flavors are the same app id for side-load tests.
            versionNameSuffix = "-base"
        }
        create("full") {
            dimension = "modules"
            // The complete installation has the exact public version.
        }
    }

    // One universal install plus individual ABI checks (see tools/check_apk_size.ps1 for the size gate).
    // The skeleton has no .so files yet; the split outputs appear once the native modules
    // (:player:mpv, :module:vvc, :module:ll) actually package libraries per ABI.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    signingConfigs {
        if (keystorePropertiesFile.isFile) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // Debug stays unminified so the device harness can read stack traces and inspect.
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
        }
        // Keep the diagnostic names and shader resources on this standalone build. Signed with `signingConfigs.release` when
        // app/port/keystore.properties exists; otherwise the build stays unsigned (AGP names
        // the APK `*-unsigned.apk`) and the device evidence gate uses the debug APKs.
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
    }

    // JVM unit tests for the pure-Kotlin QoE wiring and the other pure logic in :app.
    testOptions {
        unitTests {
            isIncludeAndroidResources = false
            isReturnDefaultValues = true
        }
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
    implementation(project(":core:compat"))
    implementation(project(":core:uhd"))

    // Common module graph: every module the base build may link. All of these are compile
    // clean placeholders today; the owning tasks fill them in without touching this file.
    implementation(project(":core:player"))
    implementation(project(":core:modules"))
    implementation(project(":core:net"))
    implementation(project(":player:media3"))
    implementation(project(":qoe:api"))
    implementation(project(":qoe:otel"))
    implementation(project(":module:shaders"))
    implementation(project(":module:vvc"))
    implementation(project(":module:lua"))
    implementation(project(":module:ll"))

    // FULL flavor only: the mpv engine and the Conviva QoE sink. The base flavor must never
    // pull these (or their future native/payload artifacts) in.
    add("fullImplementation", project(":player:mpv"))
    add("fullImplementation", project(":qoe:conviva"))

    // Compose for TV. tv-material 1.0.0 needs Compose 1.6.8; the versions are pinned to the
    // ones that library itself declares so Gradle resolves a single Compose train.
    // Deviation: androidx.tv:tv-foundation:1.0.0 declares minSdk 23, so the manifest merger
    // rejects it for this minSdk 21 app (see docs/BUILD.md). tv-material alone is minSdk 21.
    implementation("androidx.tv:tv-material:1.0.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui:1.6.8")
    implementation("androidx.compose.foundation:foundation:1.6.8")
    implementation("androidx.compose.runtime:runtime:1.6.8")

    val media3Version: String by project
    for (component in listOf("exoplayer", "exoplayer-hls", "exoplayer-dash", "effect", "ui", "datasource")) {
        implementation("androidx.media3:media3-$component:$media3Version")
    }

    implementation("androidx.security:security-crypto:1.1.0")
    implementation(files("libs/libvlc-arm64.aar"))

    // Local unit tests (JVM) for the pure-Kotlin parts of :app (QoE observer, format mapping).
    testImplementation("junit:junit:4.13.2")

    // Deliberately no com.google.android.gms / play-services / firebase / cast / billing:
    // the Fire TV stick has no GMS and the app must build and run without it.
}
