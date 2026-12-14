package com.hfrc.ottnavigator.uhdextreme.net

import org.junit.Assert.*
import org.junit.Test

class XtreamFpsHintTest {
    @Test fun parsesOptionalNumericAndFractionalHints() {
        assertEquals(60000.0/1001, requireNotNull(XtreamLiveStream.parseFrameRateHint(JsonValue.Str("60000/1001"))), 0.0)
        assertEquals(50.0, requireNotNull(XtreamLiveStream.parseFrameRateHint(JsonValue.Num("50"))), 0.0)
    }
    @Test fun ignoresUntrustedOrMissingHints() {
        for (s in listOf("", "NaN", "60/0", "-1", "500", "50 fps", "a/b")) {
            assertNull(XtreamLiveStream.parseFrameRateHint(JsonValue.Str(s)))
        }
        assertNull(XtreamLiveStream.parseFrameRateHint(null))
    }
    @Test fun nestedRateWorksButDisagreementsAreUnknown() {
        val video = JsonValue.Obj(mapOf("avg_frame_rate" to JsonValue.Str("30000/1001")))
        val nested = JsonValue.Obj(mapOf("video" to video))
        assertEquals(30000.0/1001, requireNotNull(XtreamLiveStream.fpsHint(nested)), 0.0001)
        assertNull(XtreamLiveStream.fpsHint(JsonValue.Obj(mapOf("video" to video, "fps" to JsonValue.Num("60")))))
        assertNull(XtreamLiveStream.fpsHint(JsonValue.Obj(mapOf("name" to JsonValue.Str("sports 50fps")))))
        assertEquals(23.976, requireNotNull(XtreamLiveStream.parseFrameRateHint(JsonValue.Str("23,976"))), 0.0001)
    }
}
