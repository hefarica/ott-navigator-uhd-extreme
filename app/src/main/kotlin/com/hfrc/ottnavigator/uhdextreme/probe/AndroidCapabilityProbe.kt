package com.hfrc.ottnavigator.uhdextreme.probe

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.util.DisplayMetrics
import android.view.WindowManager
import com.hfrc.ottnavigator.uhdextreme.compat.AudioEncoding
import com.hfrc.ottnavigator.uhdextreme.compat.AudioSinkFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DecodeFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceFacts
import com.hfrc.ottnavigator.uhdextreme.compat.ProbeFailure
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalFacts
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalSource
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import com.hfrc.ottnavigator.uhdextreme.compat.VideoCodecFacts
import com.hfrc.ottnavigator.uhdextreme.compat.VideoMime
import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/**
 * What one probe pass measured.
 *
 * @property facts the immutable facts the compatibility policy resolves.
 * @property fireOsName `ro.build.version.name` when the device exposes it (Fire OS), else null.
 * @property evidence the human-readable rows the profile screen shows and a reviewer can check.
 * @property requestedLargeHeap whether the probe evidence argued for `android:largeHeap`. The
 *   manifest does not request it: the per-app memory class plus the mechanics cache budget fit the
 *   RSS ceiling, and a large heap would only hide leaks the 350 MB gate must see.
 */
data class ProbeResult(
    val facts: DeviceFacts,
    val fireOsName: String?,
    val evidence: List<String>,
    val requestedLargeHeap: Boolean,
)

/**
 * The Android side of the probe: reads only platform APIs and measures, never a model-name
 * ceiling. The compatibility decisions live in `:core:compat`; this class just reports facts.
 *
 * Every step is isolated: a failing audio or thermal read leaves that fact unmeasured (`null`),
 * while a failing codec-list or memory read is a real [ProbeFailure], which forces the
 * conservative profile downstream.
 */
class AndroidCapabilityProbe(private val context: Context) {

    fun probe(): ProbeResult {
        val failures = mutableListOf<ProbeFailure>()
        val evidence = mutableListOf<String>()

        val sdk = Build.VERSION.SDK_INT
        val manufacturer = Build.MANUFACTURER ?: ""
        val model = Build.MODEL ?: ""
        val device = Build.DEVICE ?: "unknown"
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
        evidence += "build: manufacturer=" + manufacturer + " model=" + model +
            " device=" + device + " abi=" + abi + " sdk=" + sdk

        val fireOsName = readSystemProperty("ro.build.version.name")
        if (fireOsName != null) evidence += "fireos: ro.build.version.name=" + fireOsName
        val amazon = manufacturer.equals("Amazon", ignoreCase = true) ||
            model.startsWith("AFT", ignoreCase = true)
        evidence += "fireos: amazon_identity=" + amazon + " ro.build.version.name=" + (fireOsName ?: "<absent>")

        val television = isTelevision()
        evidence += "television: ui_mode_or_leanback=" + television

        val display = readDisplay()
        evidence += "display: " + (display.widthPx ?: 0) + "x" + (display.heightPx ?: 0) +
            " wideColor=" + (display.wideColorGamut?.toString() ?: "<unmeasured>")

        val gmsPresent = detectGms()
        evidence += "gms: installed=" + (gmsPresent?.toString() ?: "<unmeasured>")

        val memory = readMemory()
        var memoryClassMb: Int? = null
        var availableRamMb: Int? = null
        var totalRamMb = 0
        if (memory == null) {
            failures += ProbeFailure("activity-manager", "MemoryInfo could not be read")
            evidence += "memory: <unreadable>"
        } else {
            totalRamMb = memory.totalRamMb
            availableRamMb = memory.availableRamMb
            memoryClassMb = memory.memoryClassMb
            evidence += "memory: totalMb=" + memory.totalRamMb + " availableMb=" + memory.availableRamMb +
                " memoryClassMb=" + memory.memoryClassMb + " runtimeMaxMb=" + memory.runtimeMaxMb +
                " largeHeapRecommended=" + memory.largeHeapRecommended
        }

        val decode = readDecode(failures, evidence)
        val audio = readAudio(evidence)
        val thermal = readThermal(evidence)

        val facts = DeviceFacts(
            sdkInt = sdk,
            manufacturer = manufacturer,
            model = model,
            isTelevision = television,
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            gmsPresent = gmsPresent,
            decode = decode,
            thermal = thermal,
            audio = audio,
            memoryClassMb = memoryClassMb,
            displayWidthPx = display.widthPx,
            displayHeightPx = display.heightPx,
            wideColorGamut = display.wideColorGamut,
            device = device,
            abi = abi,
            probeFailures = failures,
        )
        val coherence = facts.coherence()
        evidence += "coherence: coherent=" + coherence.coherent + " findings=" + coherence.findings.size
        for (finding in coherence.findings) evidence += "coherence: " + finding

        return ProbeResult(
            facts = facts,
            fireOsName = fireOsName,
            evidence = evidence,
            requestedLargeHeap = memory?.largeHeapRecommended ?: false,
        )
    }

