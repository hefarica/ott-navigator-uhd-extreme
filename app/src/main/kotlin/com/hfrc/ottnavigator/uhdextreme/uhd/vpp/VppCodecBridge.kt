package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import android.media.MediaFormat
import android.os.Build
import androidx.annotation.DoNotInline
import androidx.annotation.RequiresApi
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

internal fun Format?.vppSignal(): Signal = VppQualityEngine.signal(
    this?.sampleMimeType,
    this?.codecs,
    when (this?.colorInfo?.colorTransfer) {
        C.COLOR_TRANSFER_ST2084, C.COLOR_TRANSFER_HLG -> Signal.HDR
        C.COLOR_TRANSFER_SDR -> Signal.SDR
        else -> Signal.UNKNOWN
    },
    this?.colorInfo?.hdrStaticInfo != null,
)

/**
 * Only a user-initiated local trial can arm one exact, clear SDR format. The codec thread
 * consumes the ticket once. Never mutate the shared configuration or retry a failed profile.
 */
internal class VppCodecBridge {
    private class Ticket(val format: Format, val profileId: String)
    private val pending = AtomicReference<Ticket?>()
    @Volatile var state = "IDLE"
        private set

    fun arm(format: Format, id: String) {
        state = "ARMED"
        pending.set(Ticket(format, id))
    }

    fun cancel() {
        pending.set(null)
        state = "IDLE"
    }

    fun wrap(factory: MediaCodecAdapter.Factory): MediaCodecAdapter.Factory {
        if (Build.VERSION.SDK_INT < 36) return factory
        return MediaCodecAdapter.Factory { config ->
            if (config.format.sampleMimeType?.startsWith("video/") != true) {
                return@Factory factory.createAdapter(config)
            }
            val ticket = pending.getAndSet(null)
            if (ticket == null) {
                val codec = factory.createAdapter(config)
                state = "DEFAULT_CODEC"
                return@Factory codec
            }
            if (config.crypto != null || config.format.drmInitData != null ||
                config.format != ticket.format || config.format.vppSignal() != Signal.SDR ||
                config.mediaFormat.containsKey(MediaFormat.KEY_PICTURE_PROFILE_ID)
            ) {
                state = "FORMAT_REFUSED"
                return@Factory factory.createAdapter(config)
            }
            val profiled = try {
                Api36.create(factory, config, ticket.profileId)
            } catch (_: IOException) {
                null
            } catch (_: RuntimeException) {
                null
            } catch (_: LinkageError) {
                null
            }
            if (profiled != null) {
                state = "CONFIGURED"
                profiled
            } else {
                state = "REFUSED"
                factory.createAdapter(config)
            }
        }
    }

    @RequiresApi(36)
    private object Api36 {
        @DoNotInline
        fun create(
            factory: MediaCodecAdapter.Factory,
            config: MediaCodecAdapter.Configuration,
            id: String,
        ): MediaCodecAdapter {
            val copy = MediaFormat(config.mediaFormat)
            copy.setString(MediaFormat.KEY_PICTURE_PROFILE_ID, id)
            return factory.createAdapter(
                MediaCodecAdapter.Configuration.createForVideoDecoding(
                    config.codecInfo, copy, config.format, config.surface, config.crypto,
                ),
            )
        }
    }
}
