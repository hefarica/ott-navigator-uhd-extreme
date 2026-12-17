package com.hfrc.ottnavigator.uhdextreme.diagnostics

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashRedactorTest {

    @Test
    fun `redacts credentials embedded in an xtream url`() {
        val input = "http://line.example/live/demo_user/demo_pass/894968.ts"
        val out = CrashRedactor.redact(input)
        assertFalse(out.contains("demo_user"))
        assertFalse(out.contains("demo_pass"))
        assertTrue(out.contains("<redacted>"))
    }

    @Test
    fun `redacts query credentials and bearer tokens`() {
        val input = "GET /player_api.php?username=alice&password=s3cret&token=abc123\n" +
            "Authorization: Bearer eyJhbGciOiJIUzI1"
        val out = CrashRedactor.redact(input)
        assertFalse(out.contains("alice"))
        assertFalse(out.contains("s3cret"))
        assertFalse(out.contains("abc123"))
        assertFalse(out.contains("eyJhbGciOiJIUzI1"))
    }

    @Test
    fun `keeps harmless stack text intact`() {
        val input = "java.lang.IllegalStateException: player stopped\n\tat Foo.bar(Foo.kt:12)"
        assertTrue(CrashRedactor.redact(input).contains("player stopped"))
        assertTrue(CrashRedactor.redact(input).contains("Foo.kt:12"))
    }
}
