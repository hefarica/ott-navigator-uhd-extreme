package com.hfrc.ottnavigator.uhdextreme.net

/**
 * Standard base64 decoder, pure Kotlin.
 *
 * `android.util.Base64` is Android-only (it throws in local JVM unit tests) and `java.util.Base64`
 * needs API 26 while this app supports API 21, so the codec is implemented once here. It is strict:
 * invalid characters, wrong length and non-zero padding bits are [IngestException.BASE64_INVALID].
 */
object Base64Codec {

    private const val ALPHABET: String =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun decode(input: String): ByteArray {
        val cleaned = input.filterNot { it.isWhitespace() }
        if (cleaned.isEmpty()) return ByteArray(0)
        var data = cleaned
        var padding = 0
        while (data.endsWith('=')) {
            padding++
            data = data.dropLast(1)
        }
        if (padding > 2) throw IngestException.base64("more than two '=' padding characters")
        if (data.isEmpty()) throw IngestException.base64("only padding characters")
        if (data.length % 4 == 1) throw IngestException.base64("impossible base64 length")
        if (padding > 0 && (data.length + padding) % 4 != 0) {
            throw IngestException.base64("padding does not complete a quartet")
        }

        val out = ByteArray(data.length * 6 / 8)
        var buffer = 0
        var bits = 0
        var written = 0
        for (c in data) {
            val value = ALPHABET.indexOf(c)
            if (value < 0) throw IngestException.base64("invalid character '" + c + "'")
            buffer = (buffer shl 6) or value
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out[written++] = ((buffer ushr bits) and 0xFF).toByte()
            }
        }
        if (bits > 0) {
            val leftover = buffer and ((1 shl bits) - 1)
            if (leftover != 0) throw IngestException.base64("non-zero padding bits")
        }
        if (written != out.size) throw IngestException.base64("decoded length mismatch")
        return out
    }
}
