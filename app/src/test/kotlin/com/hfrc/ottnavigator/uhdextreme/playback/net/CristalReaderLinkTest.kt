package com.hfrc.ottnavigator.uhdextreme.playback.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

class CristalReaderLinkTest {
    @Test fun signedReaderCanCallTheCurrentHttpConnection() {
        val entry = ResilientHttpConnection::class.java.getDeclaredMethod("availableBytes\$app_baseDebug")
        assertTrue(Modifier.isPublic(entry.modifiers))
        assertTrue(!Modifier.isStatic(entry.modifiers))
        assertEquals(Int::class.javaPrimitiveType, entry.returnType)
    }
}
