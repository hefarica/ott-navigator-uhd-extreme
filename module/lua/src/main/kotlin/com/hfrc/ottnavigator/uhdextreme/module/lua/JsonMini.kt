package com.hfrc.ottnavigator.uhdextreme.module.lua

/**
 * A minimal JSON value.
 *
 * The Lua whitelist manifest is small and fixed-shape, so the module parses it with this
 * dependency-free reader instead of pulling a JSON library into the (base-flavor capable) module
 * or relying on Android's `org.json` in JVM tests.
 */
sealed class JsonValue {
    /** A JSON object; fields keep document order. */
    data class Obj(val fields: Map<String, JsonValue>) : JsonValue()

    /** A JSON array. */
    data class Arr(val items: List<JsonValue>) : JsonValue()

    /** A JSON string. */
    data class Str(val value: String) : JsonValue()

    /** A JSON number. */
    data class Num(val value: Double) : JsonValue()

    /** A JSON boolean. */
    data class Bool(val value: Boolean) : JsonValue()

    /** The JSON null literal. */
    object Null : JsonValue()

    /** The string value, or null when this is not a string. */
    fun asString(): String? = (this as? Str)?.value

    /** The boolean value, or null when this is not a boolean. */
    fun asBool(): Boolean? = (this as? Bool)?.value

    /** The object fields, or null when this is not an object. */
    fun asObject(): Map<String, JsonValue>? = (this as? Obj)?.fields

    /** The array items, or null when this is not an array. */
    fun asArray(): List<JsonValue>? = (this as? Arr)?.items
}

/**
 * A strict recursive-descent JSON parser (RFC 8259 subset: objects, arrays, strings, numbers,
 * booleans, null). It never guesses: trailing garbage, unquoted names, unbalanced structures and
 * invalid escapes are refused with [IllegalArgumentException].
 */
object JsonMini {

    /** Parse [text]; throws [IllegalArgumentException] on malformed JSON. */
    fun parse(text: String): JsonValue {
        val parser = Parser(text)
        val value = parser.parseValue()
        parser.skipWhitespace()
        require(parser.atEnd()) { "trailing characters after the JSON value" }
        return value
    }

    private class Parser(private val text: String) {
        private var index = 0

        fun atEnd(): Boolean = index >= text.length

        fun skipWhitespace() {
            while (index < text.length && text[index].isWhitespace()) index++
        }

        fun parseValue(): JsonValue {
            skipWhitespace()
            require(!atEnd()) { "unexpected end of JSON" }
            return when (val c = text[index]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> JsonValue.Str(parseString())
                't' -> parseLiteral("true", JsonValue.Bool(true))
                'f' -> parseLiteral("false", JsonValue.Bool(false))
                'n' -> parseLiteral("null", JsonValue.Null)
                else -> if (c == '-' || c.isDigit()) parseNumber() else throw IllegalArgumentException("unexpected character '$c' at $index")
            }
        }

        private fun parseLiteral(literal: String, value: JsonValue): JsonValue {
            require(text.startsWith(literal, index)) { "expected '$literal' at $index" }
            index += literal.length
            return value
        }

        private fun parseObject(): JsonValue.Obj {
            expect('{')
            val fields = LinkedHashMap<String, JsonValue>()
            skipWhitespace()
            if (peek() == '}') {
                index++
                return JsonValue.Obj(fields)
            }
            while (true) {
                skipWhitespace()
                val name = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                require(!fields.containsKey(name)) { "duplicate object key '$name'" }
                fields[name] = value
                skipWhitespace()
                when (peek()) {
                    ',' -> index++
                    '}' -> {
                        index++
                        return JsonValue.Obj(fields)
                    }
                    else -> throw IllegalArgumentException("expected ',' or '}' at $index")
                }
            }
        }

        private fun parseArray(): JsonValue.Arr {
            expect('[')
            val items = mutableListOf<JsonValue>()
            skipWhitespace()
            if (peek() == ']') {
                index++
                return JsonValue.Arr(items)
            }
            while (true) {
                items += parseValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> index++
                    ']' -> {
                        index++
                        return JsonValue.Arr(items)
                    }
                    else -> throw IllegalArgumentException("expected ',' or ']' at $index")
                }
            }
        }

        private fun parseString(): String {
            expect('"')
            val out = StringBuilder()
            while (true) {
                require(!atEnd()) { "unterminated string" }
                val c = text[index++]
                when (c) {
                    '"' -> return out.toString()
                    '\\' -> {
                        require(!atEnd()) { "unterminated escape" }
                        when (val escape = text[index++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                require(index + 4 <= text.length) { "short \\u escape" }
                                val hex = text.substring(index, index + 4)
                                index += 4
                                out.append(hex.toIntOrNull(16)?.toChar()
                                    ?: throw IllegalArgumentException("invalid \\u escape '$hex'"))
                            }
                            else -> throw IllegalArgumentException("invalid escape '\\$escape'")
                        }
                    }
                    else -> {
                        require(c >= ' ') { "control character in string" }
                        out.append(c)
                    }
                }
            }
        }

        private fun parseNumber(): JsonValue.Num {
            val start = index
            if (peek() == '-') index++
            while (!atEnd() && text[index].isDigit()) index++
            if (!atEnd() && text[index] == '.') {
                index++
                while (!atEnd() && text[index].isDigit()) index++
            }
            if (!atEnd() && (text[index] == 'e' || text[index] == 'E')) {
                index++
                if (!atEnd() && (text[index] == '+' || text[index] == '-')) index++
                while (!atEnd() && text[index].isDigit()) index++
            }
            val raw = text.substring(start, index)
            val value = raw.toDoubleOrNull() ?: throw IllegalArgumentException("invalid number '$raw'")
            return JsonValue.Num(value)
        }

        private fun peek(): Char? = if (atEnd()) null else text[index]

        private fun expect(c: Char) {
            require(!atEnd() && text[index] == c) { "expected '$c' at $index" }
            index++
        }
    }
}