    // ------------------------------------------------------------------ memory / display

    private data class MemoryReading(
        val totalRamMb: Int,
        val availableRamMb: Int,
        val memoryClassMb: Int,
        val runtimeMaxMb: Int,
        val largeHeapRecommended: Boolean,
    )

    private fun readMemory(): MemoryReading? {
        return try {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return null
            val info = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(info)
            val totalMb = (info.totalMem / Mechanics.Budget.bytes_per_megabyte).toInt()
            val availableMb = (info.availMem / Mechanics.Budget.bytes_per_megabyte).toInt()
            val runtimeMaxMb = (Runtime.getRuntime().maxMemory() / Mechanics.Budget.bytes_per_megabyte).toInt()
            // A large heap is recommended only when the runtime ceiling the platform granted is
            // below the per-app memory class the platform advertises; on the two sticks the
            // granted heap already exceeds the media cache budget.
            val largeHeap = runtimeMaxMb < manager.memoryClass
            MemoryReading(totalMb, availableMb, manager.memoryClass, runtimeMaxMb, largeHeap)
        } catch (t: Throwable) {
            null
        }
    }

    private data class DisplayReading(
        val widthPx: Int?,
        val heightPx: Int?,
        val wideColorGamut: Boolean?,
    )

    @Suppress("DEPRECATION")
    private fun readDisplay(): DisplayReading {
        return try {
            val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                ?: return DisplayReading(null, null, null)
            val display = windowManager.defaultDisplay ?: return DisplayReading(null, null, null)
            val metrics = DisplayMetrics()
            display.getRealMetrics(metrics)
            val wide = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) display.isWideColorGamut else null
            } catch (t: Throwable) {
                null
            }
            DisplayReading(metrics.widthPixels, metrics.heightPixels, wide)
        } catch (t: Throwable) {
            DisplayReading(null, null, null)
        }
    }

    private fun isTelevision(): Boolean {
        return try {
            val uiMode = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
            val televisionMode = uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
            val leanback = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
            televisionMode || leanback
        } catch (t: Throwable) {
            false
        }
    }

    private fun detectGms(): Boolean? {
        return try {
            context.packageManager.getPackageInfo(GMS_PACKAGE, 0)
            true
        } catch (t: PackageManager.NameNotFoundException) {
            false
        } catch (t: Throwable) {
            null
        }
    }

    // ------------------------------------------------------------------ codecs

    private fun readDecode(failures: MutableList<ProbeFailure>, evidence: MutableList<String>): DecodeFacts {
        val codecs = mutableListOf<VideoCodecFacts>()
        val audioCodecCount = intArrayOf(0)
        try {
            val list = MediaCodecList(MediaCodecList.ALL_CODECS)
            for (info in list.codecInfos) {
                if (info.isEncoder) continue
                for (type in info.supportedTypes) {
                    if (type.startsWith("audio/")) {
                        audioCodecCount[0]++
                        continue
                    }
                    if (!type.startsWith("video/")) continue
                    val row = readVideoFacts(info, type) ?: continue
                    codecs += row
                }
            }
        } catch (t: Throwable) {
            failures += ProbeFailure("media-codec-list", t.javaClass.simpleName + ": " + (t.message ?: "no detail"))
            evidence += "codec: media codec list unreadable (" + t.javaClass.simpleName + ")"
            return DecodeFacts()
        }

        codecs.sortWith(
            compareBy({ it.mime.lowercase() }, { it.maxWidth }, { it.maxHeight }, { it.maxFps }),
        )
        for (row in codecs) {
            evidence += "codec: " + row.mime + " " + row.maxWidth + "x" + row.maxHeight + "@" + row.maxFps +
                " hdr10=" + row.hdr10 + " hlg=" + row.hlg + " dv=" + row.dolbyVision +
                " instances=" + (row.maxSupportedInstances?.toString() ?: "<not reported>")
        }
        evidence += "codec: audio decoder rows=" + audioCodecCount[0]
        evidence += "codec: HLG has no public CodecProfileLevel constant on Android; left unproven"

        val usable = codecs.filter { it.isUsable }
        if (usable.isEmpty()) {
            evidence += "codec: no usable video decoder row"
        }
        val hevcMime = usable.any { it.mime.equals(VideoMime.HEVC, ignoreCase = true) }
        val av1Mime = usable.any { it.mime.equals(VideoMime.AV1, ignoreCase = true) }
        return DecodeFacts(
            hevc = hevcMime,
            av1 = av1Mime,
            maxWidth = usable.maxOfOrNull { it.maxWidth },
            maxHeight = usable.maxOfOrNull { it.maxHeight },
            maxFps = usable.maxOfOrNull { it.maxFps },
            // Tunneled playback is deliberately left null: a codec advertising the tunnel feature
            // is not a probe of a working tunneled session, and the law is "no tunnel default".
            tunneled = null,
            codecs = codecs,
        )
    }

    private fun readVideoFacts(info: MediaCodecInfo, mime: String): VideoCodecFacts? {
        return try {
            val capabilities = info.getCapabilitiesForType(mime)
            val video = capabilities.videoCapabilities ?: return null
            val width = try {
                video.supportedWidths.upper
            } catch (t: Throwable) {
                0
            }
            val height = try {
                video.supportedHeights.upper
            } catch (t: Throwable) {
                0
            }
            val fps = try {
                video.supportedFrameRates.upper
            } catch (t: Throwable) {
                0
            }
            if (width <= 0 || height <= 0 || fps <= 0) return null

            var hdr10 = false
            // HLG has no public CodecProfileLevel constant on Android: the profile-level array
            // can prove HDR10/HDR10+/Dolby Vision, but an HLG claim would be invented, so it is
            // left false ("not proven") rather than guessed true. SettingsGate then disables it
            // with that reason.
            var hlg = false
            var dolbyVision = mime.equals(VideoMime.DOLBY_VISION, ignoreCase = true)
            for (profileLevel in capabilities.profileLevels) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    when (profileLevel.profile) {
                        // Added with Android 7.0 (API 24); the SDK guard keeps older devices safe.
                        MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 -> hdr10 = true
                        MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR -> hdr10 = true
                        else -> Unit
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    when (profileLevel.profile) {
                        // Added with Android 10 (API 29).
                        MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus -> hdr10 = true
                        MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10 -> hdr10 = true
                        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheStn,
                        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheSt,
                        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDtr,
                        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDer,
                        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDen,
                        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDth,
                        MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheDtb,
                        -> dolbyVision = true
                        else -> Unit
                    }
                }
            }
            val instances = try {
                capabilities.maxSupportedInstances.takeIf { it > 0 }
            } catch (t: Throwable) {
                null
            }
            VideoCodecFacts(
                mime = mime,
                maxWidth = width,
                maxHeight = height,
                maxFps = fps,
                hdr10 = hdr10,
                hlg = hlg,
                dolbyVision = dolbyVision,
                maxSupportedInstances = instances,
            )
        } catch (t: Throwable) {
            null
        }
    }

    // ------------------------------------------------------------------ audio

    private fun readAudio(evidence: MutableList<String>): AudioSinkFacts {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            evidence += "audio: audio-device enumeration needs API 23; announced=<none>"
            return AudioSinkFacts()
        }
        return try {
            val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return AudioSinkFacts()
            val devices = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val announced = LinkedHashSet<AudioEncoding>()
            var multichannel = false
            for (device in devices) {
                val encodings = try {
                    device.encodings
                } catch (t: Throwable) {
                    intArrayOf()
                }
                for (encoding in encodings) {
                    when (encoding) {
                        AudioFormat.ENCODING_AC3 -> announced += AudioEncoding.AC3
                        AudioFormat.ENCODING_E_AC3 -> announced += AudioEncoding.E_AC3
                        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                            encoding == AudioFormat.ENCODING_E_AC3_JOC
                        ) {
                            announced += AudioEncoding.ATMOS
                        }
                    }
                }
                val channels = try {
                    device.channelCounts
                } catch (t: Throwable) {
                    intArrayOf()
                }
                if (channels.any { it > STEREO_CHANNELS }) multichannel = true
            }
            if (multichannel) announced += AudioEncoding.PCM_MULTICHANNEL
            val passthrough = announced.any {
                it == AudioEncoding.AC3 || it == AudioEncoding.E_AC3 || it == AudioEncoding.ATMOS
            }
            evidence += "audio: devices=" + devices.size + " announced=" +
                announced.joinToString(",") { it.name } + " passthroughAnnounced=" + passthrough
            AudioSinkFacts(announced = announced, passthroughAllowed = passthrough)
        } catch (t: Throwable) {
            evidence += "audio: unreadable (" + t.javaClass.simpleName + ")"
            AudioSinkFacts()
        }
    }

    // ------------------------------------------------------------------ thermal

    private fun readThermal(evidence: MutableList<String>): ThermalFacts {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val raw = power?.currentThermalStatus
                if (raw != null && raw >= 0) {
                    val mapped = mapThermalStatus(raw)
                    evidence += "thermal: source=PLATFORM_STATUS status=" + mapped.name
                    return ThermalFacts(status = mapped, source = ThermalSource.PLATFORM_STATUS)
                }
            } catch (t: Throwable) {
                evidence += "thermal: platform status unreadable (" + t.javaClass.simpleName + ")"
            }
        }
        if (Build.VERSION.SDK_INT in Mechanics.Thermal.proxy_api_min..Mechanics.Thermal.proxy_api_max) {
            val tenths = readBatteryTemperatureTenths()
            if (tenths != null) {
                val celsius = tenths / TENTHS_PER_DEGREE
                val headroom = Mechanics.Director.thermal_curve_start - celsius
                evidence += "thermal: source=API28_PROXY batteryCelsius=" + celsius +
                    " headroomCelsius=" + headroom
                return ThermalFacts(
                    status = null,
                    headroomCelsius = headroom,
                    source = ThermalSource.API28_PROXY,
                    proxyCelsiusTenths = tenths,
                )
            }
        }
        evidence += "thermal: source=NONE (no platform status, no proxy reading)"
        return ThermalFacts()
    }

    private fun mapThermalStatus(raw: Int): ThermalStatus = when (raw) {
        PowerManager.THERMAL_STATUS_NONE -> ThermalStatus.NONE
        PowerManager.THERMAL_STATUS_LIGHT -> ThermalStatus.LIGHT
        PowerManager.THERMAL_STATUS_MODERATE -> ThermalStatus.MODERATE
        PowerManager.THERMAL_STATUS_SEVERE -> ThermalStatus.SEVERE
        PowerManager.THERMAL_STATUS_CRITICAL -> ThermalStatus.CRITICAL
        PowerManager.THERMAL_STATUS_EMERGENCY -> ThermalStatus.EMERGENCY
        PowerManager.THERMAL_STATUS_SHUTDOWN -> ThermalStatus.SHUTDOWN
        else -> ThermalStatus.NONE
    }

    private fun readBatteryTemperatureTenths(): Int? {
        return try {
            val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val raw = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: return null
            if (raw == Int.MIN_VALUE) null else raw
        } catch (t: Throwable) {
            null
        }
    }

    // ------------------------------------------------------------------ system property

    private fun readSystemProperty(name: String): String? {
        return try {
            val systemProperties = Class.forName("android.os.SystemProperties")
            val get = systemProperties.getMethod("get", String::class.java)
            val value = get.invoke(null, name) as? String
            if (value.isNullOrBlank()) null else value
        } catch (t: Throwable) {
            null
        }
    }

    private companion object {
        const val GMS_PACKAGE: String = "com.google.android.gms"

        /** Android reports channel counts; 2 is stereo and needs no media constant. */
        const val STEREO_CHANNELS: Int = 2

        /** BatteryManager's temperature extra is in tenths of a degree Celsius. */
        const val TENTHS_PER_DEGREE: Int = 10
    }
}
