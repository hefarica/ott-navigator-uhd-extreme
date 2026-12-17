package com.hfrc.ottnavigator.uhdextreme.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class JsonParserTest {

    @Test
    fun `parses objects arrays and primitives`() {
        val value = Json.parse("""{"a":1,"b":[true,false,null,"x"],"c":{"d":-2.5e2}}""")
        val root = value as JsonValue.Obj
        assertEquals(1, root.int("", "a"))
        val array = root.array("", "b")
        assertEquals(4, array.items.size)
        assertTrue(array.items[0] is JsonValue.Bool)
        assertTrue(array.items[2] is JsonValue.Null)
        assertEquals("x", (array.items[3] as JsonValue.Str).value)
        val nested = root.obj("", "c")
        assertEquals("-2.5e2", (nested.fields["d"] as JsonValue.Num).raw)
    }

    @Test
    fun `decodes escapes and unicode`() {
        val value = Json.parse("\"a\\\"b\\\\c\\n\\u2503\"") as JsonValue.Str
        assertEquals("a\"b\\c\n\u2503", value.value)
    }

    @Test
    fun `rejects duplicate keys`() {
        expect({ Json.parse("""{"a":1,"a":2}""") }, IngestException.JSON_INVALID)
    }

    @Test
    fun `rejects trailing commas and trailing content`() {
        expect({ Json.parse("""{"a":1,}""") }, IngestException.JSON_INVALID)
        expect({ Json.parse("""[1,2,]""") }, IngestException.JSON_INVALID)
        expect({ Json.parse("""{"a":1} extra""") }, IngestException.JSON_INVALID)
    }

    @Test
    fun `rejects malformed numbers and unterminated strings`() {
        expect({ Json.parse("01") }, IngestException.JSON_INVALID)
        expect({ Json.parse("1.") }, IngestException.JSON_INVALID)
        expect({ Json.parse("\"open") }, IngestException.JSON_INVALID)
        expect({ Json.parse("") }, IngestException.EMPTY_RESPONSE)
    }

    @Test
    fun `typed accessors report missing and wrong types`() {
        val obj = Json.parse("""{"s":"x","n":"1"}""") as JsonValue.Obj
        expect({ obj.int("root", "s") }, IngestException.WRONG_TYPE)
        expect({ obj.string("root", "missing") }, IngestException.MISSING_FIELD)
        expect({ obj.requireExactKeys("root", setOf("s")) }, IngestException.EXTRA_FIELD)
    }

    @Test
    fun `strict keys report a missing field before an extra one`() {
        val obj = Json.parse("""{"other":1}""") as JsonValue.Obj
        try {
            obj.requireExactKeys("root", setOf("needed"))
            fail("expected a failure")
        } catch (e: IngestException) {
            assertEquals(IngestException.MISSING_FIELD, e.code)
        }
    }

    private fun expect(block: () -> Unit, code: String) {
        try {
            block()
            fail("expected IngestException " + code)
        } catch (e: IngestException) {
            assertEquals(code, e.code)
        }
    }
}
