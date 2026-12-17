package com.hfrc.ottnavigator.uhdextreme.qoe.conviva

import com.hfrc.ottnavigator.uhdextreme.qoe.api.ContentMeta
import com.hfrc.ottnavigator.uhdextreme.qoe.api.NoopSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Activation gates: missing key, missing AAR, runtime key store override, BuildConfig override and
 * the fail-safe "AAR present but bad" path. None of these may throw.
 */
class ConvivaAutoDisableTest {

    private val meta = ContentMeta("BBC One HD", true, 0L, "hls", "none")

    @Test
    fun `production create without AAR auto-disables and reports both missing prerequisites`() {
        val handle = ConvivaQoe.create()
        try {
            assertFalse(handle.diagnostics.enabled)
            assertTrue(
                "reason must name the key: " + handle.diagnostics.reason,
                handle.diagnostics.reason.contains("customer key"),
            )
            assertTrue(
                "reason must name the AAR: " + handle.diagnostics.reason,
                handle.diagnostics.reason.contains("AAR"),
            )
            assertFalse(handle.diagnostics.customerKeyConfigured)
            assertFalse(handle.diagnostics.sensorClassesPresent)
            assertEquals(ConvivaDiagnostics.KEY_SOURCE_MISSING, handle.diagnostics.keySource)
            assertSame(NoopSink, handle.sink)
        } finally {
            handle.close()
        }
    }

    @Test
    fun `the disabled NoopSink accepts every callback`() {
        val handle = ConvivaQoe.create()
        val sink = handle.sink
        try {
            sink.onSessionStart("session-1", meta)
            sink.onPlaybackStart("1080p", 6_000)
            sink.onVariantChanged("720p", 3_500, "abr")
            sink.onBufferLevel(1_000L)
            sink.onRebufferStart()
            sink.onRebufferEnd(500L)
            sink.onDroppedFrames(1L)
            sink.onError("code", "category", true)
            sink.onSeek(0L, 1L)
            sink.onSessionEnd("stop", 1_000L)
        } finally {
            handle.close()
        }
    }

    @Test
    fun `a runtime encrypted store key overrides the missing BuildConfig key`() {
        val handle = ConvivaQoe.createInternal(
            keyStore = ConvivaKeyStore { "runtime-key" },
            applicationName = "app",
            buildConfigKey = "",
            sensorPresent = false,
        )
        try {
            assertFalse(handle.diagnostics.enabled)
            assertEquals(
                ConvivaDiagnostics.KEY_SOURCE_RUNTIME_STORE,
                handle.diagnostics.keySource,
            )
            assertTrue(handle.diagnostics.customerKeyConfigured)
            assertFalse(
                "the key is no longer missing: " + handle.diagnostics.reason,
                handle.diagnostics.reason.contains("missing customer key"),
            )
            assertTrue(handle.diagnostics.reason.contains("AAR"))
            assertSame(NoopSink, handle.sink)
        } finally {
            handle.close()
        }
    }

    @Test
    fun `the BuildConfig key is used when the runtime store has none`() {
        val handle = ConvivaQoe.createInternal(
            keyStore = null,
            applicationName = "app",
            buildConfigKey = "build-config-key",
            sensorPresent = false,
        )
        try {
            assertEquals(ConvivaDiagnostics.KEY_SOURCE_BUILD_CONFIG, handle.diagnostics.keySource)
            assertTrue(handle.diagnostics.customerKeyConfigured)
            assertFalse(handle.diagnostics.enabled)
        } finally {
            handle.close()
        }
    }

    @Test
    fun `the runtime store wins over the BuildConfig key`() {
        val handle = ConvivaQoe.createInternal(
            keyStore = ConvivaKeyStore { "runtime-key" },
            applicationName = "app",
            buildConfigKey = "build-config-key",
            sensorPresent = false,
        )
        try {
            assertEquals(
                ConvivaDiagnostics.KEY_SOURCE_RUNTIME_STORE,
                handle.diagnostics.keySource,
            )
        } finally {
            handle.close()
        }
    }

    @Test
    fun `a blank runtime store value does not mask the BuildConfig key`() {
        val handle = ConvivaQoe.createInternal(
            keyStore = ConvivaKeyStore { "   " },
            applicationName = "app",
            buildConfigKey = "build-config-key",
            sensorPresent = false,
        )
        try {
            assertEquals(ConvivaDiagnostics.KEY_SOURCE_BUILD_CONFIG, handle.diagnostics.keySource)
        } finally {
            handle.close()
        }
    }

    @Test
    fun `a present AAR that fails to initialize auto-disables instead of throwing`() {
        // sensorPresent = true forces the factory into the adapter construction branch; in this
        // AAR-less test runtime the proprietary classes are still absent, so the catch-all must
        // turn the NoClassDefFoundError into a diagnostic, not an exception.
        val handle = ConvivaQoe.createInternal(
            keyStore = ConvivaKeyStore { "runtime-key" },
            applicationName = "app",
            buildConfigKey = "",
            sensorPresent = true,
        )
        try {
            assertFalse(handle.diagnostics.enabled)
            assertTrue(
                "reason must name the initialization failure: " + handle.diagnostics.reason,
                handle.diagnostics.reason.contains("failed to initialize"),
            )
            assertTrue(handle.diagnostics.sensorClassesPresent)
            assertSame(NoopSink, handle.sink)
        } finally {
            handle.close()
        }
    }

    @Test
    fun `no customer key is committed and both secret-bearing paths are gitignored`() {
        assertTrue("BuildConfig key must be blank in the repository", BuildConfig.CONVIVA_CUSTOMER_KEY.isBlank())

        val portRoot = File(requiredProperty("qoe.conviva.port.root"))
        assertFalse(File(portRoot, "keystore.properties").isFile)
        assertFalse(File(portRoot, "qoe/conviva/keystore.properties").isFile)

        val moduleRoot = File(requiredProperty("qoe.conviva.module.root"))
        val moduleGitignore = File(moduleRoot, ".gitignore")
        assertTrue(moduleGitignore.isFile)
        assertTrue(moduleGitignore.readText().contains("keystore.properties"))

        val libsGitignore = File(moduleRoot, "libs/.gitignore")
        assertTrue(libsGitignore.isFile)
        assertTrue(libsGitignore.readText().contains("*.aar"))
    }

    @Test
    fun `the AAR is only picked up from the gitignored libs directory`() {
        val moduleRoot = File(requiredProperty("qoe.conviva.module.root"))
        val buildScript = File(moduleRoot, "build.gradle.kts").readText()
        assertTrue(buildScript.contains("fileTree(\"libs\") { include(\"**/*.aar\") }"))
        assertTrue(buildScript.contains("if (!convivaAarFiles.isEmpty)"))
        assertTrue(buildScript.contains("compileOnly(files(convivaStubJarFile))"))
    }

    @Test
    fun `ConvivaQoeHandle close is idempotent`() {
        val handle = ConvivaQoe.create()
        handle.close()
        handle.close()
    }

    @Test
    fun `a sensor-less factory call never throws`() {
        assertThrows(
            ClassNotFoundException::class.java,
        ) { Class.forName(ConvivaQoe.SENSOR_CLASS) }
        assertFalse(ConvivaQoe.isSensorPresent())
    }

    private fun requiredProperty(name: String): String =
        System.getProperty(name) ?: error(name + " system property missing; see build.gradle.kts")
}
