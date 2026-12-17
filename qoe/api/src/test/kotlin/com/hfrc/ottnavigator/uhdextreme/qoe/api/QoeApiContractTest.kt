package com.hfrc.ottnavigator.uhdextreme.qoe.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Contract guard: the SDK-free QoeSink surface, the five-field ContentMeta, and the proof that
 * this module has no Android/SDK dependency.
 */
class QoeApiContractTest {

    @Test
    fun `QoeSink declares exactly the ten prompt callbacks with SDK-free parameter types`() {
        assertTrue("QoeSink must be an interface", QoeSink::class.java.isInterface)

        val expected = linkedMapOf<String, List<Class<*>>>(
            "onSessionStart" to listOf(String::class.java, ContentMeta::class.java),
            "onPlaybackStart" to listOf(String::class.java, INT),
            "onVariantChanged" to listOf(String::class.java, INT, String::class.java),
            "onBufferLevel" to listOf(LONG),
            "onRebufferStart" to emptyList(),
            "onRebufferEnd" to listOf(LONG),
            "onDroppedFrames" to listOf(LONG),
            "onError" to listOf(String::class.java, String::class.java, BOOLEAN),
            "onSeek" to listOf(LONG, LONG),
            "onSessionEnd" to listOf(String::class.java, LONG),
        )

        val actual = QoeSink::class.java.declaredMethods.associate { method ->
            method.name to method.parameterTypes.toList()
        }

        assertEquals(expected, actual)
        assertTrue(
            "every callback must return void",
            QoeSink::class.java.declaredMethods.all { it.returnType == Void.TYPE },
        )
    }

    @Test
    fun `ContentMeta carries only the five permitted metadata fields`() {
        val fields = ContentMeta::class.java.declaredFields.filterNot { it.isSynthetic }
        assertEquals(5, fields.size)
        assertEquals(
            setOf("assetName", "isLive", "durationMs", "streamType", "drmType"),
            fields.map { it.name }.toSet(),
        )
        val types = fields.associate { it.name to it.type }
        assertEquals(String::class.java, types["assetName"])
        assertEquals(BOOLEAN, types["isLive"])
        assertEquals(LONG, types["durationMs"])
        assertEquals(String::class.java, types["streamType"])
        assertEquals(String::class.java, types["drmType"])
    }

    @Test
    fun `QoeEvent mirrors exactly the ten callbacks`() {
        val eventTypes = listOf(
            QoeEvent.SessionStart::class.java,
            QoeEvent.PlaybackStart::class.java,
            QoeEvent.VariantChanged::class.java,
            QoeEvent.BufferLevel::class.java,
            QoeEvent.RebufferStart::class.java,
            QoeEvent.RebufferEnd::class.java,
            QoeEvent.DroppedFrames::class.java,
            QoeEvent.Error::class.java,
            QoeEvent.Seek::class.java,
            QoeEvent.SessionEnd::class.java,
        )
        assertEquals(10, eventTypes.size)
        assertTrue(QoeEvent::class.java.isAssignableFrom(eventTypes.first()))
        eventTypes.forEach { type -> assertTrue(QoeEvent::class.java.isAssignableFrom(type)) }
    }

    @Test
    fun `the module sources never reference Android classes`() {
        val rootPath = System.getProperty("qoe.api.src.root")
            ?: error("qoe.api.src.root system property is not set; see :qoe:api build.gradle.kts")
        val root = File(rootPath)
        assertTrue("main source root missing: " + root.absolutePath, root.isDirectory)

        val sources = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("expected the QoE API sources, found " + sources.size, sources.size >= 5)

        val offenders = sources.filter { file ->
            file.readLines().any { line ->
                val trimmed = line.trimStart()
                if (trimmed.startsWith("//") || trimmed.startsWith("*")) {
                    false
                } else {
                    trimmed.startsWith("import android.") ||
                        trimmed.startsWith("import androidx.") ||
                        trimmed.contains("android.") ||
                        trimmed.contains("androidx.")
                }
            }
        }.map { it.name }

        assertTrue("Android references found in: " + offenders, offenders.isEmpty())
    }

    @Test
    fun `the module test classpath has no Android SDK`() {
        assertThrows(ClassNotFoundException::class.java) {
            Class.forName("android.app.Activity")
        }
        assertThrows(ClassNotFoundException::class.java) {
            Class.forName("androidx.annotation.NonNull")
        }
    }

    private companion object {
        val INT: Class<*> = Int::class.javaPrimitiveType!!
        val LONG: Class<*> = Long::class.javaPrimitiveType!!
        val BOOLEAN: Class<*> = Boolean::class.javaPrimitiveType!!
    }
}
