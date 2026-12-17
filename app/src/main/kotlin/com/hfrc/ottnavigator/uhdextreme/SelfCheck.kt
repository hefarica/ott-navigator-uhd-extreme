package com.hfrc.ottnavigator.uhdextreme

import com.hfrc.ottnavigator.uhdextreme.compat.AudioEncoding
import com.hfrc.ottnavigator.uhdextreme.compat.AudioSinkFacts
import com.hfrc.ottnavigator.uhdextreme.compat.CompatibilityPolicy
import com.hfrc.ottnavigator.uhdextreme.compat.DecodeFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.compat.SettingsGate
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalFacts
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalPolicy
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalSource
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import com.hfrc.ottnavigator.uhdextreme.compat.VideoCodecFacts
import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import com.hfrc.ottnavigator.uhdextreme.playback.DirectEntry
import com.hfrc.ottnavigator.uhdextreme.playback.FixtureChannels
import com.hfrc.ottnavigator.uhdextreme.playback.KeyAction
import com.hfrc.ottnavigator.uhdextreme.playback.KeyMapping
import com.hfrc.ottnavigator.uhdextreme.playback.QualityPresets
import com.hfrc.ottnavigator.uhdextreme.playback.StatsJson
import com.hfrc.ottnavigator.uhdextreme.playback.TestHooks
import com.hfrc.ottnavigator.uhdextreme.playback.ThermalGovernor
import com.hfrc.ottnavigator.uhdextreme.playback.ZapModel
import com.hfrc.ottnavigator.uhdextreme.profile.ProfileCodec
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsModel
import com.hfrc.ottnavigator.uhdextreme.player.PlayerState

/**
 * Executed invariants for the pure half of the application slice.
 *
 * `:app` has no JUnit `testImplementation` dependency, so these checks are compiled into the
 * debug app and can be executed two ways without touching Gradle:
 * - `java com.hfrc.ottnavigator.uhdextreme.SelfCheckKt` against the compiled debug classes
 *   (the exact command is in docs/TEST_HOOKS.md), and
 * - automatically on a debuggable launch, where the result is shown on the profile screen and
 *   logged under `UHDSELFCHECK` (never under `UHDSTATS`, whose parser expects JSON).
 *
 * They are the mutating proof that a disabled capability cannot be switched on, plus the zap,
 * thermal, persistence and key-map arithmetic. Nothing here touches Android.
 */
object SelfCheck {

    /** Run every invariant; returns one line per check (`PASS ...` / `FAIL ...`). */
    fun run(): List<String> {
        val lines = mutableListOf<String>()
        val add: (String) -> Unit = { lines += it }
        try {
            checkGatewayRefusals(add)
            checkZapContract(add)
            checkStatsJson(add)
            checkThermalCheckpoint(add)
            checkProfileCodec(add)
            checkTestHooks(add)
        } catch (t: Throwable) {
            lines += "FAIL threw " + t.javaClass.simpleName + ": " + (t.message ?: "no detail")
        }
        return lines
    }

    /** A one-line verdict for the UI: null when this is a release build. */
    fun summaryIfDebug(debuggable: Boolean): String? {
        if (!debuggable) return null
        val lines = run()
        val failures = lines.count { it.startsWith("FAIL") }
        return if (failures == 0) {
            "self-check PASS (" + lines.size + " invariants)"
        } else {
            "self-check FAIL (" + failures + " of " + lines.size + ")"
        }
    }

    // ------------------------------------------------------------------ checks

