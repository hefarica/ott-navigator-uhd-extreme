package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.*
import org.junit.Test

class LivePrewarmTest {
    @Test fun publicRootExcludesAllChannelDetails() {
        val origin = checkNotNull(WarmOrigin.parse("HTTPS://example.invalid:8443/live/u/p/1.ts?key=private#frag"))
        assertEquals("https://example.invalid:8443/", origin.root.toASCIIString())
        assertFalse(origin.dnsOnly)
        assertFalse(origin.toString().contains("example"))
        assertEquals("http://[2001:db8::1]:80/",
            WarmOrigin.parse("http://[2001:db8::1]:80/live/name")?.root?.toASCIIString())
    }

    @Test fun anyUserInfoForcesDnsOnly() {
        for (prefix in listOf("name:password@", "name@", "name%40domain:p%2Fass@", "@")) {
            val origin = checkNotNull(WarmOrigin.parse("https://${prefix}example.invalid/live/a/b"))
            assertTrue(origin.dnsOnly)
            assertEquals("https://example.invalid/", origin.root.toASCIIString())
        }
    }

    @Test fun rejectsInvalidOrNonNetworkLocations() {
        for (url in listOf("file:///tmp/stream", "content://media/channel", "https:///a",
            "http://x:0", "https://example.invalid:65536/live", "https://a\\@b/live",
            "https://example.invalid/\n", "https://example.invalid/" + "a".repeat(8192))) {
            assertNull(WarmOrigin.parse(url))
        }
    }

    @Test fun intervalLimitsRepeatedRequestsAndRejectsStaleTicks() {
        val interval = WarmInterval()
        assertFalse(interval.claim(-1))
        assertTrue(interval.claim(500))
        assertFalse(interval.claim(300))
        assertFalse(interval.claim(90_499))
        assertTrue(interval.claim(90_500))
        assertFalse(interval.claim(90_500))
    }
}
