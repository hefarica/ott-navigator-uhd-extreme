package com.hfrc.ottnavigator.uhdextreme.module.lua

import java.io.File

/**
 * Where the whitelist manifest and script files come from.
 *
 * The app supplies a directory under its private files dir; tests supply a local fixture
 * directory. The repository never fetches anything: scripts are local files.
 */
interface ScriptRepository {
    /** The `index.json` text, or null when it does not exist. */
    fun manifest(): String?

    /** The bytes of [relativeFile], or null when it does not exist or escapes the root. */
    fun read(relativeFile: String): ByteArray?
}

/**
 * A [ScriptRepository] over one directory (`index.json` + scripts next to it).
 *
 * Path containment is enforced with canonical paths: a manifest entry can never read outside
 * the scripts directory, even if it is later edited by hand.
 */
class DirectoryScriptRepository(private val root: File) : ScriptRepository {

    override fun manifest(): String? {
        val file = File(root, MANIFEST_NAME)
        return if (file.isFile) file.readText() else null
    }

    override fun read(relativeFile: String): ByteArray? {
        if (relativeFile.isBlank() || relativeFile.startsWith("/") || relativeFile.contains("..")) return null
        val file = File(root, relativeFile.replace('/', File.separatorChar))
        return try {
            val canonicalRoot = root.canonicalFile
            val canonicalFile = file.canonicalFile
            if (!canonicalFile.path.startsWith(canonicalRoot.path + File.separator)) return null
            if (canonicalFile.isFile) canonicalFile.readBytes() else null
        } catch (error: java.io.IOException) {
            null
        }
    }

    companion object {
        /** The whitelist manifest file name inside the scripts directory. */
        const val MANIFEST_NAME: String = "index.json"
    }
}