    private fun checkGatewayRefusals(add: (String) -> Unit) {
        fun check(name: String, condition: Boolean, detail: String = "") {
            add((if (condition) "PASS " else "FAIL ") + name + if (detail.isEmpty()) "" else " :: " + detail)
        }
        val profile = twoGigabyteProfile()
        val model = SettingsModel()
        val refused = listOf(
            SettingsGate.TUNNELED_PLAYBACK,
            SettingsGate.ML_CHAIN_X4,
            SettingsGate.ML_MODEL_REAL_ESRGAN_X4,
            SettingsGate.RESOLUTION_6K,
            SettingsGate.AUDIO_PASSTHROUGH_ATMOS,
        )
        for (id in refused) {
            val before = model.value(id)
            val mutation = model.setToggle(id, true, profile)
            check(
                "gate refuses " + id,
                !mutation.accepted && model.value(id) == before && !model.effectiveOn(id, profile),
                mutation.reason ?: "no reason",
            )
        }
        // A stale persisted true must be forced off, not merely hidden.
        val stale = SettingsModel()
        stale.load(mapOf(SettingsGate.ML_CHAIN_X4 to "true"))
        val changed = stale.sanitize(profile)
        check(
            "sanitize forces refused toggles off",
            changed[SettingsGate.ML_CHAIN_X4] == "false" && !stale.isOn(SettingsGate.ML_CHAIN_X4),
            changed.toString(),
        )
        // The Xiaomi quirk profile refuses KEY_OPERATING_RATE and tunnel explicitly.
        val xiaomi = xiaomiProfile()
        val xiaomiModel = SettingsModel()
        val rate = xiaomiModel.setToggle(SettingsGate.OPERATING_RATE, true, xiaomi)
        val tunnel = xiaomiModel.setToggle(SettingsGate.TUNNELED_PLAYBACK, true, xiaomi)
        check("xiaomi refuses KEY_OPERATING_RATE", !rate.accepted, rate.reason ?: "")
        check("xiaomi refuses tunneled playback", !tunnel.accepted, tunnel.reason ?: "")
        // A supported toggle still works, otherwise the gate would be a wall.
        val supported = model.setToggle(SettingsGate.SHARPEN_CHAIN_CAS, true, profile)
        check("supported toggle still accepted", supported.accepted, supported.reason ?: "")
        // The debug snapshot the harness hashes must be byte-stable for the same profile.
        val snapshotA = model.snapshotJson(profile)
        val snapshotB = model.snapshotJson(profile)
        check(
            "settings snapshot is deterministic",
            snapshotA == snapshotB && snapshotA.contains("\"probeVersion\":1") &&
                snapshotA.contains("\"ml_chain_x4\":\"true\"") &&
                !snapshotA.contains("\"supported\"") && !snapshotA.contains("\"at\""),
            snapshotA.take(80),
        )
    }

    private fun checkZapContract(add: (String) -> Unit) {
        fun check(name: String, condition: Boolean, detail: String = "") {
            add((if (condition) "PASS " else "FAIL ") + name + if (detail.isEmpty()) "" else " :: " + detail)
        }
        val channels = FixtureChannels.fixture30()
        check(
            "fixture-30 has the contract count",
            channels.size == Mechanics.Conformance.zap_count,
            channels.size.toString(),
        )
        check("fixture-30 numbers are 1..30", channels.first().number == 1 &&
            channels.last().number == Mechanics.Conformance.zap_count)
        check(
            "fixture-30 covers TS and HLS",
            channels.any { it.format == com.hfrc.ottnavigator.uhdextreme.player.StreamFormat.MPEG_TS } &&
                channels.any { it.format == com.hfrc.ottnavigator.uhdextreme.player.StreamFormat.HLS },
        )
        val presets = QualityPresets.forProfile(twoGigabyteProfile())
        check("quality ladder is not empty", presets.isNotEmpty(), presets.joinToString { it.label })
        check(
            "every preset stays under the ceiling",
            presets.all { it.maxWidth <= 1920 && it.maxHeight <= 1080 },
        )
        val zap = ZapModel(channels, presets)
        check("zap starts at channel 1", zap.currentChannel.number == 1)
        var wrapped = true
        for (i in 1 until channels.size) {
            val next = zap.next()
            if (next.number != i + 1) wrapped = false
        }
        check("zap next walks 1..30", wrapped)
        check("zap next wraps 30 -> 1", zap.next().number == 1)
        check("zap previous wraps 1 -> 30", zap.previous().number == Mechanics.Conformance.zap_count)
        check("zap direct select 17", zap.select(17)?.number == 17)
        check("zap direct select out of range is refused", zap.select(99) == null)
        val entry = DirectEntry(zap.directEntryDigits)
        entry.append(1)
        entry.append(2)
        check("direct entry reads 12", entry.commit() == 12)
        check("direct entry clears after commit", entry.commit() == null)
        // 30 rapid quality cycles never escape the ladder.
        val cycle = ZapModel(channels, presets)
        var inRange = true
        repeat(Mechanics.Conformance.zap_count) {
            val preset = cycle.cycleQuality()
            if (preset !in presets) inRange = false
        }
        check("30 quality cycles stay in the ladder", inRange)
    }

    private fun checkStatsJson(add: (String) -> Unit) {
        fun check(name: String, condition: Boolean, detail: String = "") {
            add((if (condition) "PASS " else "FAIL ") + name + if (detail.isEmpty()) "" else " :: " + detail)
        }
        val json = StatsJson.line(
            droppedFrames = 12,
            thermalStatus = ThermalStatus.MODERATE,
            bufferMs = 4321,
            playerState = PlayerState.PLAYING,
            rssMb = 210,
            rung = 1,
            codecMime = "video/avc",
        )
        check("stats json is one line", !json.contains('\n') && json.startsWith("{") && json.endsWith("}"))
        for (key in listOf(
            "droppedFrames", "thermalStatus", "bufferMs", "playerState", "rssMb", "rung", "codecMime",
        )) {
            check("stats json has " + key, json.contains("\"" + key + "\""))
        }
        check("stats json values are present", json.contains("\"droppedFrames\":12") &&
            json.contains("\"bufferMs\":4321") && json.contains("\"rssMb\":210") &&
            json.contains("\"rung\":1") && json.contains("\"playerState\":\"PLAYING\""))
        val escaped = StatsJson.line(1, ThermalStatus.NONE, 0, PlayerState.IDLE, 0, 0, "a\"b")
        check("stats json escapes quotes", escaped.contains("a\\\"b"), escaped)
    }

