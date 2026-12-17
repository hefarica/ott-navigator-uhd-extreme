package com.hfrc.ottnavigator.uhdextreme.playback

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import com.hfrc.ottnavigator.uhdextreme.playback.net.ResilientHttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.ArrayDeque
import org.json.JSONArray
import org.json.JSONObject

/** Consume discontinuity on the player's application thread. Draining never clears that flag. */
internal class EventosFlujo(private val generation: Long) : AnalyticsListener {
    var discontinuity = false
    var audioBoundary = false
    private var boundaries = 0L
    // Observe Media3 transitions independently of the slower stats sampler.
    val boundaries924: Long get() = boundaries
    private var lastState924 = ""
    private var ready924 = true
    private var state924 = Player.STATE_IDLE
    private fun playState924(time: AnalyticsListener.EventTime, name: String) {
        if (name == lastState924) return
        lastState924 = name
        val now = time.realtimeMs
        val id = generation
        val boundary = boundaries
        LabStore.worker.execute {
            android.util.Log.i("CRISTALPLAY", JSONObject().put("tipo","play_state")
                .put("build",90524).put("generation",id).put("elapsed_ms",now)
                .put("discontinuities",boundary).put("state",name).toString())
        }
    }
    private fun currentState924(): String = when {
        state924 == Player.STATE_ENDED -> "ENDED"
        state924 == Player.STATE_IDLE -> "IDLE"
        !ready924 -> "PAUSED"
        state924 == Player.STATE_BUFFERING -> "BUFFERING"
        else -> "READY"
    }
    override fun onPlaybackStateChanged(eventTime: AnalyticsListener.EventTime, state: Int) {
        state924 = state
        playState924(eventTime,currentState924())
    }
    override fun onPlayWhenReadyChanged(eventTime: AnalyticsListener.EventTime, playWhenReady: Boolean, reason: Int) {
        ready924 = playWhenReady
        playState924(eventTime,currentState924())
    }
    override fun onIsPlayingChanged(eventTime: AnalyticsListener.EventTime, isPlaying: Boolean) {
        if (isPlaying) playState924(eventTime,"PLAYING")
    }
    private val TRACE = Regex("v1;[0-9a-f]{32}(?:;(?:-1|0|[1-9][0-9]{0,18})){4}")
    private val pending = ArrayDeque<JSONObject>(128)
    private var evicted = 0L

    private fun event(kind: String, time: AnalyticsListener.EventTime) = JSONObject()
        .put("callback_elapsed_ns", SystemClock.elapsedRealtimeNanos())
        .put("event", kind)
        .put("event_elapsed_ms", time.realtimeMs)
        .put("discontinuities_seen", boundaries)
        .put("window_index", time.windowIndex)
        .put("position_ms", mediaTime(time.eventPlaybackPositionMs))

    @Synchronized
    private fun append(row: JSONObject) {
        if (pending.size == 128) {
            pending.removeFirst()
            evicted++
        }
        pending.addLast(row)
    }

    @Synchronized
    fun drain(): JSONArray {
        val rows = JSONArray()
        if (evicted > 0) pending.first.put("events_evicted_before", evicted)
        evicted = 0L
        while (pending.isNotEmpty()) rows.put(pending.removeFirst())
        return rows
    }

    private fun mediaTime(ms: Long): Any =
        if (ms == C.TIME_UNSET || ms == C.TIME_END_OF_SOURCE) JSONObject.NULL else ms

    // Allow only standard codec identifiers. Free-form manifest strings, URLs, headers,
    // error messages and player objects must never reach the event buffer.
    private fun JSONObject.formatFields(format: Format) = apply {
        val codec = format.codecs?.takeIf { it.length <= 96 && CODECS.matches(it) }
        val mime = format.sampleMimeType?.takeIf { it.length <= 48 && MIME.matches(it) }
        put("codec", codec ?: JSONObject.NULL)
        put("sample_mime_type", mime ?: JSONObject.NULL)
        put("width", format.width.takeIf { it > 0 } ?: JSONObject.NULL)
        put("height", format.height.takeIf { it > 0 } ?: JSONObject.NULL)
        put("bitrate", format.bitrate.takeIf { it > 0 } ?: JSONObject.NULL)
        put("fps", format.frameRate.takeIf { it.isFinite() && it > 0f } ?: JSONObject.NULL)
    }

