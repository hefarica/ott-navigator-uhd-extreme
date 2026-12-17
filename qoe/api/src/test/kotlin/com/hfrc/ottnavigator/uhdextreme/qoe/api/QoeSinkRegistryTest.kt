package com.hfrc.ottnavigator.uhdextreme.qoe.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URL
import java.util.Enumeration

/** Registry discovery, NoopSink fallback and per-sink isolation. */
class QoeSinkRegistryTest {

    private val meta = ContentMeta("BBC One HD", true, 0L, "hls", "none")

    @Test
    fun `ServiceLoader discovery finds the registered provider`() {
        val registry = QoeSinkRegistry.discover(FakeRegisteredSink::class.java.classLoader)

        assertFalse(registry.isFallback)
        assertEquals(1, registry.discoveredCount)
        assertEquals(
            listOf(FakeRegisteredSink::class.java.name),
            registry.discoveredSinkClasses,
        )
        assertEquals(1, registry.sinks.size)
    }

    @Test
    fun `no provider falls back to the NoopSink`() {
        val registry = QoeSinkRegistry.discover(ClassLoader.getPlatformClassLoader())

        assertTrue(registry.isFallback)
        assertEquals(0, registry.discoveredCount)
        assertSame(NoopSink, registry.sinks.single())
    }

    @Test
    fun `an empty explicit registry falls back to the NoopSink`() {
        assertSame(NoopSink, QoeSinkRegistry.of(emptyList()).sinks.single())
        assertSame(NoopSink, QoeSinkRegistry.of().sinks.single())
        assertSame(NoopSink, QoeSinkRegistry.empty().sinks.single())
    }

    @Test
    fun `a throwing sink is isolated and the next sink still receives the event`() {
        val good = FakeSink()
        val registry = QoeSinkRegistry.of(ThrowingSink(), good)

        // Fan out over the public isolated list: nothing may escape.
        registry.sinks.forEach { sink -> sink.onSessionStart("session-1", meta) }

        assertEquals(listOf<QoeEvent>(QoeEvent.SessionStart("session-1", meta)), good.events)
        val isolated = registry.sinks.first() as IsolatedQoeSink
        assertEquals(1L, isolated.failures)
    }

    @Test
    fun `a broken classpath during discovery falls back instead of throwing`() {
        val brokenLoader = object : ClassLoader() {
            override fun getResource(name: String): URL =
                throw IllegalStateException("simulated broken classpath")

            override fun getResources(name: String): Enumeration<URL> =
                throw IllegalStateException("simulated broken classpath")
        }

        val registry = QoeSinkRegistry.discover(brokenLoader)

        assertTrue(registry.isFallback)
        assertSame(NoopSink, registry.sinks.single())
    }
}
