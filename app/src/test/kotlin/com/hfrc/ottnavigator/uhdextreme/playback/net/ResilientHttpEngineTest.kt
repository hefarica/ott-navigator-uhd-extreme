package com.hfrc.ottnavigator.uhdextreme.playback.net

import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/**
 * Resilient engine tests against a real loopback HTTP server.
 *
 * The tiny server below is a plain [ServerSocket] implementation instead of
 * `com.sun.net.httpserver`: the Android unit-test compiler resolves against `android.jar`, where
 * that JDK module is not available. This keeps the test real (actual sockets, statuses, headers,
 * timeouts) and portable in the Android test source set.
 *
 * Production timings are Mechanics-derived; the tests inject small delays so the suite stays fast.
 */
class ResilientHttpEngineTest {

    private lateinit var server: MiniHttpServer
    private var base: String = ""
    private val counters = ConcurrentHashMap<String, AtomicInteger>()
    private val authSeen = ConcurrentHashMap<String, String>()
    private val liveHandlers = AtomicInteger(0)
    private val maxLiveHandlers = AtomicInteger(0)

    @Before
    fun startServer() {
        server = MiniHttpServer { request ->
            when (request.path) {
                "/ok" -> {
                    request.headers["authorization"]?.let { authSeen["ok"] = it }
                    Response(200, "helloworld")
                }
                "/auth401" -> {
                    val auth = request.headers["authorization"].orEmpty()
                    authSeen["auth401"] = auth
                    counters.computeIfAbsent("auth401") { AtomicInteger() }.incrementAndGet()
                    when (auth) {
                        "Bearer old" -> Response(401, "")
                        "Bearer new" -> Response(200, "secured")
                        else -> Response(401, "")
                    }
                }
                "/forbidden" -> {
                    counters.computeIfAbsent("forbidden") { AtomicInteger() }.incrementAndGet()
                    Response(403, "")
                }
                "/notfound" -> {
                    counters.computeIfAbsent("notfound") { AtomicInteger() }.incrementAndGet()
                    Response(404, "")
                }
                "/client418" -> {
                    counters.computeIfAbsent("client418") { AtomicInteger() }.incrementAndGet()
                    Response(418, "")
                }
                "/always503" -> Response(503, "")
                "/flaky" -> {
                    val count = counters.computeIfAbsent("flaky") { AtomicInteger() }.incrementAndGet()
                    if (count < 3) Response(503, "") else Response(200, "ok")
                }
                "/slow-once" -> {
                    val count = counters.computeIfAbsent("slow-once") { AtomicInteger() }.incrementAndGet()
                    if (count == 1) {
                        try {
                            Thread.sleep(500L)
                        } catch (ignored: InterruptedException) {
                            // The client will have timed out; the response write below may fail.
                        }
                    }
                    Response(200, if (count == 1) "slow" else "fast")
                }
                "/tracked" -> {
                    val live = liveHandlers.incrementAndGet()
                    maxLiveHandlers.updateAndGet { previous -> maxOf(previous, live) }
                    try {
                        Thread.sleep(150L)
                        Response(200, "tracked")
                    } finally {
                        liveHandlers.decrementAndGet()
                    }
                }
                "/range" -> {
                    val body = "helloworld"
                    val range = request.headers["range"]
                    val match = range?.let { Regex("^bytes=(\\d+)-").find(it) }
                    if (match == null) {
                        Response(200, body)
                    } else {
                        val start = match.groupValues[1].toInt()
                        Response(
                            206,
                            body.substring(start),
                            mapOf("Content-Range" to ("bytes " + start + "-" + (body.length - 1) + "/" + body.length)),
                        )
                    }
                }
                else -> Response(404, "")
            }
        }
        base = "http://127.0.0.1:" + server.port
    }

    @After
    fun stopServer() {
        server.close()
    }

    @Test
    fun `successful response is returned with its length`() {
        val engine = engine()
        val connection = engine.open(base + "/ok", 0L, -1L)
        try {
            assertEquals(10L, connection.length)
            assertEquals("helloworld", readAll(connection))
        } finally {
            connection.close()
        }
    }

    @Test
    fun `401 refreshes the token once and retries with the new header`() {
        var token = "old"
        var refreshes = 0
        val hooks = UrlResilienceHooks(
            onForbidden = ForbiddenUrlResolver { url, _ ->
                refreshes++
                token = "new"
                url
            },
        )
        val connection = engine(
            hooks = hooks,
            headersProvider = { mapOf("Authorization" to "Bearer " + token) },
        ).open(base + "/auth401", 0L, -1L)
        try {
            assertEquals("secured", readAll(connection))
        } finally {
            connection.close()
        }
        assertEquals(1, refreshes)
        assertEquals(2, counters["auth401"]!!.get())
        assertEquals("Bearer new", authSeen["auth401"])
    }