    private fun checkThermalCheckpoint(add: (String) -> Unit) {
        fun check(name: String, condition: Boolean, detail: String = "") {
            add((if (condition) "PASS " else "FAIL ") + name + if (detail.isEmpty()) "" else " :: " + detail)
        }
        val policy = ThermalPolicy(
            ceiling = ThermalStatus.SEVERE,
            stepDownSeconds = Mechanics.Thermal.severe_stepdown_seconds,
            stepDownRungs = Mechanics.Thermal.severe_stepdown_rungs,
            usesApi28Proxy = false,
        )
        val governor = ThermalGovernor(policy, presetCount = 3)
        check("thermal starts at ceiling rung", governor.onTick(0L, ThermalStatus.NONE).rung == 0)
        check("thermal holds before the window", governor.onTick(0L, ThermalStatus.SEVERE).rung == 0)
        val before = Mechanics.Thermal.severe_stepdown_seconds.toLong() * 1000L - 1L
        check("thermal holds just before 90 s", governor.onTick(before, ThermalStatus.SEVERE).rung == 0)
        val at = Mechanics.Thermal.severe_stepdown_seconds.toLong() * 1000L
        val stepped = governor.onTick(at, ThermalStatus.SEVERE)
        check("thermal steps one rung at 90 s", stepped.changed && stepped.rung == 1, stepped.reason ?: "")
        val cleanStart = at + 1L
        governor.onTick(cleanStart, ThermalStatus.NONE)
        val justBefore = cleanStart + Mechanics.Director.recovery_clean.toLong() * 1000L - 1L
        check("thermal holds recovery before the clean window", governor.onTick(justBefore, ThermalStatus.NONE).rung == 1)
        val recovered = governor.onTick(
            cleanStart + Mechanics.Director.recovery_clean.toLong() * 1000L,
            ThermalStatus.NONE,
        )
        check("thermal recovers one rung after clean window", recovered.changed && recovered.rung == 0, recovered.reason ?: "")
        val manual = governor.cycleManual()
        check("manual quality cycle moves one rung", manual == 1, manual.toString())
        val noRule = ThermalGovernor(ThermalPolicy(ThermalStatus.SEVERE, null, null, false), 3)
        check(
            "a profile without a step-down rule never steps down",
            noRule.onTick(0L, ThermalStatus.SEVERE).rung == 0 &&
                noRule.onTick(500_000L, ThermalStatus.SEVERE).rung == 0,
        )
    }

    private fun checkProfileCodec(add: (String) -> Unit) {
        fun check(name: String, condition: Boolean, detail: String = "") {
            add((if (condition) "PASS " else "FAIL ") + name + if (detail.isEmpty()) "" else " :: " + detail)
        }
        val facts = xiaomiFacts()
        val encoded = ProfileCodec.encode(facts)
        val decoded = ProfileCodec.decode(encoded)
        check("profile codec round-trips", decoded == facts, if (decoded == null) "null" else "ok")
        check("profile codec rejects garbage", ProfileCodec.decode("not a profile") == null)
        val moved = facts.copy(
            availableRamMb = 777,
            thermal = ThermalFacts(status = ThermalStatus.SEVERE, source = ThermalSource.PLATFORM_STATUS),
        )
        check(
            "fingerprint ignores volatile facts",
            ProfileCodec.fingerprint(facts) == ProfileCodec.fingerprint(moved),
        )
        val different = facts.copy(model = facts.model + "-other")
        check(
            "fingerprint tracks a stable fact",
            ProfileCodec.fingerprint(facts) != ProfileCodec.fingerprint(different),
        )
    }

