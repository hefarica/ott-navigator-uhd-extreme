package com.hfrc.ottnavigator.uhdextreme.net

/**
 * A tiny strict JSON tree and parser.
 *
 * `org.json` is an Android-only class (its methods throw in local JVM unit tests), and adding a
 * JSON dependency would grow the APK for no reason. This parser is pure Kotlin/JVM, so the same
 * code runs on Android and in `:core:net:testDebugUnitTest`.
 *
 * Strictness rules: duplicate object keys, trailing content, trailing commas, control characters
 * and malformed numbers are errors. Numbers keep their exact source text; typed accessors convert
 * them and report [IngestException.WRONG_TYPE] instead of rounding silently.
 */
sealed class JsonValue {
    data class Obj(val fields: Map<String, JsonValue>) : JsonValue()
    data class Arr(val items: List<JsonValue>) : JsonValue()
    data class Str(val value: String) : JsonValue()
    data class Num(val raw: String) : JsonValue()
    data class Bool(val value: Boolean) : JsonValue()
    object Null : JsonValue()
}

object Json {

    private const val MAX_DEPTH: Int = 64

    /** Parse one complete JSON document. */
    fun parse(text: String): JsonValue {
        if (text.isEmpty()) throw IngestException.empty("empty JSON body")
        val parser = Parser(text)
        val value = parser.parseValue(0)
        parser.skipWhitespace()
        if (!parser.atEnd()) throw IngestException.json("trailing content at offset " + parser.offset())
        return value
    }

    private class Parser(private val text: String) {
        private var index: Int = 0

        fun offset(): Int = index

        fun atEnd(): Boolean = index >= text.length

        fun skipWhitespace() {
            while (index < text.length) {
                val c = text[index]
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') index++ else return
            }
        }

        fun parseValue(depth: Int): JsonValue {
            if (depth > MAX_DEPTH) throw IngestException.json("JSON nesting deeper than " + MAX_DEPTH)
            skipWhitespace()
            if (atEnd()) throw IngestException.json("unexpected end of JSON")
            return when (val c = text[index]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> JsonValue.Str(parseString())
                't' -> {
                    expectLiteral("true")
                    JsonValue.Bool(true)
                }
                'f' -> {
                    expectLiteral("false")
                    JsonValue.Bool(false)
                }
                'n' -> {
                    expectLiteral("null")
                    JsonValue.Null
                }
                else -> {
                    if (c == '-' || c in '0'..'9') parseNumber() else {
                        throw IngestException.json("unexpected character '" + c + "' at offset " + index)
                    }
                }
            }
        }

        private fun parseObject(depth: Int): JsonValue.Obj {
            index++ // {
            val fields = LinkedHashMap<String, JsonValue>()
            skipWhitespace()
            if (!atEnd() && text[index] == '}') {
                index++
                return JsonValue.Obj(fields)
            }
            while (true) {
                skipWhitespace()
                if (atEnd() || text[index] != '"') {
                    throw IngestException.json("object key must be a string at offset " + index)
                }
                val key = parseString()
                skipWhitespace()
                if (atEnd() || text[index] != ':') {
                    throw IngestException.json("expected ':' after key '" + key + "'")
                }
                index++
                val value = parseValue(depth)
                if (fields.containsKey(key)) {
                    throw IngestException.json("duplicate object key '" + key + "'")
                }
                fields[key] = value
                skipWhitespace()
                if (atEnd()) throw IngestException.json("unterminated object")
                when (text[index]) {
                    ',' -> {
                        index++
                        skipWhitespace()
                        if (!atEnd() && text[index] == '}') {
                            throw IngestException.json("trailing comma in object")
                        }
                    }
                    '}' -> {
                        index++
                        return JsonValue.Obj(fields)
                    }
                    else -> throw IngestException.json("expected ',' or '}' at offset " + index)
                }
            }
        }

