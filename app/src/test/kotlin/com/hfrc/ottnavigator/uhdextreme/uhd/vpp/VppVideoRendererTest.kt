package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy

class VppVideoRendererTest {
    private val events = mutableListOf<String>()
    private val route = VppVideoRoute { events += "remap" }

    private fun slot(name: String, role: VideoSlot): VppVideoRenderer {
        val caps = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(RendererCapabilities::class.java)) {
            _, method, _ -> error("unexpected call ${method.name}")
        }
        val delegate = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Renderer::class.java)) {
            _, method, args ->
            when (method.name) {
                "getCapabilities" -> caps
                "handleMessage" -> {
                    val payload = args!![1]
                    events += name + if (payload is List<*>) " effects=" + payload.size else " output"
                    null
                }
                else -> error("unexpected call ${method.name}")
            }
        }
        return VppVideoRenderer(delegate as Renderer, role, route)
    }

    @Test fun primeOnlyTheOptInRendererBeforeRemappingAndClearWithoutPrimingNative() {
        val slots = listOf(slot("auto", VideoSlot.AUTO), slot("native", VideoSlot.DIRECT), slot("gl", VideoSlot.EDGE))
        fun send(effects: List<*>) = slots.forEach { it.handleMessage(Renderer.MSG_SET_VIDEO_EFFECTS, effects) }
        assertFalse(route.edgeRequested)
        send(listOf(EdgeAwareDenoise()))
        assertTrue(route.edgeRequested)
        assertEquals(listOf("gl effects=1", "remap"), events)
        send(listOf(EdgeAwareDenoise()))
        send(emptyList<Any>())
        send(emptyList<Any>())
        assertFalse(route.edgeRequested)
        assertEquals(VideoSlot.DIRECT, route.requested)
        assertEquals(listOf("gl effects=1", "remap", "gl effects=1", "remap"), events)
    }

    @Test fun legacyAndInactiveOutputsStayIsolated() {
        val slots = listOf(slot("auto", VideoSlot.AUTO), slot("native", VideoSlot.DIRECT), slot("gl", VideoSlot.EDGE))
        slots.forEach { it.handleMessage(Renderer.MSG_SET_VIDEO_OUTPUT, Any()) }
        slots.forEach { it.handleMessage(Renderer.MSG_SET_VIDEO_OUTPUT_RESOLUTION, Any()) }
        slots.forEach { it.handleMessage(Renderer.MSG_SET_VIDEO_OUTPUT, null) }
        slots.forEach { it.handleMessage(Renderer.MSG_SET_VIDEO_OUTPUT_RESOLUTION, Any()) }
        slots.forEach { it.handleMessage(Renderer.MSG_SET_VIDEO_EFFECTS, listOf("legacy")) }
        slots.forEach { it.handleMessage(Renderer.MSG_SET_VIDEO_EFFECTS, emptyList<Any>()) }
        assertEquals(listOf("auto effects=1", "auto effects=0"), events)
        assertFalse(route.edgeRequested)
    }

    @Test fun shaderEvidenceHasItsOwnDeadline() {
        for (mode in listOf(VppMode.GL, VppMode.CRYSTAL)) {
            val guard = TrialGuard(mode, 10)
            assertFalse(guard.missingDraws(5009, null))
            assertTrue(guard.missingDraws(5010, 0L))
            assertTrue(guard.missingDraws(5010, null))
            assertFalse(guard.missingDraws(5010, 1L))
        }
        assertFalse(TrialGuard(VppMode.MQF, 0).missingDraws(7000, null))
    }
}
