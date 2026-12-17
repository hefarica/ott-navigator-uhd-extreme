package com.hfrc.ottnavigator.uhdextreme.playback

/**
 * Readiness of a single prepared TS body, using raw sender timestamps only.
 * The decoder can advance during preparation, so recheck the floor at handoff.
 * Hold at most 64 recent audio timestamps, never media payloads.
 */
internal class LiveCandidate(private val audioRequired: Boolean) {
    private val audio = LongArray(if (audioRequired) 64 else 0)
    private var audioCount = 0
    private var write = 0
    private var keyUs = -1L
    private var previousVideoUs = -1L
    private var firstVideo = -1L
    private var latestVideo = -1L
    private var rollCheckpoint = -1L
    private var confirmedOld = false
    private var paired = false
    private var advancing = false

    private fun near(pts: Long) =
        LiveEdgeClock.delta(pts,keyUs) in -AUDIO_US..AUDIO_US

    @Synchronized
    fun sample(video: Boolean, key: Boolean, ptsUs: Long, valid: Boolean = true) {
        if (!valid || ptsUs < 0L || ptsUs == Long.MAX_VALUE) return
        val pts = ptsUs % LiveEdgeClock.WRAP_US
        if (!video) {
            if (!audioRequired) return
            audio[write] = pts
            write = (write + 1) % audio.size
            if (audioCount < audio.size) audioCount++
            if (keyUs >= 0 && near(pts)) paired = true
            return
        }
        val prev = previousVideoUs
        previousVideoUs = pts
        if (firstVideo < 0L) firstVideo = pts
        if (latestVideo < 0L || LiveEdgeClock.delta(pts,latestVideo) in 1L..WINDOW_US)
            latestVideo = pts
        if (key) {
            if (pts == keyUs) return
            keyUs = pts
            advancing = prev >= 0 && LiveEdgeClock.delta(pts,prev) in 1L..WINDOW_US
            paired = !audioRequired
            for (i in 0 until audioCount) {
                if (near(audio[i])) { paired = true; break }
            }
        } else if (keyUs >= 0) {
            val lead = LiveEdgeClock.delta(pts,keyUs)
            if (lead !in -WINDOW_US..WINDOW_US) {
                keyUs = -1L
                paired = false
                advancing = false
            } else if (lead > 0L) advancing = true
        }
    }

    // Only advance a full window for a demonstrably older, progressing TS.
    // The caller retains several MiB before a possible new key frame.
    @Synchronized
    fun mayRoll(floorUs: Long?): Boolean {
        if (floorUs == null || latestVideo < 0) return false
        val floor = floorUs % LiveEdgeClock.WRAP_US
        if (!confirmedOld) {
            confirmedOld = LiveEdgeClock.delta(firstVideo,floor) in -WINDOW_US..-1L &&
                LiveEdgeClock.delta(latestVideo,firstVideo) in 250_000L..WINDOW_US
        }
        return confirmedOld && LiveEdgeClock.delta(latestVideo,floor) in -WINDOW_US..1_000_000L
    }

    // Require continuing progress even while the renderer drains the old queue.
    @Synchronized
    fun progressing(floorUs: Long?): Boolean {
        if (!mayRoll(floorUs)) return false
        if (rollCheckpoint >= 0L && LiveEdgeClock.delta(latestVideo,rollCheckpoint) !in 100_000L..WINDOW_US)
            return false
        rollCheckpoint = latestVideo
        return true
    }

    @Synchronized
    fun ready(floorUs: Long?): Boolean {
        if (keyUs < 0L || !paired) return false
        if (floorUs == null) return true
        val delta = LiveEdgeClock.delta(keyUs,floorUs % LiveEdgeClock.WRAP_US)
        return if (delta in -WINDOW_US..WINDOW_US) delta > 0L else advancing
    }

    private companion object {
        const val WINDOW_US = 90_000_000L
        const val AUDIO_US = 250_000L
    }
}
