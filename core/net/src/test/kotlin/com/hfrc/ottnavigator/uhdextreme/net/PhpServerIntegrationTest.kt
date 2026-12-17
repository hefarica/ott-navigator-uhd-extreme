package com.hfrc.ottnavigator.uhdextreme.net

import java.io.File
import java.net.ServerSocket
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The contract integration test: start the real PHP built-in server with the committed synthetic
 * fixtures and prove that [XtreamClient] parses the same models the contract tests assert.
 *
 * The test is offline and serial: one `php -S 127.0.0.1:<free port> -t public` process, a fresh
 * temporary EPG cache (the repository is never written), and `XTREAM_PUBLIC_URL` pinned to the
 * actual port. It needs the PHP 8.4 CLI installed by t15; absence is a hard failure, not a silent
 * skip, because this is the contract proof for the app-facing client.
 */
class PhpServerIntegrationTest {

    @Test
    fun `client models match the PHP fixture contract`() {
        val server = ServerProcess.start()
        try {
            val client = server.client()
            val account = client.login()
            assertEquals(1, account.userInfo.auth)
            assertEquals("1828323309", account.userInfo.expDate)
            assertEquals("1", account.userInfo.maxConnections)
            assertEquals("0", account.userInfo.activeCons)
            assertEquals("1700000000", account.userInfo.createdAt)
            assertEquals(listOf("m3u8", "ts", "rtmp"), account.userInfo.allowedOutputFormats)
            assertEquals(server.port.toString(), account.serverInfo.port)
            assertTrue(account.serverInfo.timestampNow > 0L)

            val categories = client.liveCategories()
            assertEquals(3, categories.size)
            assertEquals("101", categories[0].categoryId)
            assertEquals("NL┃ NEDERLAND 4K ULTRA", categories[0].categoryName)
            assertEquals(0, categories[0].parentId)
            assertEquals("102", categories[1].categoryId)
            assertEquals("AR┃ BEIN SPORTS 8K/4K", categories[1].categoryName)

            val streams = client.liveStreams()
            assertEquals(4, streams.size)
            val npo1 = streams.first { it.streamId == 1001 }
            assertEquals("NL┃ NPO 1 4K ULTRA", npo1.name)
            assertEquals("101", npo1.categoryId)
            assertEquals(1, npo1.tvArchive)
            assertEquals(7, npo1.tvArchiveDuration)
            assertTrue(npo1.hasCatchUp)
            val filtered = client.liveStreams("101")
            assertEquals(2, filtered.size)
            assertTrue(filtered.all { it.categoryId == "101" })
            assertTrue(client.liveStreams("999").isEmpty())

            val epg = client.shortEpg(1001)
            assertEquals(2, epg.listings.size)
            assertEquals("Synthetic Morning News", epg.listings[0].title)
            assertEquals("Synthetic breakfast bulletin for contract tests.", epg.listings[0].description)
            assertEquals("2026-12-10 06:00:00", epg.listings[0].start)
            assertEquals("1796882400", epg.listings[0].startTimestamp)
            assertEquals("npo1.nl", epg.listings[0].channelId)
            assertEquals(2, client.simpleDataTable(1001, 24).listings.size)
            assertEquals(1, client.shortEpg(1001, 1).listings.size)

            assertEquals(0, (client.panelApi() as JsonValue.Arr).items.size)

            val playlist = client.playlist()
            assertEquals(9, playlist.entries.size)
            assertEquals("NL┃ NPO 1 4K ULTRA", playlist.entries[0].name)
            assertEquals("npo1.nl", playlist.entries[0].attributes["tvg-id"])
            assertEquals("NL┃ NEDERLAND 4K ULTRA", playlist.entries[0].attributes["group-title"])
            assertTrue(playlist.entries[0].url.endsWith("/live/demo/demo/1001.ts"))
            val playlistHls = client.playlist(output = "m3u8")
            assertTrue(playlistHls.entries[0].url.endsWith("/live/demo/demo/1001.m3u8"))

            val xmltv = client.xmltv()
            assertEquals(3, xmltv.channels.size)
            assertEquals("npo1.nl", xmltv.channels[0].id)
            assertEquals("NPO 1 4K ULTRA", xmltv.channels[0].displayName)
            assertEquals(4, xmltv.programmes.size)
            val first = xmltv.programmes.first { it.channelId == "npo1.nl" }
            assertEquals("Synthetic Morning News", first.title)
            assertEquals(1796882400L, first.startEpochSeconds)

            val catchUp = client.catchUpUrl(npo1, epg.listings[0])
            assertTrue(catchUp, catchUp.startsWith(server.base + "/streaming/timeshift.php?"))
            assertTrue(catchUp, catchUp.contains("stream=1001"))
            assertTrue(catchUp, catchUp.contains("start=2026-12-10%3A06-00"))
            assertTrue(catchUp, catchUp.contains("duration=7"))
            assertFalse("no URL in the model may carry an unencoded password parameter", catchUp.contains(" "))

            // The same client instance cannot leak a stale panel: a second login is a second call.
            assertEquals(1, client.login().userInfo.auth)
        } finally {
            server.close()
        }
    }

