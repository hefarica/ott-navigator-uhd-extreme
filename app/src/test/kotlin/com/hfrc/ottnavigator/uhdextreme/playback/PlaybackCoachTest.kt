package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.*
import org.junit.Test

class PlaybackCoachTest {
    @Test fun acceptsOnlyPlaybackCommands() {
        assertEquals(Advice.AUTO, CoachCommands.parse("/auto"))
        assertEquals(Advice.STABLE, CoachCommands.parse("STABLE"))
        assertEquals(Advice.DETAIL, CoachCommands.parse("/detalle"))
        assertNull(CoachCommands.parse("do something else"))
        assertNull(CoachCommands.parse("/auto alert"))
    }
    @Test fun privateChatMustMatchSenderAndTarget() {
        assertTrue(CoachCommands.accepts("12345","12345","private","12345"))
        assertFalse(CoachCommands.accepts("12345","12345","group","12345"))
        assertFalse(CoachCommands.accepts("12345","12346","private","12345"))
        assertFalse(CoachCommands.accepts("","", "private",""))
    }
    @Test fun credentialsRequireHttpsAndAreRedacted() {
        val input = CoachOptions("http://example.org","model","secret",inference=true)
        assertTrue(runCatching { input.validate() }.isFailure)
        assertFalse(input.toString().contains("secret"))
        assertFalse(CoachOptions().inference)
        assertFalse(CoachOptions().telegram)
        assertFalse(CoachOptions().receive)
    }
    @Test fun nativePrefersTheTrackOverTheLabel() {
        assertTrue(NativeLiveRouting.hint("Sports Ultimate 4K"))
        assertFalse(NativeLiveRouting.hint("Sports HD"))
        assertFalse(NativeLiveRouting.direct(720,false))
        assertTrue(NativeLiveRouting.direct(1080,true))
        assertTrue(NativeLiveRouting.direct(2160,false))
    }
    @Test fun sourceRulesRespectManualOverride() {
        val ids = LabPolicy.ids
        val p = LabPolicy("test",ids.associateWith { LabRule(it,720,30000,1500,3000,.10f,2160) },0)
        assertEquals(12,ids.size)
        assertEquals("P4",p.select(720,"AUTO").id)
        assertEquals("P3",p.select(1080,"AUTO").id)
        assertEquals("P4.5",p.select(720,"P4.5").id)
    }
}
