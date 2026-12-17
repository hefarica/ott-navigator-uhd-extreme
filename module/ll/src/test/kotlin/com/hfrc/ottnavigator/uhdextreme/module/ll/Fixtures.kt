package com.hfrc.ottnavigator.uhdextreme.module.ll

import java.io.File
import java.security.MessageDigest

/** One row of the generated `FIXTURES.sha256`: a fixture file, its size and its SHA-256. */
data class FixtureEntry(
    val sha256: String,
    val size: Long,
    val path: String,
)

/**
 * Test-side access to the generated fixtures.
 *
 * The fixtures live in `src/test/resources/fixtures` (test-only, never in the APK) and are
 * produced by `app/port/tools/fixtures/gen_ll_fixtures.py`. The manifest is the contract: the
 * tests re-hash every row and fail on a mismatch, a missing file or a missing manifest.
 */
object Fixtures {
    val root: File = File("src/test/resources/fixtures")
    private val manifestFile: File = File(root, "FIXTURES.sha256")

    /** The manifest rows, in file order. */
    fun manifest(): List<FixtureEntry> {
        require(manifestFile.isFile) { "missing fixture manifest " + manifestFile.absolutePath }
        return manifestFile.readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { line ->
                val columns = line.split("\t")
                require(columns.size == 3) { "malformed fixture manifest row: " + line }
                FixtureEntry(columns[0], columns[1].toLong(), columns[2])
            }
    }

    /** Re-hash every [entry] and return the violations found; empty means the tree matches. */
    fun verify(entries: List<FixtureEntry>): List<String> {
        val violations = mutableListOf<String>()
        for (entry in entries) {
            val file = file(entry.path)
            if (!file.isFile) {
                violations += "missing file: " + entry.path
                continue
            }
            if (file.length() != entry.size) {
                violations += "size mismatch: " + entry.path
            }
            if (sha256(file) != entry.sha256) {
                violations += "SHA-256 mismatch: " + entry.path
            }
        }
        return violations
    }

    /** The fixture [path] relative to the fixture root. */
    fun file(path: String): File = File(root, path.replace('/', File.separatorChar))

    /** The text of a fixture file. */
    fun text(path: String): String = file(path).readText()

    /** The lowercase SHA-256 hex of [file]. */
    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    /** The ISO-BMFF box type of a media file (the four bytes after the box size). */
    fun boxType(file: File): String {
        val header = ByteArray(8)
        file.inputStream().use { input ->
            val read = input.read(header)
            require(read >= 8) { "short ISO-BMFF header in " + file.name }
        }
        return String(header, 4, 4, Charsets.US_ASCII)
    }
}