    private fun checkTestHooks(add: (String) -> Unit) {
        fun check(name: String, condition: Boolean, detail: String = "") {
            add((if (condition) "PASS " else "FAIL ") + name + if (detail.isEmpty()) "" else " :: " + detail)
        }
        check("format extra hls", TestHooks.formatFromName("hls") == com.hfrc.ottnavigator.uhdextreme.player.StreamFormat.HLS)
        check("format extra ts", TestHooks.formatFromName("ts") == com.hfrc.ottnavigator.uhdextreme.player.StreamFormat.MPEG_TS)
        check("format extra rejects junk", TestHooks.formatFromName("flv") == null)
        val play = TestHooks.parseDebugCommand("play", "http://192.168.1.3:18080/live.m3u8", null)
        check(
            "debug play infers hls",
            play is TestHooks.DebugCommand.Play &&
                play.format == com.hfrc.ottnavigator.uhdextreme.player.StreamFormat.HLS,
        )
        check("debug play needs a url", TestHooks.parseDebugCommand("play", "  ", null) == null)
        check("debug zap parses", TestHooks.parseDebugCommand("zap", null, null) is TestHooks.DebugCommand.Zap)
        check("debug quit parses", TestHooks.parseDebugCommand("quit", null, null) is TestHooks.DebugCommand.Quit)
        check("debug unknown is rejected", TestHooks.parseDebugCommand("reboot", null, null) == null)
        check("key 166 is next", KeyMapping.decode(166) is KeyAction.Next)
        check("key 167 is previous", KeyMapping.decode(167) is KeyAction.Previous)
        check("key 186 is quality", KeyMapping.decode(186) is KeyAction.CycleQuality)
        check("key 23 is commit", KeyMapping.decode(23) is KeyAction.Commit)
        var digitsOk = true
        for (digit in 0..9) {
            val action = KeyMapping.decode(7 + digit)
            if (action !is KeyAction.Digit || action.value != digit) digitsOk = false
        }
        check("keys 7..16 map 0..9", digitsOk)
        check("key 6 is not a digit", KeyMapping.decode(6) == null)
    }

    // ------------------------------------------------------------------ fixtures

    private fun twoGigabyteProfile(): DeviceProfile = CompatibilityPolicy.profile(twoGigabyteFacts())

    private fun twoGigabyteFacts(): DeviceFacts = DeviceFacts(
        sdkInt = 30,
        manufacturer = "Test",
        model = "2G Test Box",
        isTelevision = true,
        totalRamMb = 1997,
        availableRamMb = 900,
        gmsPresent = false,
        decode = DecodeFacts(
            hevc = true,
            av1 = false,
            maxWidth = 1920,
            maxHeight = 1080,
            maxFps = 60,
            codecs = listOf(
                VideoCodecFacts(
                    mime = "video/hevc",
                    maxWidth = 1920,
                    maxHeight = 1080,
                    maxFps = 60,
                    hdr10 = false,
                    hlg = false,
                    dolbyVision = false,
                    maxSupportedInstances = 1,
                ),
            ),
        ),
        thermal = ThermalFacts(status = ThermalStatus.NONE, source = ThermalSource.PLATFORM_STATUS),
        audio = AudioSinkFacts(announced = setOf(AudioEncoding.AC3), passthroughAllowed = true),
        memoryClassMb = 192,
        displayWidthPx = 1920,
        displayHeightPx = 1080,
        wideColorGamut = false,
        device = "test2gb",
        abi = "arm64-v8a",
    )

    private fun xiaomiProfile(): DeviceProfile = CompatibilityPolicy.profile(xiaomiFacts())

    private fun xiaomiFacts(): DeviceFacts = DeviceFacts(
        sdkInt = 30,
        manufacturer = "Xiaomi",
        model = "MiTV-AFMU1",
        isTelevision = true,
        totalRamMb = 1997,
        availableRamMb = 900,
        gmsPresent = true,
        decode = DecodeFacts(
            hevc = true,
            av1 = false,
            maxWidth = 3840,
            maxHeight = 2160,
            maxFps = 60,
            codecs = listOf(
                VideoCodecFacts(
                    mime = "video/hevc",
                    maxWidth = 3840,
                    maxHeight = 2160,
                    maxFps = 60,
                    hdr10 = true,
                    hlg = false,
                    dolbyVision = false,
                    maxSupportedInstances = 1,
                ),
            ),
        ),
        thermal = ThermalFacts(
            status = ThermalStatus.NONE,
            source = ThermalSource.PLATFORM_STATUS,
            headroomCelsius = 40,
        ),
        audio = AudioSinkFacts(announced = setOf(AudioEncoding.AC3, AudioEncoding.E_AC3), passthroughAllowed = true),
        memoryClassMb = 256,
        displayWidthPx = 3840,
        displayHeightPx = 2160,
        wideColorGamut = true,
        device = "mitv-afmu1",
        abi = "arm64-v8a",
    )

    /** Console entry point: `java com.hfrc.ottnavigator.uhdextreme.SelfCheckKt`. */
    @JvmStatic
    fun main(args: Array<String>) {
        val lines = run()
        for (line in lines) println(line)
        val failures = lines.count { it.startsWith("FAIL") }
        println(if (failures == 0) "SELFCHECK PASS (" + lines.size + ")" else "SELFCHECK FAIL (" + failures + ")")
    }
}
