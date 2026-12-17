import java.util.Properties

plugins {
    id("com.android.library")
    kotlin("android")
}

// ---------------------------------------------------------------------------------------------
// Customer key: read from keystore.properties when the operator supplies one, and exposed to the
// module through BuildConfig. No key is committed: without the file the value is empty, the
// module auto-disables and reports the reason. Supported locations (first match wins):
//   app/port/keystore.properties          (port-wide)
//   app/port/qoe/conviva/keystore.properties (module-local)
// Property name: CONVIVA_CUSTOMER_KEY.
// ---------------------------------------------------------------------------------------------
val convivaCustomerKey: String = run {
    val properties = Properties()
    listOf(
        rootProject.file("keystore.properties"),
        file("keystore.properties"),
    ).forEach { candidate ->
        if (candidate.isFile) {
            candidate.inputStream().use { stream -> properties.load(stream) }
        }
    }
    properties.getProperty("CONVIVA_CUSTOMER_KEY", "").trim()
}
val convivaCustomerKeyLiteral: String =
    "\"" + convivaCustomerKey.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

// ---------------------------------------------------------------------------------------------
// Compile-only stub of the proprietary Conviva sensor API. The stub sources live in stubs/ and
// are compiled into a jar that is added ONLY to compileOnly, so no Conviva class is ever packaged
// into the module or the app. The real AAR, when supplied, comes from libs/ (gitignored) and is
// added only if present; otherwise the module still compiles and its tests still run.
// ---------------------------------------------------------------------------------------------
val convivaStubClasses = layout.buildDirectory.dir("conviva-stub/classes")
val compileConvivaStub = tasks.register<org.gradle.api.tasks.compile.JavaCompile>("compileConvivaStub") {
    source = fileTree("stubs/src/main/java") { include("**/*.java") }
    classpath = files()
    destinationDirectory.set(convivaStubClasses)
    sourceCompatibility = "17"
    targetCompatibility = "17"
    options.encoding = "UTF-8"
}
val convivaStubJar = tasks.register<org.gradle.api.tasks.bundling.Jar>("convivaStubJar") {
    dependsOn(compileConvivaStub)
    from(convivaStubClasses)
    archiveFileName.set("conviva-sensor-stub.jar")
    destinationDirectory.set(layout.buildDirectory.dir("conviva-stub"))
}
val convivaStubJarFile = convivaStubJar.flatMap { task -> task.archiveFile }

// Any *.aar the operator drops into app/port/qoe/conviva/libs/. The directory is gitignored.
val convivaAarFiles = fileTree("libs") { include("**/*.aar") }

android {
    namespace = "com.hfrc.ottnavigator.uhdextreme.qoe.conviva"
    compileSdk = 36

    defaultConfig {
        minSdk = 21
        buildConfigField("String", "CONVIVA_CUSTOMER_KEY", convivaCustomerKeyLiteral)
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = false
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
    // The only project dependency: the SDK-free QoE contract.
    implementation(project(":qoe:api"))

    // Compile-only: signatures of the proprietary sensor API. Never packaged.
    compileOnly(files(convivaStubJarFile))

    // The real proprietary AAR, only when the operator dropped it into the gitignored libs/.
    if (!convivaAarFiles.isEmpty) {
        implementation(convivaAarFiles)
    }

    testImplementation("junit:junit:4.13.2")
}

// The stub jar must exist before Kotlin/Java compilation consumes the compileOnly classpath.
tasks.matching { task ->
    task.name.startsWith("compile") && task.name.endsWith("Kotlin")
}.configureEach {
    dependsOn(convivaStubJar)
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    // Isolation tests need to scan the module and the rest of the port without editing them.
    systemProperty("qoe.conviva.module.root", projectDir.absolutePath)
    systemProperty("qoe.conviva.port.root", rootProject.projectDir.absolutePath)
}
