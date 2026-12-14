package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import android.content.Context
import android.media.quality.ActiveProcessingPicture
import android.media.quality.MediaQualityContract.PictureQuality
import android.media.quality.MediaQualityManager
import android.media.quality.ParameterCapability
import android.media.quality.PictureProfile
import android.os.Build
import androidx.annotation.DoNotInline
import androidx.annotation.RequiresApi
import java.util.concurrent.atomic.AtomicReference
import java.util.function.Consumer

internal data class MqfProfile(val id: String, val name: String, val type: Int)

internal data class MqfFacts(
    val status: String,
    val keys: Map<String, String> = emptyMap(),
    val profiles: List<MqfProfile> = emptyList(),
)

/** Read-only MQF discovery. Profile IDs are opaque and valid only as returned by this device. */
internal object MqfProbe {
    /** Run on a worker. Both queries may involve the vendor's media quality service. */
    fun read(context: Context): MqfFacts {
        if (Build.VERSION.SDK_INT < 36) return MqfFacts("API_LT_36")
        return query { MqfApi36.read(context) }.getOrElse { MqfFacts(it.status()) }
    }

    /**
     * Start and release on main. A match means that MQF reports this profile for app-owned
     * content. It cannot establish the physical display result or identify a particular codec.
     * No callback (including no listener) leaves the active state unknown.
     */
    fun observe(context: Context, requestedId: String, onActive: (Boolean) -> Unit): (() -> Unit)? {
        if (Build.VERSION.SDK_INT < 36 || requestedId.isBlank()) return null
        return query { MqfApi36.observe(context, requestedId, onActive) }.getOrNull()
    }
}

// Keep framework types and java.util.function out of the entry points loaded on API 23.
@RequiresApi(36)
private object MqfApi36 {
    private val names = listOf(
        PictureQuality.PARAMETER_SHARPNESS,
        PictureQuality.PARAMETER_NOISE_REDUCTION,
        PictureQuality.PARAMETER_MPEG_NOISE_REDUCTION,
        PictureQuality.PARAMETER_DECONTOUR,
        PictureQuality.PARAMETER_DYNAMIC_LUMA_CONTROL,
        PictureQuality.PARAMETER_BRIGHTNESS,
        PictureQuality.PARAMETER_CONTRAST,
        PictureQuality.PARAMETER_SATURATION,
        PictureQuality.PARAMETER_AUTO_PICTURE_QUALITY_ENABLED,
        PictureQuality.PARAMETER_AUTO_SUPER_RESOLUTION_ENABLED,
    )

    @DoNotInline
    fun read(context: Context): MqfFacts {
        val manager = context.getSystemService(MediaQualityManager::class.java)
            ?: return MqfFacts("NO_SERVICE")
        val keys = query {
            val byName = manager.getParameterCapabilities(names.toMutableList()).associateBy { it.parameterName }
            names.associateWith { name ->
                val cap = byName[name] ?: return@associateWith "MISSING"
                query { describe(cap) }.getOrElse { it.status() }
            }
        }
        val profiles = query {
            manager.getAvailablePictureProfiles(null).mapNotNull { profile ->
                val id = profile.profileId ?: return@mapNotNull null
                if (id.isBlank() || id.any { it.isISOControl() }) return@mapNotNull null
                val type = profile.profileType
                if (type != PictureProfile.TYPE_SYSTEM && type != PictureProfile.TYPE_APPLICATION) {
                    return@mapNotNull null
                }
                val label = profile.name.take(80).filterNot { it.isISOControl() }.trim()
                if (label.isEmpty()) return@mapNotNull null
                MqfProfile(id, label, type)
            }.distinctBy { it.id }
        }
        val status = when {
            keys.isSuccess && profiles.isSuccess -> "AVAILABLE"
            keys.isSuccess || profiles.isSuccess -> "PARTIAL"
            keys.exceptionOrNull() is SecurityException || profiles.exceptionOrNull() is SecurityException -> "DENIED"
            else -> "UNAVAILABLE"
        }
        return MqfFacts(
            status,
            keys.getOrElse { error -> names.associateWith { error.status() } },
            profiles.getOrDefault(emptyList()),
        )
    }

    @DoNotInline
    fun observe(context: Context, requestedId: String, onActive: (Boolean) -> Unit): (() -> Unit)? {
        val manager = context.getSystemService(MediaQualityManager::class.java) ?: return null
        val callback = AtomicReference<((Boolean) -> Unit)?>(onActive)
        val listener = Consumer<MutableList<ActiveProcessingPicture>> { active ->
            callback.get()?.invoke(active.any { it.profileId == requestedId })
        }
        val release: () -> Unit = {
            // Drop the session reference first, including when binder removal fails or an
            // event is already queued for delivery on the main executor.
            if (callback.getAndSet(null) != null) {
                query { manager.removeActiveProcessingPictureListener(listener) }
            }
        }
        if (query { manager.addActiveProcessingPictureListener(context.mainExecutor, listener) }.isFailure) {
            release()
            return null
        }
        return release
    }

    // The bundle contains a mixture of numeric, string and array values. A typed getter
    // for the wrong kind would silently manufacture a zero or an empty set of options.
    @Suppress("DEPRECATION")
    private fun describe(cap: ParameterCapability): String {
        if (!cap.isSupported) return "UNSUPPORTED"
        val type = when (cap.parameterType) {
            ParameterCapability.TYPE_INT -> "int"
            ParameterCapability.TYPE_LONG -> "long"
            ParameterCapability.TYPE_DOUBLE -> "double"
            ParameterCapability.TYPE_STRING -> "string"
            else -> "unknown"
        }
        val data = cap.capabilities
        return buildString {
            append("SUPPORTED ").append(type)
            fun field(key: String, label: String) {
                if (data.containsKey(key)) append(' ').append(label).append('=').append(value(data.get(key)))
            }
            field(ParameterCapability.CAPABILITY_MIN, "min")
            field(ParameterCapability.CAPABILITY_MAX, "max")
            field(ParameterCapability.CAPABILITY_DEFAULT, "default")
            field(ParameterCapability.CAPABILITY_ENUM, "enum")
        }.take(160)
    }

    private fun value(raw: Any?): String {
        val options = when (raw) {
            is Array<*> -> raw.asList()
            is IntArray -> raw.asList()
            is LongArray -> raw.asList()
            is DoubleArray -> raw.asList()
            is FloatArray -> raw.asList()
            is List<*> -> raw
            else -> return scalar(raw)
        }
        return options.joinToString(",", "[", "]", limit = 8, transform = ::scalar)
    }

    private fun scalar(raw: Any?): String = when (raw) {
        is Number, is Boolean -> raw.toString().take(24)
        is String -> raw.take(24).filter { it.isLetterOrDigit() || it in "._- " }.ifBlank { "?" }
        else -> "?"
    }
}

private fun Throwable.status() = if (this is SecurityException) "DENIED" else "UNAVAILABLE"

private inline fun <T> query(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: RuntimeException) {
    Result.failure(e)
} catch (e: LinkageError) {
    // Some firmware builds report the SDK level without implementing the whole optional API.
    Result.failure(e)
}
