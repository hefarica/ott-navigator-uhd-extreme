package com.hfrc.ottnavigator.uhdextreme

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Keeps the executed SelfCheck in the Gradle unit-test gate: any invariant regression fails
 * `:app:testBaseDebugUnitTest` instead of only appearing on the debug screen.
 */
class SelfCheckInvariantsTest {

    @Test
    fun `every executed app invariant still passes`() {
        val lines = SelfCheck.run()
        assertTrue("the self-check must actually run invariants", lines.size >= 50)
        val failures = lines.filter { it.startsWith("FAIL") }
        assertTrue("self-check failures: " + failures.joinToString("; "), failures.isEmpty())
    }
}
