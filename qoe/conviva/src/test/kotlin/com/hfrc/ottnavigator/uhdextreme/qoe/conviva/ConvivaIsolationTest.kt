package com.hfrc.ottnavigator.uhdextreme.qoe.conviva

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Static isolation proof:
 * - no `com.conviva.` type reference (import or qualified type) exists outside this module;
 * - inside the module, only the SDK adapter, the reflective loader string and one diagnostic KDoc
 *   may name the proprietary package; the stub tree is the compile-only API copy;
 * - `:app` **production** sources (`src/main`, plus the `debug`/`release` overlays) have no
 *   Conviva type, and the module is wired only in the full flavor;
 * - the proprietary sensor is not on this runtime classpath, so the loader guard reports absent.
 *
 * Source-set exclusion (documented on purpose): the app production scan below skips
 * `app/src/test` and `app/src/androidTest`. Test sources legitimately contain the word "Conviva"
 * in guard-test names, KDoc and assertion messages (for example t23's `QoeAppIsolationTest`),
 * which is not a reference to a proprietary class. The scan therefore (a) skips the two test
 * source sets and (b) matches only real `com.conviva.` fully-qualified type references, never the
 * bare word. The same test plants a synthetic `com.conviva.` reference and asserts the scanner
 * still reports it, so the exclusion cannot turn the production guarantee into a no-op.
 */
class ConvivaIsolationTest {

    private val moduleRoot = File(requiredProperty("qoe.conviva.module.root"))
    private val portRoot = File(requiredProperty("qoe.conviva.port.root"))

    /** A real Conviva *type* reference always has the package plus a class segment. */
    private val typeReference = "com.conviva."

    private val codeExtensions = setOf("kt", "java", "kts", "xml")
    private val productionCodeExtensions = setOf("kt", "java")

    @Test
    fun `no com conviva type reference exists outside the module`() {
        val modulePath = moduleRoot.canonicalPath
        val offenders = ArrayList<String>()

        portRoot.walkTopDown()
            .onEnter { directory -> !isInsideBuildOrCaches(directory) }
            .filter { file -> file.isFile && file.extension in codeExtensions }
            .forEach { file ->
                val canonical = file.canonicalPath
                if (canonical == modulePath || canonical.startsWith(modulePath + File.separator)) {
                    return@forEach
                }
                if (file.readText().contains(typeReference)) {
                    offenders.add(canonical.substring(portRoot.canonicalPath.length + 1))
                }
            }

        assertTrue(
            "com.conviva. type references outside the module: " + offenders,
            offenders.isEmpty(),
        )
    }

    @Test
    fun `inside the module only the adapter, the loader and one diagnostic KDoc name the package`() {
        val allowedFileNames = setOf(
            "ConvivaSdkSensorAdapter.kt",
            // Holds the FQCN string used by the reflective presence guard.
            "ConvivaQoe.kt",
            // KDoc of the diagnostics field names the FQCN it reports on.
            "ConvivaDiagnostics.kt",
        )

        val srcDir = File(moduleRoot, "src/main")
        val offenders = srcDir.walkTopDown()
            .filter { file -> file.isFile && file.extension in setOf("kt", "java") }
            .filter { file -> file.readText().contains(typeReference) }
            .filter { file -> file.name !in allowedFileNames }
            .map { file -> file.name }
            .toList()
        assertTrue("unexpected com.conviva. references: " + offenders, offenders.isEmpty())

        val stubFiles = File(moduleRoot, "stubs").walkTopDown()
            .filter { file -> file.isFile && file.extension == "java" }
            .toList()
        assertTrue("expected the compile-only stub sources", stubFiles.size >= 4)
        assertTrue(
            "all stub files must declare the com.conviva.sensor package",
            stubFiles.all { file -> file.readText().contains("package com.conviva.sensor;") },
        )
        // The stub tree is not a source set of the module: only build.gradle.kts compiles it.
        assertFalse(File(moduleRoot, "src/main/java").isDirectory)
    }

    @Test
    fun `the app production sources have no Conviva type and the module is wired only in the full flavor`() {
        val appDir = File(portRoot, "app")
        assertTrue(appDir.isDirectory)

        // Production only: src/test and src/androidTest are excluded, and only real
        // `com.conviva.` type references count. The bare word "Conviva" in a guard test's name
        // or KDoc is not a reference and must not fail this check.
        assertEquals(
            "app production sources contain com.conviva. type references",
            emptyList<String>(),
            productionConvivaTypeOffenders(appDir),
        )

        // The scanner must not be a no-op: it detects a planted real reference in a production
        // source and ignores (a) prose that only mentions the word "Conviva", (b) a reference
        // under src/test, and (c) a reference under src/androidTest.
        val plantedRoot = Files.createTempDirectory("conviva-scan-").toFile()
        try {
            writeSource(File(plantedRoot, "src/main/kotlin/Planted.kt"), "import com.conviva.sensor.ConvivaSensor\n")
            writeSource(File(plantedRoot, "src/main/kotlin/Docs.kt"), "// Talks about Conviva in prose only.\nval answer = 42\n")
            writeSource(File(plantedRoot, "src/test/kotlin/TestOnly.kt"), "import com.conviva.sensor.ConvivaSensor\n")
            writeSource(File(plantedRoot, "src/androidTest/kotlin/AndroidTestOnly.kt"), "import com.conviva.sensor.ConvivaSensor\n")

            assertEquals(
                "the scanner must flag exactly the planted production reference",
                listOf("src/main/kotlin/Planted.kt"),
                productionConvivaTypeOffenders(plantedRoot),
            )
        } finally {
            plantedRoot.deleteRecursively()
        }

        val appBuild = File(appDir, "build.gradle.kts").readText()
        assertTrue(
            "the module must be wired as fullImplementation",
            appBuild.contains("add(\"fullImplementation\", project(\":qoe:conviva\"))"),
        )
        assertFalse(
            "the module must not be wired into the base flavor",
            appBuild.contains("implementation(project(\":qoe:conviva\"))"),
        )
    }

    @Test
    fun `the proprietary sensor is absent from this runtime and the loader reports it`() {
        assertFalse(ConvivaQoe.isSensorPresent())
    }

    @Test
    fun `the module has no project dependency other than the QoE API`() {
        val buildScript = File(moduleRoot, "build.gradle.kts").readText()
        val projectDependencies = Regex("project\\(\"(:[^\"]+)\"\\)")
            .findAll(buildScript)
            .map { match -> match.groupValues[1] }
            .toSet()
        assertTrue(
            "unexpected project dependencies: " + projectDependencies,
            projectDependencies == setOf(":qoe:api"),
        )
    }

    /**
     * Production source files under [appRoot] that contain a real proprietary type reference.
     *
     * Test source sets (`src/test`, `src/androidTest`) are intentionally skipped: they contain
     * guard-test names and prose about Conviva, not type references. Only `com.conviva.` (the
     * fully-qualified prefix) is matched, so a bare word "Conviva" never counts.
     */
    private fun productionConvivaTypeOffenders(appRoot: File): List<String> =
        appRoot.walkTopDown()
            .onEnter { directory -> !isInsideBuildOrCaches(directory) }
            .filter { file -> file.isFile && file.extension in productionCodeExtensions }
            .filterNot { file -> isInsideTestSourceSet(file) }
            .filter { file -> file.readText().contains(typeReference) }
            .map { file -> file.relativeTo(appRoot).invariantSeparatorsPath }
            .sorted()
            .toList()

    private fun isInsideTestSourceSet(file: File): Boolean {
        val path = file.invariantSeparatorsPath
        return path.contains("/src/test/") || path.contains("/src/androidTest/")
    }

    private fun writeSource(file: File, content: String) {
        file.parentFile?.mkdirs()
        file.writeText(content)
    }

    private fun isInsideBuildOrCaches(directory: File): Boolean {
        val name = directory.name
        return name == "build" || name == ".gradle" || name == ".kotlin" || name == ".tools"
    }

    private fun requiredProperty(name: String): String =
        System.getProperty(name) ?: error(name + " system property missing; see build.gradle.kts")
}