    @Test
    fun `401 without a hook fails explicitly`() {
        expectKind(HttpFailureKind.UNAUTHORIZED) {
            engine(
                headersProvider = { mapOf("Authorization" to "Bearer old") },
            ).open(base + "/auth401", 0L, -1L)
        }
    }

    @Test
    fun `configured headers are applied to every request`() {
        val engine = engine(
            headersProvider = {
                mapOf("Authorization" to "Bearer static", "Referer" to "https://example.invalid")
            },
        )
        for (index in 0 until 2) {
            val connection = engine.open(base + "/ok", 0L, -1L)
            try {
                assertEquals("helloworld", readAll(connection))
            } finally {
                connection.close()
            }
        }
        assertEquals("Bearer static", authSeen["ok"])
    }

    @Test
    fun `403 rotates the URL through the injectable hook`() {
        var attempts = 0
        val hooks = UrlResilienceHooks(
            onForbidden = ForbiddenUrlResolver { _, _ ->
                attempts++
                base + "/ok"
            },
        )
        val connection = engine(hooks = hooks).open(base + "/forbidden", 0L, -1L)
        try {
            assertEquals("helloworld", readAll(connection))
        } finally {
            connection.close()
        }
        assertEquals(1, attempts)
        assertEquals(1, counters["forbidden"]!!.get())
    }

    @Test
    fun `403 without a hook fails explicitly`() {
        expectKind(HttpFailureKind.FORBIDDEN) {
            engine().open(base + "/forbidden", 0L, -1L)
        }
    }

    @Test
    fun `404 re-resolves through the injectable hook`() {
        var attempts = 0
        val hooks = UrlResilienceHooks(
            onNotFound = NotFoundUrlResolver { _, _ ->
                attempts++
                base + "/ok"
            },
        )
        val connection = engine(hooks = hooks).open(base + "/notfound", 0L, -1L)
        try {
            assertEquals("helloworld", readAll(connection))
        } finally {
            connection.close()
        }
        assertEquals(1, attempts)
    }

    @Test
    fun `404 without a hook fails explicitly`() {
        expectKind(HttpFailureKind.NOT_FOUND) {
            engine().open(base + "/notfound", 0L, -1L)
        }
    }

    @Test
    fun `5xx is retried with the policy and then succeeds`() {
        val engine = engine(policy = HttpRetryPolicy(maxRetries = 2, baseDelayMs = 10L, random = Random(1)))
        val connection = engine.open(base + "/flaky", 0L, -1L)
        try {
            assertEquals("ok", readAll(connection))
        } finally {
            connection.close()
        }
        assertEquals(3, counters["flaky"]!!.get())
    }

    @Test
    fun `other 4xx is not retried`() {
        expectKind(HttpFailureKind.CLIENT_ERROR) {
            engine().open(base + "/client418", 0L, -1L)
        }
        assertEquals(1, counters["client418"]!!.get())
    }

    @Test
    fun `timeout is retried and the retry succeeds`() {
        val engine = engine(
            policy = HttpRetryPolicy(maxRetries = 1, baseDelayMs = 10L, random = Random(2)),
            readTimeoutMs = 120,
        )
        val connection = engine.open(base + "/slow-once", 0L, -1L)
        try {
            assertEquals("fast", readAll(connection))
        } finally {
            connection.close()
        }
        assertTrue(counters["slow-once"]!!.get() >= 2)
    }

    @Test
    fun `cancel interrupts a backoff sleep and stops retrying`() {
        val engine = engine(
            policy = HttpRetryPolicy(maxRetries = 3, baseDelayMs = 5000L, random = Random(3)),
        )
        val failure = arrayOfNulls<Throwable>(1)
        val done = CountDownLatch(1)
        val startedAt = System.nanoTime()
        val thread = Thread {
            try {
                engine.open(base + "/always503", 0L, -1L)
            } catch (t: Throwable) {
                failure[0] = t
            } finally {
                done.countDown()
            }
        }
        thread.start()
        Thread.sleep(150L)
        engine.cancel()
        assertTrue("open did not return after cancel", done.await(3, TimeUnit.SECONDS))
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
        assertTrue("cancel must not wait for the whole backoff (was " + elapsedMs + " ms)", elapsedMs < 2500L)
        val error = failure[0]
        assertTrue("expected a ResilientHttpException", error is ResilientHttpException)
        assertEquals(HttpFailureKind.UNEXPECTED, (error as ResilientHttpException).failure.kind)
    }

