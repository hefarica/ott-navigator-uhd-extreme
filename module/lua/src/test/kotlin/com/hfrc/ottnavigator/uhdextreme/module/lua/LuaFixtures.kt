package com.hfrc.ottnavigator.uhdextreme.module.lua

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Access to the local Lua fixtures; nothing here touches the network. */
object LuaFixtures {
    val scriptsRoot: File = File("src/test/resources/lua/scripts")

    fun text(name: String): String = File(scriptsRoot, name).readText()

    fun entries(): List<ScriptManifestEntry> = LuaManifest.parse(text("index.json"))

    fun repository(): ScriptRepository = DirectoryScriptRepository(scriptsRoot)

    /** Copy the fixture scripts into a fresh temp directory so a test may tamper with them. */
    fun copyToTemp(): File {
        val target = Files.createTempDirectory("uhd-lua-fixtures").toFile()
        for (file in scriptsRoot.listFiles().orEmpty()) {
            Files.copy(
                file.toPath(),
                File(target, file.name).toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
        return target
    }
}