        private fun parseArray(depth: Int): JsonValue.Arr {
            index++ // [
            val items = ArrayList<JsonValue>()
            skipWhitespace()
            if (!atEnd() && text[index] == ']') {
                index++
                return JsonValue.Arr(items)
            }
            while (true) {
                items += parseValue(depth)
                skipWhitespace()
                if (atEnd()) throw IngestException.json("unterminated array")
                when (text[index]) {
                    ',' -> {
                        index++
                        skipWhitespace()
                        if (!atEnd() && text[index] == ']') {
                            throw IngestException.json("trailing comma in array")
                        }
                    }
                    ']' -> {
                        index++
                        return JsonValue.Arr(items)
                    }
                    else -> throw IngestException.json("expected ',' or ']' at offset " + index)
                }
            }
        }

        private fun parseString(): String {
            index++ // opening quote
            val out = StringBuilder()
            while (true) {
                if (atEnd()) throw IngestException.json("unterminated string")
                val c = text[index++]
                when {
                    c == '"' -> return out.toString()
                    c == '\\' -> {
                        if (atEnd()) throw IngestException.json("unterminated escape")
                        when (val esc = text[index++]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (index + 4 > text.length) {
                                    throw IngestException.json("short \\u escape")
                                }
                                val hex = text.substring(index, index + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IngestException.json("bad \\u escape '" + hex + "'")
                                out.append(code.toChar())
                                index += 4
                            }
                            else -> throw IngestException.json("unknown escape '\\" + esc + "'")
                        }
                    }
                    c.code < 0x20 -> throw IngestException.json("raw control character in string")
                    else -> out.append(c)
                }
            }
        }

        private fun parseNumber(): JsonValue.Num {
            val start = index
            if (!atEnd() && text[index] == '-') index++
            if (atEnd()) throw IngestException.json("incomplete number")
            if (text[index] == '0') {
                index++
            } else if (text[index] in '1'..'9') {
                while (!atEnd() && text[index] in '0'..'9') index++
            } else {
                throw IngestException.json("bad number at offset " + index)
            }
            if (!atEnd() && text[index] == '.') {
                index++
                if (atEnd() || text[index] !in '0'..'9') throw IngestException.json("bad fraction")
                while (!atEnd() && text[index] in '0'..'9') index++
            }
            if (!atEnd() && (text[index] == 'e' || text[index] == 'E')) {
                index++
                if (!atEnd() && (text[index] == '+' || text[index] == '-')) index++
                if (atEnd() || text[index] !in '0'..'9') throw IngestException.json("bad exponent")
                while (!atEnd() && text[index] in '0'..'9') index++
            }
            return JsonValue.Num(text.substring(start, index))
        }

        private fun expectLiteral(literal: String) {
            if (!text.startsWith(literal, index)) {
                throw IngestException.json("expected '" + literal + "' at offset " + index)
            }
            index += literal.length
        }
    }
}

// ---------------------------------------------------------------------------- strict accessors

private fun childPath(parent: String, child: String): String =
    if (parent.isEmpty()) child else parent + "." + child

/** Assert this object has exactly [expected] keys; missing is reported before extra. */
fun JsonValue.Obj.requireExactKeys(path: String, expected: Set<String>) {
    for (key in expected) {
        if (!fields.containsKey(key)) throw IngestException.missing(childPath(path, key))
    }
    for (key in fields.keys) {
        if (key !in expected) throw IngestException.extra(childPath(path, key))
    }
}

/**
 * Assert this object has every [required] key and only [required] + [optional] keys.
 *
 * Used for shapes a real panel legitimately extends (G3 observed `category_ids` and `is_adult` on
 * live streams). An unknown extra key is still an error: a future real-panel field must be added
 * here deliberately instead of being swallowed.
 */