    @Test
    fun `single connection limiter keeps one live HTTP handler`() {
        val limiter = SingleConnectionLimiter(1)
        val results = arrayOfNulls<String>(2)
        val failures = arrayOfNulls<Throwable>(2)
        val done = CountDownLatch(2)
        for (index in 0 until 2) {
            Thread {
                try {
                    val engine = engine(limiter = limiter)
                    val connection = engine.open(base + "/tracked", 0L, -1L)
                    try {
                        results[index] = readAll(connection)
                    } finally {
                        connection.close()
                    }
                } catch (t: Throwable) {
                    failures[index] = t
                } finally {
                    done.countDown()
                }
            }.start()
        }
        assertTrue(done.await(5, TimeUnit.SECONDS))
        failures.forEach { error -> if (error != null) throw AssertionError(error) }
        assertEquals("tracked", results[0])
        assertEquals("tracked", results[1])
        assertEquals("max_connections=1 means one live request", 1, maxLiveHandlers.get())
    }

    @Test
    fun `range request starts at the requested position`() {
        val connection = engine().open(base + "/range", 5L, -1L)
        try {
            assertEquals(5L, connection.length)
            assertEquals("world", readAll(connection))
        } finally {
            connection.close()
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun engine(
        policy: HttpRetryPolicy = HttpRetryPolicy(maxRetries = 2, baseDelayMs = 10L, random = Random(1)),
        hooks: UrlResilienceHooks = UrlResilienceHooks.NONE,
        limiter: SingleConnectionLimiter? = null,
        readTimeoutMs: Int = 2000,
        headersProvider: () -> Map<String, String> = { emptyMap() },
    ): ResilientHttpEngine = ResilientHttpEngine(
        opener = UrlConnectionHttpOpener(),
        policy = policy,
        hooks = hooks,
        limiter = limiter,
        connectTimeoutMs = 1000,
        readTimeoutMs = readTimeoutMs,
        headersProvider = headersProvider,
    )

    private fun readAll(connection: ResilientHttpConnection): String {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val read = connection.read(buffer, 0, buffer.size)
            if (read < 0) break
            output.write(buffer, 0, read)
        }
        return output.toString("UTF-8")
    }

    private fun expectKind(kind: HttpFailureKind, block: () -> Unit) {
        try {
            block()
            fail("expected ResilientHttpException " + kind)
        } catch (e: ResilientHttpException) {
            assertEquals(kind, e.failure.kind)
        }
    }

    // ------------------------------------------------------------------ minimal HTTP server

    private data class Request(val path: String, val headers: Map<String, String>)

    private data class Response(
        val status: Int,
        val body: String,
        val headers: Map<String, String> = emptyMap(),
    )

    private class MiniHttpServer(private val route: (Request) -> Response) {
        private val serverSocket: ServerSocket =
            ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        private val running = AtomicInteger(1)

        val port: Int = serverSocket.localPort

        private val acceptThread: Thread = Thread {
            while (running.get() == 1) {
                try {
                    val socket = serverSocket.accept()
                    Thread { handle(socket) }.apply { isDaemon = true }.start()
                } catch (e: IOException) {
                    if (running.get() == 0) return@Thread
                }
            }
        }.apply {
            isDaemon = true
            start()
        }

        private fun handle(socket: Socket) {
            socket.use { client ->
                try {
                    val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.ISO_8859_1))
                    val requestLine = reader.readLine() ?: return
                    val parts = requestLine.split(' ')
                    if (parts.size < 2) return
                    val headers = LinkedHashMap<String, String>()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        val colon = line.indexOf(':')
                        if (colon > 0) {
                            headers[line.substring(0, colon).trim().lowercase()] =
                                line.substring(colon + 1).trim()
                        }
                    }
                    val response = try {
                        route(Request(parts[1].substringBefore('?'), headers))
                    } catch (e: IOException) {
                        return
                    } catch (e: Throwable) {
                        Response(500, "")
                    }
                    val bytes = response.body.toByteArray(Charsets.UTF_8)
                    val output = client.getOutputStream()
                    val statusText = if (response.status == 200) "OK" else "STATUS"
                    val head = StringBuilder()
                    head.append("HTTP/1.1 ").append(response.status).append(' ').append(statusText).append("\r\n")
                    head.append("Content-Length: ").append(bytes.size).append("\r\n")
                    head.append("Connection: close\r\n")
                    for ((name, value) in response.headers) {
                        head.append(name).append(": ").append(value).append("\r\n")
                    }
                    head.append("\r\n")
                    output.write(head.toString().toByteArray(Charsets.ISO_8859_1))
                    output.write(bytes)
                    output.flush()
                } catch (ignored: IOException) {
                    // The client may have timed out or closed the range after the headers.
                }
            }
        }

        fun close() {
            running.set(0)
            try {
                serverSocket.close()
            } catch (ignored: IOException) {
                // Closing the listener is best effort.
            }
            acceptThread.interrupt()
        }
    }
}
