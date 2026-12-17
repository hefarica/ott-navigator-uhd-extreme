package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Module boundary guards: no Android/player imports, only the OTel SDK + :qoe:api dependencies,
 * and the public surface really implements the SDK-free QoeSink contract.
 */
class OtelModuleContractTest {

    @Test
    fun `the module sources never reference Android, the player or Conviva`() {
        val rootPath = System.getProperty("qoe.otel.src.root")
            ?: error("qoe.otel.src.root system property is missing; see :qoe:otel build.gradle.kts")
        val root = File(rootPath)
        assertTrue("main source root missing: " + root.absolutePath, root.isDirectory)

        val sources = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("expected the OTel sink sources, found " + sources.size, sources.size >= 8)

        val forbidden = listOf(
            "import android.",
            "import androidx.",
            "androidx.media3",
            "com.hfrc.ottnavigator.uhdextreme.player",
            "exoplayer",
            "com.conviva",
        )
        val offenders = sources.filter { file ->
            file.readLines().any { line ->
                val trimmed = line.trimStart()
                for (token in forbidden) {
                    if (trimmed.contains(token)) return@any true
                }
                false
            }
        }.map { file -> file.name }

        assertTrue("forbidden imports in: " + offenders, offenders.isEmpty())
    }

    @Test
    fun `the module build depends only on the OTel SDK and the QoE API`() {
        val buildFile = findModuleBuildFile()
        val text = buildFile.readText()

        assertTrue(text.contains("project(\":qoe:api\")"))
        assertTrue(text.contains("io.opentelemetry:opentelemetry-api"))
        assertTrue(text.contains("io.opentelemetry:opentelemetry-sdk-trace"))
        assertTrue(text.contains("io.opentelemetry:opentelemetry-sdk-common"))
        assertTrue(text.contains("junit:junit"))

        // Inspect the actual dependency declarations, not the explanatory comments.
        val declaredDependencies = text.lines()
            .map { line -> line.trim() }
            .filter { line ->
                line.startsWith("implementation(") ||
                    line.startsWith("testImplementation(") ||
                    line.startsWith("add(")
            }
            .joinToString("\n")

        assertTrue("no OkHttp allowed", !declaredDependencies.contains("okhttp", ignoreCase = true))
        assertTrue("no grpc allowed", !declaredDependencies.contains("grpc", ignoreCase = true))
        assertTrue("no Media3 allowed", !declaredDependencies.contains("media3", ignoreCase = true))
        assertTrue("no androidx dependency allowed", !declaredDependencies.contains("androidx."))
        assertTrue("no Conviva allowed", !declaredDependencies.contains("conviva", ignoreCase = true))
        assertTrue(
            "the heavy OTLP exporter artifact is not allowed",
            !declaredDependencies.contains("opentelemetry-exporter-otlp"),
        )
    }

    @Test
    fun `OtelQoeSink implements the SDK-free QoeSink contract`() {
        assertTrue(QoeSink::class.java.isAssignableFrom(OtelQoeSink::class.java))
        assertTrue(QoeSink::class.java.isAssignableFrom(ErrorSink::class.java))

        val callbacks = QoeSink::class.java.declaredMethods.map { method -> method.name }.toSet()
        assertEquals(10, callbacks.size)
        for (method in OtelQoeSink::class.java.methods) {
            if (callbacks.contains(method.name)) {
                assertEquals(
                    "callback " + method.name + " must return void",
                    Void.TYPE,
                    method.returnType,
                )
            }
        }
    }

    @Test
    fun `OtelConfig rejects invalid configuration`() {
        assertThrows(IllegalArgumentException::class.java) {
            OtelConfig(endpoint = "ftp://collector/v1/traces")
        }
        assertThrows(IllegalArgumentException::class.java) {
            OtelConfig(endpoint = "http://collector/v1/traces", successfulSessionSampleRatio = 1.5)
        }
        assertThrows(IllegalArgumentException::class.java) {
            OtelConfig(endpoint = "http://collector/v1/traces", batchSize = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            OtelConfig(endpoint = "http://collector/v1/traces", exporterTimeoutMs = 0L)
        }
    }

    @Test
    fun `the OTel pipeline factory exposes an ErrorSink-backed contract`() {
        val config = OtelConfig(
            endpoint = "http://127.0.0.1:9/v1/traces",
            exporterTimeoutMs = 100L,
            scheduleDelayMs = 50L,
        )
        val handle = OtelQoe.open(config)
        try {
            assertTrue(QoeSink::class.java.isAssignableFrom(handle.sink.javaClass))
            assertTrue(handle.sink is ErrorSink)
        } finally {
            handle.close()
        }
    }

    private fun findModuleBuildFile(): File {
        var directory: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val marker = "namespace = \"com.hfrc.ottnavigator.uhdextreme.qoe.otel\""
        while (directory != null) {
            val candidates = listOf(
                File(directory, "build.gradle.kts"),
                File(directory, "app/port/qoe/otel/build.gradle.kts"),
            )
            for (candidate in candidates) {
                if (candidate.isFile && candidate.readText().contains(marker)) return candidate
            }
            directory = directory.parentFile
        }
        error("could not locate the :qoe:otel build.gradle.kts from " + System.getProperty("user.dir"))
    }
}
