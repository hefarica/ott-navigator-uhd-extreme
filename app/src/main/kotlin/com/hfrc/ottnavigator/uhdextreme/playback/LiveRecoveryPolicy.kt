package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.player.StreamFormat

/**
 * The one live-404 recovery step this slice can implement on Media3 1.8.1.
 *
 * Media3 has no public "gap jump" or "seek to live edge after a missing segment" API. When the
 * normal retry budget is exhausted and the HLS error carries HTTP 404, the controller rebuilds the
 * HlsMediaSource once (manifest reload); Media3 then starts from the live edge of the refreshed
 * playlist. A second persistent 404 is final. This is an approximation, not gap jumping.
 */
object LiveRecoveryPolicy {

    const val MAX_LIVE_RELOADS: Int = 1

    fun shouldReloadLive(
        format: StreamFormat,
        httpStatus: Int?,
        retryCount: Int,
        maxRetries: Int,
        liveReloads: Int,
    ): Boolean =
        format == StreamFormat.HLS &&
            httpStatus == 404 &&
            retryCount >= maxRetries &&
            liveReloads < MAX_LIVE_RELOADS

    /**
     * A live Xtream URL can reach STATE_ENDED when the provider closes/resets the stream.
     * VOD (`/movie/`), series and catch-up (`timeshift`) must stay ENDED; only live URLs get a
     * bounded restart. The caller owns the retry counter and the backoff.
     */
    fun shouldRestartAfterEnded(url: String, attempts: Int, maxAttempts: Int): Boolean =
        attempts < maxAttempts &&
            url.contains("/live/") &&
            !url.contains("timeshift", ignoreCase = true)
}
