package com.hfrc.ottnavigator.uhdextreme.profile

import com.hfrc.ottnavigator.uhdextreme.compat.AudioEncoding
import com.hfrc.ottnavigator.uhdextreme.compat.AudioSinkFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DecodeFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceFacts
import com.hfrc.ottnavigator.uhdextreme.compat.ProbeFailure
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalFacts
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalSource
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import com.hfrc.ottnavigator.uhdextreme.compat.VideoCodecFacts
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Stable, human-readable serialization of [DeviceFacts] for the encrypted profile store.
 *
 * The format is line oriented (`key=value`, newline separated, `|` between row fields) and every
 * string field is URL-encoded, so it survives the encrypted SharedPreferences value unchanged.
 * It is deliberately versionless beyond [HEADER]: the probe contract version travels separately
 * in [com.hfrc.ottnavigator.uhdextreme.compat.StoredProfileBlob.probeVersion] so [ProfileCache]
 * can reject a stale blob without decoding it.
 *
 * [encode] with `includeVolatile = false` is the persistence fingerprint: it drops the two facts
 * that legitimately move between two launches (available RAM and the current thermal reading), so
 * a normal relaunch does not rewrite the profile blob (which would change the settings-integrity
 * hashes the device harness compares).
 */
object ProfileCodec {

    const val HEADER: String = "uhd-profile/1"

    private const val DASH: String = "-"

    /** Full serialization: every measured fact, volatile readings included. */
    fun encode(facts: DeviceFacts): String = encode(facts, includeVolatile = true)

    /**
     * Serialize [facts]. With [includeVolatile] false the available-RAM and thermal readings are
     * omitted, which makes the result stable across launches on the same device (the fingerprint).
     */
    fun encode(facts: DeviceFacts, includeVolatile: Boolean): String {
        val out = StringBuilder()
        out.append(HEADER).append('\n')
        field(out, "sdk", facts.sdkInt.toString())
        field(out, "manufacturer", enc(facts.manufacturer))
        field(out, "model", enc(facts.model))
        field(out, "tv", if (facts.isTelevision) "1" else "0")
        field(out, "ramMb", facts.totalRamMb.toString())
        if (includeVolatile && facts.availableRamMb != null) {
            field(out, "availRamMb", facts.availableRamMb.toString())
        }
        field(out, "memClassMb", intOrDash(facts.memoryClassMb))
        field(out, "gms", triOrDash(facts.gmsPresent))
        field(out, "displayW", intOrDash(facts.displayWidthPx))
        field(out, "displayH", intOrDash(facts.displayHeightPx))
        field(out, "wide", triOrDash(facts.wideColorGamut))
        field(out, "device", enc(facts.device))
        field(out, "abi", enc(facts.abi))
        field(out, "probeVersion", facts.probeVersion.toString())
        field(out, "decodeHevc", triOrDash(facts.decode.hevc))
        field(out, "decodeAv1", triOrDash(facts.decode.av1))
        field(out, "decodeMaxWidth", intOrDash(facts.decode.maxWidth))
        field(out, "decodeMaxHeight", intOrDash(facts.decode.maxHeight))
        field(out, "decodeMaxFps", intOrDash(facts.decode.maxFps))
        field(out, "decodeTunneled", triOrDash(facts.decode.tunneled))
        val codecs = facts.decode.codecs.sortedWith(
            compareBy({ it.mime.lowercase() }, { it.maxWidth }, { it.maxHeight }, { it.maxFps }),
        )
        for (codec in codecs) {
            field(
                out,
                "codec",
                enc(codec.mime) + "|" + codec.maxWidth + "|" + codec.maxHeight + "|" +
                    codec.maxFps + "|" + bool(codec.hdr10) + "|" + bool(codec.hlg) + "|" +
                    bool(codec.dolbyVision) + "|" + intOrDash(codec.maxSupportedInstances),
            )
        }
        field(
            out,
            "audioAnnounced",
            facts.audio.announced.sortedBy { it.name }.joinToString(",") { it.name },
        )
        field(out, "audioPassthrough", bool(facts.audio.passthroughAllowed))
        if (includeVolatile) {
            field(
                out,
                "thermal",
                (facts.thermal.status?.name ?: DASH) + "|" + facts.thermal.source.name + "|" +
                    intOrDash(facts.thermal.headroomCelsius) + "|" +
                    intOrDash(facts.thermal.proxyCelsiusTenths),
            )
        }
        val failures = facts.probeFailures.sortedWith(compareBy({ it.step }, { it.detail }))
        for (failure in failures) {
            field(out, "failure", enc(failure.step) + "|" + enc(failure.detail))
        }
        return out.toString()
    }

