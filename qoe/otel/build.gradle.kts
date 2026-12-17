plugins {
    id("com.android.library")
    kotlin("android")
}

android {
    namespace = "com.hfrc.ottnavigator.uhdextreme.qoe.otel"
    compileSdk = 36

    defaultConfig {
        minSdk = 21
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // The sink itself never touches android.*; the module is an Android library only because
    // :app links it. Its tests are plain JVM tests run by AGP's testDebugUnitTest.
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
    // The QoE contract. :qoe:api is SDK-free and stays the only project dependency.
    implementation(project(":qoe:api"))

    // OpenTelemetry Java SDK (Apache-2.0), stable API + trace SDK only. Deliberately NOT
    // opentelemetry-exporter-otlp: it pulls OkHttp/grpc transports (~several MB) that this
    // module does not need because the OTLP/HTTP JSON exporter below is a few dozen lines and
    // uses java.net.HttpURLConnection, available on every supported Android API.
    implementation("io.opentelemetry:opentelemetry-api:1.43.0")
    implementation("io.opentelemetry:opentelemetry-sdk-trace:1.43.0")
    implementation("io.opentelemetry:opentelemetry-sdk-common:1.43.0")

    testImplementation("junit:junit:4.13.2")
}

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    // The architecture guard scans the main sources to prove there is no android.*/androidx.*
    // and no player import in this module.
    systemProperty(
        "qoe.otel.src.root",
        layout.projectDirectory.dir("src/main/kotlin").asFile.absolutePath,
    )
}
