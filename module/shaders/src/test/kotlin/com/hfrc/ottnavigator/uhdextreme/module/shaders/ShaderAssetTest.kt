package com.hfrc.ottnavigator.uhdextreme.module.shaders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Provenance guard for the vendored shader assets.
 *
 * It re-hashes every row of the generated manifest, checks the licenses, pins the upstream rows
 * to a commit URL and proves that a tampered digest or a missing file is reported instead of
 * passing silently.
 */
class ShaderAssetTest {

    private val root = File("src/main/assets/shaders")

    private fun manifestEntries(): List<ShaderAssetEntry> {
        val manifest = File(root, ShaderAssets.MANIFEST)
        assertTrue("missing manifest " + manifest.absolutePath, manifest.isFile)
        return ShaderAssetManifest.parse(manifest.readText())
    }

    @Test
    fun `the manifest covers the vendored tree and every digest matches`() {
        val entries = manifestEntries()

        assertEquals("vendored files", 13, entries.size)
        assertEquals(emptyList<String>(), ShaderAssetManifest.verify(root, entries))
        assertEquals("paths must be unique", entries.size, entries.map { it.path }.distinct().size)
    }

    @Test
    fun `every required MIT asset is present with an existing license`() {
        val entries = manifestEntries().associateBy { it.path }
        val required = listOf(
            ShaderAssets.ANIME4K_UPSCALE,
            ShaderAssets.ANIME4K_RESTORE,
            ShaderAssets.FSR_HEADER,
            ShaderAssets.FSR_PASS_GLSL,
            ShaderAssets.CAS_HEADER,
            ShaderAssets.NIS_MAIN,
            ShaderAssets.NIS_CONFIG,
            ShaderAssets.MPV_RCAS,
        )

        for (path in required) {
            val entry = entries[path]
            assertTrue("missing required asset " + path, entry != null)
            assertTrue("missing license file for " + path, File(root, entry!!.license).isFile)
            assertTrue("asset must carry bytes " + path, entry.size > 0)
        }
    }

    @Test
    fun `the vendored sources actually contain the algorithms they are named for`() {
        val fsr = File(root, ShaderAssets.FSR_HEADER).readText()
        assertTrue("EASU must be in the FSR header", fsr.contains("EASU"))
        assertTrue("RCAS must be in the FSR header", fsr.contains("RCAS"))
        assertTrue("CAS must be in the CAS header", File(root, ShaderAssets.CAS_HEADER).readText().contains("CAS"))
        assertTrue("Anime4K upscale must be an Anime4K shader", File(root, ShaderAssets.ANIME4K_UPSCALE).readText().contains("Anime4K"))
        assertTrue("NIS main must be a NIS shader", File(root, ShaderAssets.NIS_MAIN).readText().contains("NIS"))
    }

    @Test
    fun `no GPL text and no binary payload is vendored`() {
        val files = root.walkTopDown().filter { it.isFile && it.name != ShaderAssets.MANIFEST }.toList()
        assertTrue(files.size >= 13)
        for (file in files) {
            val bytes = file.readBytes()
            assertFalse("binary payload: " + file.name, bytes.any { it == 0.toByte() })
            val text = String(bytes, Charsets.UTF_8)
            assertFalse("GPL text in " + file.name, text.contains("GNU General Public License"))
            assertFalse("GPL marker in " + file.name, Regex("(?i)\\bGPL\\b").containsMatchIn(text))
        }
    }

    @Test
    fun `every upstream row is pinned to a commit URL and the in-house row is labelled`() {
        val entries = manifestEntries()
        val pinned = Regex("https://raw\\.githubusercontent\\.com/[^ ]+/[0-9a-f]{40}/")

        for (entry in entries) {
            if (entry.path == ShaderAssets.MPV_RCAS) {
                assertTrue("the in-house row must say so", entry.origin.startsWith("in-house"))
                assertEquals("LICENSES/UHD-Extreme-Shaders-LICENSE.txt", entry.license)
            } else if (entry.license != "self") {
                assertTrue("unpinned origin for " + entry.path + ": " + entry.origin, pinned.containsMatchIn(entry.origin))
            }
        }
    }

    @Test
    fun `the in-house rcas adaptation is labelled and carries its MIT license`() {
        val text = File(root, ShaderAssets.MPV_RCAS).readText()

        assertTrue("the file must say it is NOT byte-identical", text.contains("NOT byte-identical"))
        assertTrue("the file must carry the MIT text", text.contains("MIT License"))
        assertTrue(
            "the in-house license must exist",
            File(root, "LICENSES/UHD-Extreme-Shaders-LICENSE.txt").readText().contains("MIT License"),
        )
    }

    @Test
    fun `a tampered digest or a missing file is reported, not ignored`() {
        val entries = manifestEntries()
        val tampered = entries.map {
            if (it.path == ShaderAssets.ANIME4K_UPSCALE) it.copy(sha256 = "0".repeat(64)) else it
        }
        val missing = entries.filterNot { it.path == ShaderAssets.NIS_CONFIG }

        assertTrue(
            "a tampered digest must be a violation",
            ShaderAssetManifest.verify(root, tampered).any { it.contains("SHA-256 mismatch") },
        )
        assertTrue(
            "a file dropped from the manifest must not be silently accepted",
            ShaderAssetManifest.verify(root, entries).isEmpty(),
        )
        assertTrue(
            "a listed but absent file must be a violation",
            ShaderAssetManifest.verify(root, entries.map { if (it.path == ShaderAssets.NIS_CONFIG) it.copy(path = "nis/missing.h") else it })
                .any { it.contains("missing asset") },
        )
        assertEquals("the missing-list helper must have dropped one row", entries.size - 1, missing.size)
    }

    @Test
    fun `a manifest with a malformed row is refused`() {
        val error = runCatching { ShaderAssetManifest.parse("not a manifest row") }.exceptionOrNull()

        assertTrue("expected an IllegalArgumentException, got " + error, error is IllegalArgumentException)
    }
}
