package com.hfrc.ottnavigator.uhdextreme.module.lua

/**
 * The permissions a whitelisted script declared in `scripts/index.json`.
 *
 * Both default to false: a script gets nothing it did not declare. The names are stable and are
 * also the strings the generated Lua prelude uses.
 *
 * @property network may the script issue network commands (`loadfile` with a URL, `http`).
 * @property disk may the script spawn local commands or write files outside the scripts dir.
 */
data class ScriptPermissions(
    val network: Boolean = false,
    val disk: Boolean = false,
) {
    /** Whether [permission] was granted. */
    fun grants(permission: PermissionRequirement): Boolean = when (permission) {
        PermissionRequirement.NETWORK -> network
        PermissionRequirement.DISK -> disk
    }

    companion object {
        /** No permissions at all: the default for an undeclared script. */
        val NONE: ScriptPermissions = ScriptPermissions()
    }
}

/** One script entry of the whitelist manifest. */
data class ScriptManifestEntry(
    /** Stable script id, unique in the manifest. */
    val id: String,
    /** File name relative to the scripts directory; never absolute, never escaping it. */
    val file: String,
    /** Lowercase SHA-256 of the exact script bytes. */
    val sha256: String,
    /** The permissions the script declared. */
    val permissions: ScriptPermissions,
)

/**
 * Parser/validator for `scripts/index.json`.
 *
 * Schema:
 * ```
 * {
 *   "schema": 1,
 *   "scripts": [
 *     {"id": "safe", "file": "safe.lua", "sha256": "<64 hex>",
 *      "permissions": {"network": false, "disk": false}}
 *   ]
 * }
 * ```
 * Validation fails closed: a missing id/file/hash, a non-hex hash, an unsafe file path (absolute
 * or containing `..`), a duplicate id or malformed JSON refuses the whole manifest.
 */
object LuaManifest {
    private val SHA256 = Regex("[0-9a-f]{64}")

    /** Parse and validate [text]; throws [IllegalArgumentException] on any violation. */
    fun parse(text: String): List<ScriptManifestEntry> {
        val root = JsonMini.parse(text).asObject()
            ?: throw IllegalArgumentException("index.json must be a JSON object")
        val scripts = root["scripts"]?.asArray()
            ?: throw IllegalArgumentException("index.json has no 'scripts' array")
        val entries = mutableListOf<ScriptManifestEntry>()
        val seen = mutableSetOf<String>()
        for (item in scripts) {
            val fields = item.asObject()
                ?: throw IllegalArgumentException("a script entry is not an object")
            val id = fields["id"]?.asString()?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("a script entry has no id")
            require(seen.add(id)) { "duplicate script id '$id'" }
            val file = fields["file"]?.asString()?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("script '$id' has no file")
            require(!file.startsWith("/") && !file.contains("..") && !file.contains("\\")) {
                "script '$id' has an unsafe file path '$file'"
            }
            val sha = fields["sha256"]?.asString()?.lowercase()
                ?.takeIf { SHA256.matches(it) }
                ?: throw IllegalArgumentException("script '$id' has no valid sha256")
            val permissions = fields["permissions"]?.asObject().orEmpty()
            entries += ScriptManifestEntry(
                id = id,
                file = file,
                sha256 = sha,
                permissions = ScriptPermissions(
                    network = permissions["network"]?.asBool() ?: false,
                    disk = permissions["disk"]?.asBool() ?: false,
                ),
            )
        }
        return entries
    }
}