    /** Decode a blob; null when the header is missing or a required field is unusable. */
    fun decode(text: String): DeviceFacts? {
        if (text.isBlank()) return null
        val lines = text.split('\n').filter { it.isNotEmpty() }
        if (lines.isEmpty() || lines[0] != HEADER) return null
        val scalar = HashMap<String, String>()
        val codecLines = ArrayList<String>()
        val failureLines = ArrayList<String>()
        for (line in lines.drop(1)) {
            val split = line.indexOf('=')
            if (split <= 0) continue
            val key = line.substring(0, split)
            val value = line.substring(split + 1)
            when (key) {
                "codec" -> codecLines += value
                "failure" -> failureLines += value
                else -> scalar[key] = value
            }
        }
        val sdk = scalar["sdk"]?.toIntOrNull() ?: return null
        val totalRamMb = scalar["ramMb"]?.toIntOrNull() ?: return null
        val probeVersion = scalar["probeVersion"]?.toIntOrNull() ?: return null
        val codecs = codecLines.mapNotNull { decodeCodec(it) }
        val failures = failureLines.mapNotNull { decodeFailure(it) }
        val thermal = decodeThermal(scalar["thermal"])
        return DeviceFacts(
            sdkInt = sdk,
            manufacturer = dec(scalar["manufacturer"] ?: ""),
            model = dec(scalar["model"] ?: ""),
            isTelevision = scalar["tv"] == "1",
            totalRamMb = totalRamMb,
            availableRamMb = optionalInt(scalar["availRamMb"]),
            gmsPresent = optionalBool(scalar["gms"]),
            decode = DecodeFacts(
                hevc = optionalBool(scalar["decodeHevc"]),
                av1 = optionalBool(scalar["decodeAv1"]),
                maxWidth = optionalInt(scalar["decodeMaxWidth"]),
                maxHeight = optionalInt(scalar["decodeMaxHeight"]),
                maxFps = optionalInt(scalar["decodeMaxFps"]),
                tunneled = optionalBool(scalar["decodeTunneled"]),
                codecs = codecs,
            ),
            thermal = thermal,
            audio = AudioSinkFacts(
                announced = decodeAudio(scalar["audioAnnounced"]),
                passthroughAllowed = scalar["audioPassthrough"] == "1",
            ),
            memoryClassMb = optionalInt(scalar["memClassMb"]),
            displayWidthPx = optionalInt(scalar["displayW"]),
            displayHeightPx = optionalInt(scalar["displayH"]),
            wideColorGamut = optionalBool(scalar["wide"]),
            device = dec(scalar["device"] ?: "unknown"),
            abi = dec(scalar["abi"] ?: "unknown"),
            probeVersion = probeVersion,
            probeFailures = failures,
        )
    }

    /**
     * SHA-256 of the stable serialization: equal for two probes of the same device even when the
     * current temperature or available RAM moved. The repository writes the blob only when this
     * changes, which is what keeps the harness settings-integrity hashes stable across relaunch.
     */
    fun fingerprint(facts: DeviceFacts): String {
        val bytes = encode(facts, includeVolatile = false).toByteArray(Charsets.UTF_8)
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val out = StringBuilder(digest.size * 2)
        for (byte in digest) {
            val value = byte.toInt() and 0xFF
            out.append(HEX_DIGITS[value ushr 4]).append(HEX_DIGITS[value and 0x0F])
        }
        return out.toString()
    }

    // ------------------------------------------------------------------ row codecs

    private fun decodeCodec(line: String): VideoCodecFacts? {
        val parts = line.split('|')
        if (parts.size != 8) return null
        val mime = dec(parts[0])
        val maxWidth = parts[1].toIntOrNull() ?: return null
        val maxHeight = parts[2].toIntOrNull() ?: return null
        val maxFps = parts[3].toIntOrNull() ?: return null
        return VideoCodecFacts(
            mime = mime,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            maxFps = maxFps,
            hdr10 = parts[4] == "1",
            hlg = parts[5] == "1",
            dolbyVision = parts[6] == "1",
            maxSupportedInstances = optionalInt(parts[7]),
        )
    }

    private fun decodeFailure(line: String): ProbeFailure? {
        val parts = line.split('|')
        if (parts.size != 2) return null
        return ProbeFailure(dec(parts[0]), dec(parts[1]))
    }

    private fun decodeThermal(raw: String?): ThermalFacts {
        if (raw == null) return ThermalFacts()
        val parts = raw.split('|')
        if (parts.size != 4) return ThermalFacts()
        val status = if (parts[0] == DASH) null else enumOrNull<ThermalStatus>(parts[0])
        val source = enumOrNull<ThermalSource>(parts[1]) ?: ThermalSource.NONE
        return ThermalFacts(
            status = status,
            headroomCelsius = optionalInt(parts[2]),
            source = source,
            proxyCelsiusTenths = optionalInt(parts[3]),
        )
    }

    private fun decodeAudio(raw: String?): Set<AudioEncoding> {
        if (raw.isNullOrBlank()) return emptySet()
        val out = LinkedHashSet<AudioEncoding>()
        for (name in raw.split(',')) {
            enumOrNull<AudioEncoding>(name.trim())?.let { out += it }
        }
        return out
    }

    // ------------------------------------------------------------------ scalar helpers

    private fun field(out: StringBuilder, key: String, value: String) {
        out.append(key).append('=').append(value).append('\n')
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun dec(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (t: IllegalArgumentException) {
        value
    }

    private fun bool(value: Boolean): String = if (value) "1" else "0"

    private fun triOrDash(value: Boolean?): String = when (value) {
        null -> DASH
        true -> "1"
        false -> "0"
    }

    private fun intOrDash(value: Int?): String = value?.toString() ?: DASH

    private fun optionalInt(raw: String?): Int? {
        if (raw == null || raw == DASH) return null
        return raw.toIntOrNull()
    }

    private fun optionalBool(raw: String?): Boolean? = when (raw) {
        "1" -> true
        "0" -> false
        else -> null
    }

    private inline fun <reified T : Enum<T>> enumOrNull(raw: String): T? = try {
        if (raw.isBlank() || raw == DASH) null else enumValueOf<T>(raw)
    } catch (t: IllegalArgumentException) {
        null
    }

    private val HEX_DIGITS: CharArray = "0123456789abcdef".toCharArray()
}
