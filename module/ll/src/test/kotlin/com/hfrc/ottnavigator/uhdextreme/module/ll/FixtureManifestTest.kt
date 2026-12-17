package com.hfrc.ottnavigator.uhdextreme.module.ll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Provenance guard for the generated fixtures: the SHA-256 manifest is the contract, and a
 * tampered digest or a missing file is reported instead of passing silently.
 */
class FixtureManifestTest {

    @Test
    fun `the manifest covers all three sets and every digest matches`() {
        val entries = Fixtures.manifest()

        assertTrue("the fixture set is suspiciously small: " + entries.size, entries.size >= 40)
        assertEquals("paths must be unique", entries.size, entries.map { it.path }.distinct().size)
        assertEquals(emptyList<String>(), Fixtures.verify(entries))
        assertTrue(entries.any { it.path.startsWith("hls_fmp4/") })
        assertTrue(entries.any { it.path.startsWith("dash/") })
        assertTrue(entries.any { it.path.startsWith("ll_short/") })
        assertTrue(entries.any { it.path.endsWith(".m3u8") })
        assertTrue(entries.any { it.path.endsWith(".mpd") })
    }

    @Test
    fun `the metadata records the ffmpeg version, the regeneration command and the LL caveat`() {
        val metadata = Fixtures.text("FIXTURES.txt")

        assertTrue("the exact ffmpeg version must be recorded", metadata.contains("ffmpeg version 8.0.1"))
        assertTrue("the regeneration command must be recorded", metadata.contains("gen_ll_fixtures.py"))
        assertTrue(
            "the short-segment approximation must be labelled as NOT LL-HLS/LL-DASH",
            metadata.contains("NOT LL-HLS/LL-DASH"),
        )
        assertTrue("the fixtures must be declared local/own-origin", metadata.contains("local/own-origin"))
    }

    @Test
    fun `no fixture references a remote origin`() {
        val manifests = Fixtures.root.walkTopDown()
            .filter { it.isFile && (it.name.endsWith(".m3u8") || it.name.endsWith(".mpd")) }
            .toList()
        assertTrue("expected generated playlists/MPDs", manifests.isNotEmpty())
        val offenders = mutableListOf<String>()

        for (file in manifests) {
            val text = file.readText()
            if (file.name.endsWith(".m3u8")) {
                for (line in text.lineSequence().map { it.trim() }) {
                    if (line.isEmpty() || line.startsWith("#")) continue
                    if (line.contains("://")) offenders += file.name + " -> segment " + line
                }
                for (match in Regex("URI=\"([^\"]+)\"").findAll(text)) {
                    if (match.groupValues[1].contains("://")) {
                        offenders += file.name + " -> map " + match.groupValues[1]
                    }
                }
            } else {
                for (attribute in listOf("media", "initialization")) {
                    for (match in Regex(attribute + "=\"([^\"]+)\"").findAll(text)) {
                        if (match.groupValues[1].contains("://")) {
                            offenders += file.name + " -> " + match.groupValues[1]
                        }
                    }
                }
                if (text.contains("<BaseURL>http")) offenders += file.name + " -> absolute BaseURL"
            }
        }

        assertEquals("fixtures must be local/own-origin only", emptyList<String>(), offenders)
    }

    @Test
    fun `a tampered digest or a missing file is reported`() {
        val entries = Fixtures.manifest()
        val tampered = entries.map {
            if (it.path.endsWith(".m4s")) it.copy(sha256 = "0".repeat(64)) else it
        }
        val displaced = entries.map {
            if (it.path == "dash/manifest.mpd") it.copy(path = "dash/not-there.mpd") else it
        }

        assertTrue(
            "a tampered digest must be a violation",
            Fixtures.verify(tampered).any { it.contains("SHA-256 mismatch") },
        )
        assertTrue(
            "a listed but absent file must be a violation",
            Fixtures.verify(displaced).any { it.contains("missing file") },
        )
    }
}
