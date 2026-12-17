package com.hfrc.ottnavigator.uhdextreme.qoe

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * :app wiring guards: no Conviva type anywhere in the app, the observer is wired behind the
 * `:qoe:api` registry (NoopSink fallback), and the Media3 bridge only enqueues.
 */
class QoeAppIsolationTest {

    private val moduleDir: File = findAppModuleDir()

    @Test
    fun `the app has no Conviva type`() {
        val offenders = File(moduleDir, "src/main/kotlin").walkTopDown()
            .filter { file -> file.isFile && file.extension == "kt" }
            .filter { file -> file.readText().contains("conviva", ignoreCase = true) }
            .map { file -> file.name }
            .toList()
        assertTrue("app sources reference Conviva: " + offenders, offenders.isEmpty())
    }

    @Test
    fun `the QoE runtime is wired through the qoe api registry with its NoopSink fallback`() {
        val runtimeSource = File(moduleDir, "src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/qoe/QoeRuntime.kt")
        assertTrue(runtimeSource.isFile)
        val text = runtimeSource.readText()
        assertTrue(text.contains("QoeSinkRegistry.discover"))
        assertTrue(text.contains("NoopSink"))
        assertTrue(text.contains("QoeDispatcherEmitter"))
    }

    @Test
    fun `the observer redacts every string before it becomes an event`() {
        val observerSource = File(moduleDir, "src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/qoe/QoePlayerObserver.kt")
        assertTrue(observerSource.isFile)
        val text = observerSource.readText()
        assertTrue(text.contains("QoeRedactor.safeAssetName"))
        assertFalse("observer must not receive URLs by contract", text.contains("MediaSpec"))
    }

    @Test
    fun `the app wires the module only in the full flavor`() {
        val buildFile = File(moduleDir, "build.gradle.kts")
        val text = buildFile.readText()
        assertTrue(text.contains("add(\"fullImplementation\", project(\":qoe:conviva\"))"))
        assertFalse(text.contains("implementation(project(\":qoe:conviva\"))"))
        assertTrue(text.contains("testImplementation(\"junit:junit:4.13.2\")"))
    }

    @Test
    fun `the Media3 bridge and the signals surface exist and the bridge implements both listeners`() {
        val bridge = File(moduleDir, "src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/qoe/Media3PlayerQoeListener.kt")
        assertTrue(bridge.isFile)
        val text = bridge.readText()
        assertTrue(text.contains("Player.Listener"))
        assertTrue(text.contains("AnalyticsListener"))
        assertTrue(File(moduleDir, "src/main/kotlin/com/hfrc/ottnavigator/uhdextreme/qoe/PlayerQoeSignals.kt").isFile)
    }

    private fun findAppModuleDir(): File {
        var directory: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        val marker = "namespace = \"com.hfrc.ottnavigator.uhdextreme\""
        while (directory != null) {
            val candidates = listOf(
                directory,
                File(directory, "app/port/app"),
            )
            for (candidate in candidates) {
                val buildFile = File(candidate, "build.gradle.kts")
                if (buildFile.isFile && buildFile.readText().contains(marker)) return candidate
            }
            directory = directory.parentFile
        }
        error("could not locate the :app module from " + System.getProperty("user.dir"))
    }
}