    // A load may span a progressive stream or refer to a manifest. Its task ID is
    // local to Media3 and the reported media range is not a pair of container PTS.
    private fun load(
        kind: String, time: AnalyticsListener.EventTime, info: LoadEventInfo, data: MediaLoadData
    ) = event(kind, time).apply {
        put("load_task_id", info.loadTaskId)
        put("load_elapsed_ms", info.elapsedRealtimeMs)
        put("load_duration_ms", info.loadDurationMs)
        put("bytes_loaded", info.bytesLoaded)
        put("data_type", data.dataType)
        put("track_type", data.trackType)
        val start = mediaTime(data.mediaStartTimeMs)
        val end = mediaTime(data.mediaEndTimeMs)
        put("time_source", if (start is Long || end is Long) "MediaLoadData" else JSONObject.NULL)
        put("media_start_ms", start)
        put("media_end_ms", end)
        val receipt = if (kind=="load_started") null else cristal.voraz.Wire.receipt(generation,info.dataSpec)
        val header = info.responseHeaders.entries.firstOrNull { "X-Cristal-Trace".equals(it.key,true) }
            ?.value?.singleOrNull()?.takeIf { it.length <= 120 }
        val values = if (header != null && TRACE.matches(header)) header.split(';') else null
        val remote = values?.get(2)?.toLongOrNull()?.takeIf { it >= 0 }
        val local = receipt?.get(1)?.takeIf { it >= 0 }
        put("timeline_id",values?.get(1) ?: JSONObject.NULL)
        put("seq",remote ?: JSONObject.NULL)
        put("manifest_seq",local ?: JSONObject.NULL)
        if (local != null && remote != null) put("seq_match",local==remote)
        if (receipt != null) {
            put("v6_timeline_id",cristal.voraz.Wire.timeline(generation))
            put("v6_transfer_id",receipt[0])
            put("v6_transfer_received",receipt[2])
            put("v6_transfer_served",receipt[3])
            put("v6_t_recv_ns",receipt[4].takeIf { it>=0 } ?: JSONObject.NULL)
            put("v6_t_store_ns",receipt[5].takeIf { it>=0 } ?: JSONObject.NULL)
            put("v6_t_serve_ns",receipt[6].takeIf { it>=0 } ?: JSONObject.NULL)
        }
        put("pts_start", JSONObject.NULL)
        put("pts_end", JSONObject.NULL)
        put("t_decode", JSONObject.NULL)
        put("t_render", JSONObject.NULL)
        data.trackFormat?.let { formatFields(it) }
    }

    override fun onLoadStarted(
        eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo,
        mediaLoadData: MediaLoadData, retryCount: Int
    ) = append(load("load_started", eventTime, loadEventInfo, mediaLoadData).put("retry_count", retryCount))

    override fun onLoadCompleted(
        eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData
    ) = append(load("load_completed", eventTime, loadEventInfo, mediaLoadData))

    override fun onLoadCanceled(
        eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo, mediaLoadData: MediaLoadData
    ) = append(load("load_canceled", eventTime, loadEventInfo, mediaLoadData))

    override fun onLoadError(
        eventTime: AnalyticsListener.EventTime, loadEventInfo: LoadEventInfo,
        mediaLoadData: MediaLoadData, error: IOException, wasCanceled: Boolean
    ) {
        var code: Int? = null
        var kind = "IO"
        var cause: Throwable? = error
        for (depth in 0 until 8) {
            val current = cause ?: break
            when (current) {
                is ResilientHttpException -> {
                    code = current.failure.statusCode
                    kind = current.failure.kind.name
                }
                is HttpDataSource.InvalidResponseCodeException -> {
                    code = current.responseCode
                    kind = "HTTP"
                }
                is SocketTimeoutException -> kind = "TIMEOUT"
            }
            if (code != null && code in 100..599) break
            cause = current.cause
        }
        append(load("load_error", eventTime, loadEventInfo, mediaLoadData)
            .put("error_kind", kind)
            .put("http_status", code?.takeIf { it in 100..599 } ?: JSONObject.NULL)
            .put("was_canceled", wasCanceled))
    }

    override fun onVideoInputFormatChanged(
        eventTime: AnalyticsListener.EventTime, format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?
    ) = append(event("video_format", eventTime).formatFields(format))

    // The renderer reports the first frame for its output. We have no load-to-frame link.
    override fun onRenderedFirstFrame(
        eventTime: AnalyticsListener.EventTime, output: Any, renderTimeMs: Long
    ) {
        if (!com.hfrc.ottnavigator.lab.ZapSession.belongs(generation,eventTime)) return
        append(event("first_frame", eventTime)
        .put("render_time_ms", mediaTime(renderTimeMs))
        .put("t_decode", JSONObject.NULL).put("t_render", JSONObject.NULL))

    }

    override fun onAudioUnderrun(
        eventTime: AnalyticsListener.EventTime, bufferSize: Int, bufferSizeMs: Long,
        elapsedSinceLastFeedMs: Long
    ) = append(event("audio_underrun", eventTime)
        .put("buffer_bytes", bufferSize).put("buffer_ms", mediaTime(bufferSizeMs))
        .put("since_last_feed_ms", mediaTime(elapsedSinceLastFeedMs)))

    override fun onDroppedVideoFrames(
        eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long
    ) = append(event("video_dropped", eventTime)
        .put("dropped_frames", droppedFrames).put("elapsed_ms", elapsedMs))

    override fun onPositionDiscontinuity(
        eventTime: AnalyticsListener.EventTime, oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo, reason: Int
    ) {
        discontinuity = true
        audioBoundary = true
        boundaries++
        append(event("discontinuity", eventTime)
            .put("reason", reason)
            .put("from_ms", mediaTime(oldPosition.positionMs))
            .put("to_ms", mediaTime(newPosition.positionMs)))
    }

    private companion object {
        const val CODEC = "(?:avc[13]|hev1|hvc1|dvhe|dvh1|dva1|dvav|av01|vp0?[89]|mp4[av]|ac-3|ec-3|opus)(?:[.][A-Za-z0-9]{1,8}){0,10}"
        val CODECS = Regex("$CODEC(?:, ?$CODEC){0,2}", RegexOption.IGNORE_CASE)
        val MIME = Regex("(?:audio|video)/[A-Za-z0-9.+_-]+")
    }
}
