package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import com.hfrc.ottnavigator.uhdextreme.player.StreamFormat

/**
 * One deterministic test channel. The harness (`scripts/device/zap30.ps1`) drives the list by
 * number only, so the list itself must not depend on any network discovery or user input.
 */
data class TestChannel(
    val number: Int,
    val name: String,
    val url: String,
    val format: StreamFormat,
)

/**
 * The LAN fixture list the device harness documents (scripts/device/README.md section 3).
 *
 * Odd channels are the progressive MPEG-TS fixture, even channels the HLS fixture, so one zap
 * pass exercises both Media3 source paths. The host is the documented harness PC; it is the only
 * cleartext host in the debug network-security config.
 */
object FixtureChannels {

    /** The harness PC on this Wi-Fi LAN (README section 3; already allowed in src/debug). */
    const val HARNESS_HOST: String = "http://192.168.1.3:18080"

    /** The directory name the harness passes in `uhdextreme.test.channels`. */
    const val DIRECTORY: String = "fixture-30"

    private const val TS_PATH: String = "/live.ts"
    private const val HLS_PATH: String = "/live.m3u8"

    /**
     * The deterministic `fixture-30` list: exactly [Mechanics.Conformance.zap_count] entries.
     * No channel is invented from a device fact; these are fixture URLs and a synthetic number.
     */
    fun fixture30(host: String = HARNESS_HOST): List<TestChannel> {
        val base = host.trimEnd('/')
        require(base.isNotBlank()) { "a fixture host is required" }
        return (1..Mechanics.Conformance.zap_count).map { number ->
            val hls = number % 2 == 0
            TestChannel(
                number = number,
                name = "Fixture " + number,
                url = base + if (hls) HLS_PATH else TS_PATH,
                format = if (hls) StreamFormat.HLS else StreamFormat.MPEG_TS,
            )
        }
    }

    /**
     * Resolve the launch-extra directory. Any unrecognised name still resolves to the one
     * documented deterministic list, because the harness must never depend on a name the app
     * silently ignored; the accepted name is documented in docs/TEST_HOOKS.md.
     */
    fun forDirectory(directory: String?, host: String = HARNESS_HOST): List<TestChannel> =
        fixture30(host)
}

/** One fixed quality preset the PROG_BLUE key cycles through. */
data class QualityPreset(
    val label: String,
    val maxWidth: Int,
    val maxHeight: Int,
)

/**
 * The fixed preset ladder, derived from the resolved budget and the mechanics constants:
 * the device ceiling first, then the 1080p and 720p pairs the contract already carries.
 * A preset can only lower the ceiling, never raise it.
 */
object QualityPresets {

    fun forProfile(profile: DeviceProfile): List<QualityPreset> {
        val ceiling = QualityPreset(
            label = "ceiling " + profile.budget.maxWidth + "x" + profile.budget.maxHeight + "@" + profile.budget.maxFps,
            maxWidth = profile.budget.maxWidth,
            maxHeight = profile.budget.maxHeight,
        )
        val presets = mutableListOf(ceiling)
        val candidates = listOf(
            "1080p" to Mechanics.Player.res_pair_1080p,
            "720p" to Mechanics.Player.res_pair_720p,
        )
        for ((label, pair) in candidates) {
            val parsed = parsePair(pair) ?: continue
            val width = minOf(parsed.first, ceiling.maxWidth)
            val height = minOf(parsed.second, ceiling.maxHeight)
            if (width <= 0 || height <= 0) continue
            if (presets.any { it.maxWidth == width && it.maxHeight == height }) continue
            presets += QualityPreset(label, width, height)
        }
        return presets
    }

    /** Parse a mechanics resolution pair such as `1920x1080`; null when it is not a pair. */
    fun parsePair(raw: String): Pair<Int, Int>? {
        val parts = raw.lowercase().split('x')
        if (parts.size != 2) return null
        val width = parts[0].trim().toIntOrNull() ?: return null
        val height = parts[1].trim().toIntOrNull() ?: return null
        if (width <= 0 || height <= 0) return null
        return width to height
    }
}

/** Digit buffer for direct channel entry (`digits 7..16` + DPAD_CENTER). */
class DirectEntry(private val maxDigits: Int) {
    private val buffer = StringBuilder()

    val text: String
        get() = buffer.toString()

    /** Append one decimal digit, or restart the buffer when it would overflow. */
    fun append(digit: Int): Boolean {
        if (digit !in 0..9) return false
        if (buffer.length >= maxDigits) buffer.clear()
        buffer.append(digit)
        return true
    }

    /** Commit the buffered number and clear it; null when nothing usable was typed. */
    fun commit(): Int? {
        val raw = buffer.toString()
        buffer.clear()
        return raw.toIntOrNull()
    }

    fun clear() {
        buffer.clear()
    }
}

/**
 * The deterministic zap/quality state: index bookkeeping only, no player and no Android type,
 * so the 30-switch sequence is unit-testable without a device.
 */
class ZapModel(
    val channels: List<TestChannel>,
    val presets: List<QualityPreset>,
) {
    init {
        require(channels.isNotEmpty()) { "a zap list cannot be empty" }
        require(presets.isNotEmpty()) { "a quality ladder cannot be empty" }
    }

    var channelIndex: Int = 0
        private set
    var presetIndex: Int = 0
        private set

    val currentChannel: TestChannel
        get() = channels[channelIndex]
    val currentPreset: QualityPreset
        get() = presets[presetIndex]

    /** CHANNEL_UP: next channel, wrapping from the last back to the first. */
    fun next(): TestChannel {
        channelIndex = (channelIndex + 1) % channels.size
        return currentChannel
    }

    /** CHANNEL_DOWN: previous channel, wrapping from the first back to the last. */
    fun previous(): TestChannel {
        channelIndex = (channelIndex - 1 + channels.size) % channels.size
        return currentChannel
    }

    /** Direct entry: select by the channel number, not by zero-based index. */
    fun select(number: Int): TestChannel? {
        val index = channels.indexOfFirst { it.number == number }
        if (index < 0) return null
        channelIndex = index
        return currentChannel
    }

    /** PROG_BLUE: cycle the fixed quality presets. */
    fun cycleQuality(): QualityPreset {
        presetIndex = (presetIndex + 1) % presets.size
        return currentPreset
    }

    /** Number of digits a channel number can take, so direct entry cannot overflow it. */
    val directEntryDigits: Int
        get() = channels.maxOf { it.number.toString().length }
}