    @Test
    fun `bad credentials are the auth-0 body, not an HTTP error`() {
        val server = ServerProcess.start()
        try {
            val credentials = XtreamCredentials(server.base, "demo", "wrong")
            val client = XtreamClient(credentials, retries = 0)
            try {
                client.login()
                fail("expected auth failure")
            } catch (e: IngestException) {
                assertEquals(IngestException.AUTH_FAILED, e.code)
            }
        } finally {
            server.close()
        }
    }

    // ------------------------------------------------------------------ server lifecycle

    private class ServerProcess(
        val process: Process,
        val port: Int,
        val base: String,
        val logFile: File,
        val cacheDir: File,
    ) {
        fun client(): XtreamClient = XtreamClient(
            XtreamCredentials(base, "demo", "demo"),
            retries = 1,
            retryBackoffMs = 100,
        )

        fun close() {
            process.destroyForcibly()
            try {
                process.waitFor()
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
            }
            logFile.delete()
            cacheDir.deleteRecursively()
        }

        companion object {
            fun start(): ServerProcess {
                val repoRoot = findRepoRoot()
                val serverDir = File(repoRoot, "server")
                val publicDir = File(serverDir, "public")
                val php = findPhp()
                assertNotNull(
                    "PHP CLI (8.4) was not found; this contract test needs it (see app/port/tools/php/check_env.ps1)",
                    php,
                )
                val port = ServerSocket(0).use { it.localPort }
                val base = "http://127.0.0.1:" + port
                val logFile = Files.createTempFile("t32-php-contract-", ".log").toFile()
                val cacheDir = Files.createTempDirectory("t32-epg-cache-").toFile()
                val builder = ProcessBuilder(
                    php!!.absolutePath,
                    "-S",
                    "127.0.0.1:" + port,
                    "-t",
                    publicDir.absolutePath,
                )
                builder.directory(serverDir)
                builder.redirectErrorStream(true)
                builder.redirectOutput(logFile)
                builder.environment()["XTREAM_PUBLIC_URL"] = base
                builder.environment()["XTREAM_EPG_CACHE_DIR"] = cacheDir.absolutePath
                builder.environment()["XTREAM_EPG_CACHE_TTL"] = "0"
                val process = builder.start()
                val server = ServerProcess(process, port, base, logFile, cacheDir)

                val client = XtreamClient(XtreamCredentials(base, "demo", "demo"), retries = 0)
                val deadline = System.currentTimeMillis() + 30_000L
                var ready = false
                while (System.currentTimeMillis() < deadline) {
                    if (!process.isAlive) break
                    try {
                        client.login()
                        ready = true
                        break
                    } catch (e: IngestException) {
                        Thread.sleep(250L)
                    }
                }
                if (!ready) {
                    val log = logFile.readText().takeLast(4000)
                    server.close()
                    throw AssertionError("php built-in server did not become ready on " + base + "; log:\n" + log)
                }
                return server
            }

            /** Find the workspace root by looking upward for `server/public/player_api.php`. */
            private fun findRepoRoot(): File {
                val candidates = ArrayList<File>()
                System.getProperty("ingest.repoRoot")?.let { candidates += File(it) }
                System.getenv("UHD_REPO_ROOT")?.let { candidates += File(it) }
                var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
                var depth = 0
                while (dir != null && depth < 8) {
                    candidates += dir
                    dir = dir.parentFile
                    depth++
                }
                for (candidate in candidates) {
                    if (File(candidate, "server/public/player_api.php").isFile) return candidate
                    val portCandidate = File(candidate, "app/port")
                    if (File(portCandidate, "server/public/player_api.php").isFile) return portCandidate
                }
                throw AssertionError(
                    "could not find app/port/server/public/player_api.php from user.dir=" +
                        System.getProperty("user.dir"),
                )
            }

            /** Resolve php.exe (env, PATH, winget package, portable fallback). */
            private fun findPhp(): File? {
                System.getenv("PHP_EXE")?.let { explicit ->
                    val file = File(explicit)
                    if (file.isFile) return file
                }
                val path = System.getenv("PATH").orEmpty()
                for (entry in path.split(File.pathSeparatorChar)) {
                    if (entry.isBlank()) continue
                    val exe = File(entry, "php.exe")
                    if (exe.isFile) return exe
                    val plain = File(entry, "php")
                    if (plain.isFile) return plain
                }
                val localAppData = System.getenv("LOCALAPPDATA")
                if (localAppData != null) {
                    val wingetPackages = File(localAppData, "Microsoft/WinGet/Packages")
                    val dirs = wingetPackages.listFiles()
                    if (dirs != null) {
                        for (dir in dirs) {
                            if (!dir.name.startsWith("PHP.PHP.")) continue
                            findPhpUnder(dir)?.let { return it }
                        }
                    }
                    val portable = File(localAppData, "php84/php.exe")
                    if (portable.isFile) return portable
                }
                return null
            }

            private fun findPhpUnder(root: File): File? {
                val stack = ArrayDeque<File>()
                stack.addLast(root)
                var visited = 0
                while (stack.isNotEmpty() && visited < 500) {
                    val current = stack.removeLast()
                    visited++
                    if (current.isFile && current.name.equals("php.exe", ignoreCase = true)) return current
                    val children = current.listFiles() ?: continue
                    for (child in children) stack.addLast(child)
                }
                return null
            }
        }
    }
}