fun JsonValue.Obj.requireKeys(
    path: String,
    required: Set<String>,
    optional: Set<String> = emptySet(),
) {
    for (key in required) {
        if (!fields.containsKey(key)) throw IngestException.missing(childPath(path, key))
    }
    for (key in fields.keys) {
        if (key !in required && key !in optional) throw IngestException.extra(childPath(path, key))
    }
}

/** A string field that may legitimately be JSON null (real panels send `custom_sid: null`). */
fun JsonValue.Obj.stringOrNull(path: String, key: String): String? {
    val value = fields[key] ?: throw IngestException.missing(childPath(path, key))
    return when (value) {
        is JsonValue.Null -> null
        is JsonValue.Str -> value.value
        else -> throw IngestException.wrongType(childPath(path, key), "a string or null")
    }
}

fun JsonValue.Obj.string(path: String, key: String): String {
    val value = fields[key] ?: throw IngestException.missing(childPath(path, key))
    return (value as? JsonValue.Str)?.value ?: throw IngestException.wrongType(childPath(path, key), "a string")
}

fun JsonValue.Obj.int(path: String, key: String): Int {
    val raw = numberRaw(path, key)
    if (!INT_PATTERN.matches(raw)) throw IngestException.wrongType(childPath(path, key), "an integer")
    return raw.toIntOrNull() ?: throw IngestException.wrongType(childPath(path, key), "a 32-bit integer")
}

/**
 * Integer fields that real panels sometimes serialise as strings (G3 observed
 * `tv_archive_duration: "0"` on 434 of 26,525 streams). Numeric strings and JSON numbers are
 * both accepted; anything else is still a type error.
 */
fun JsonValue.Obj.intOrNumericString(path: String, key: String): Int {
    val value = fields[key] ?: throw IngestException.missing(childPath(path, key))
    val raw = when (value) {
        is JsonValue.Num -> value.raw
        is JsonValue.Str -> value.value
        else -> throw IngestException.wrongType(childPath(path, key), "an integer or numeric string")
    }
    if (!INT_PATTERN.matches(raw)) throw IngestException.wrongType(childPath(path, key), "an integer")
    return raw.toIntOrNull() ?: throw IngestException.wrongType(childPath(path, key), "a 32-bit integer")
}

fun JsonValue.Obj.long(path: String, key: String): Long {
    val raw = numberRaw(path, key)
    if (!INT_PATTERN.matches(raw)) throw IngestException.wrongType(childPath(path, key), "an integer")
    return raw.toLongOrNull() ?: throw IngestException.wrongType(childPath(path, key), "a 64-bit integer")
}

fun JsonValue.Obj.bool(path: String, key: String): Boolean {
    val value = fields[key] ?: throw IngestException.missing(childPath(path, key))
    return (value as? JsonValue.Bool)?.value ?: throw IngestException.wrongType(childPath(path, key), "a boolean")
}

fun JsonValue.Obj.obj(path: String, key: String): JsonValue.Obj {
    val value = fields[key] ?: throw IngestException.missing(childPath(path, key))
    return value as? JsonValue.Obj ?: throw IngestException.wrongType(childPath(path, key), "an object")
}

fun JsonValue.Obj.array(path: String, key: String): JsonValue.Arr {
    val value = fields[key] ?: throw IngestException.missing(childPath(path, key))
    return value as? JsonValue.Arr ?: throw IngestException.wrongType(childPath(path, key), "an array")
}

fun JsonValue.Arr.objects(path: String): List<JsonValue.Obj> = items.mapIndexed { index, item ->
    item as? JsonValue.Obj
        ?: throw IngestException.wrongType(path + "[" + index + "]", "an object")
}

private fun JsonValue.Obj.numberRaw(parent: String, key: String): String {
    val value = fields[key] ?: throw IngestException.missing(childPath(parent, key))
    return (value as? JsonValue.Num)?.raw ?: throw IngestException.wrongType(childPath(parent, key), "a number")
}

private val INT_PATTERN = Regex("-?(0|[1-9][0-9]*)")
