package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tunnelling stays off unless the hidden harness setting is an explicit affirmative value; an
 * unknown/absent value must never silently enable the tunnel.
 */
class TunnelPolicyTest {

    @Test
    fun `affirmative values request the tunnel`() {
        for (value in listOf("1", "true", "TRUE", "on", "enabled", "tunnel", "tunneling", " 1 ")) {
            assertTrue("expected tunnel for " + value, TunnelPolicy.isRequested(value))
        }
    }

    @Test
    fun `absent or unknown values keep the default off`() {
        for (value in listOf(null, "", " ", "0", "false", "off", "disabled", "yes-please", "libplacebo")) {
            assertFalse("expected native path for " + value, TunnelPolicy.isRequested(value))
        }
    }
}
