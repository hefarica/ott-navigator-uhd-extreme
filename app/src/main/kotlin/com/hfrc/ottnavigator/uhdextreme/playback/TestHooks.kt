package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.player.StreamFormat

/**
 * The exact debug contract the device harness drives (`scripts/device/README.md` section 2):
 *
 * - launch extras `uhdextreme.test.url` (play that URL) and
 *   `uhdextreme.test.channels=fixture-30` (seed the deterministic test list);
 * - broadcast action `com.hfrc.ottnavigator.uhdextreme.DEBUG_COMMAND` with `cmd=play|zap|quit`,
 *   `url` and `format=ts|hls` as the alternative control path;
 * - `TEST_SNAPSHOT` asks a debug build to rewrite `files/test-settings.json`.
 *
 * Everything here is a pure parser so the accepted/rejected commands are unit-testable.
 */
object TestHooks {

    const val EXTRA_TEST_URL: String = "uhdextreme.test.url"
    const val EXTRA_TEST_CHANNELS: String = "uhdextreme.test.channels"

    const val EXTRA_CMD: String = "cmd"
    const val EXTRA_URL: String = "url"
    const val EXTRA_FORMAT: String = "format"

    const val ACTION_DEBUG_COMMAND: String = "com.hfrc.ottnavigator.uhdextreme.DEBUG_COMMAND"
    const val ACTION_TEST_SNAPSHOT: String = "com.hfrc.ottnavigator.uhdextreme.TEST_SNAPSHOT"

    const val CMD_PLAY: String = "play"
    const val CMD_ZAP: String = "zap"
    const val CMD_QUIT: String = "quit"

    /** Debug-only: intentionally throw so the local crash reporter can be verified. */
    const val CMD_CRASH: String = "crash"

    /** Debug-only: cycle the fixed quality presets (the PROG_BLUE key equivalent). */
    const val CMD_QUALITY: String = "quality"

    /**
     * Map the broadcast `format` extra. `ts` is the progressive MPEG-TS fixture, `hls` the
     * playlist; anything else is rejected rather than guessed.
     */
    fun formatFromName(raw: String?): StreamFormat? = when (raw?.trim()?.lowercase()) {
        "ts", "mpegts", "mpeg_ts", "mpeg-ts" -> StreamFormat.MPEG_TS
        "hls", "m3u8" -> StreamFormat.HLS
        else -> null
    }

    /**
     * Infer the format from a launch URL when the harness sends only `uhdextreme.test.url`.
     * The two documented fixture URLs end in `.ts` and `.m3u8`; an unknown suffix stays
     * [StreamFormat.UNKNOWN] and is played through the progressive source (the Media3 default
     * for a single request), never labelled HLS by accident.
     */
    fun formatFromUrl(raw: String?): StreamFormat? {
        val url = raw?.trim()?.lowercase() ?: return null
        if (url.isEmpty()) return null
        val path = url.substringBefore('?').substringBefore('#')
        return when {
            path.endsWith(".m3u8") -> StreamFormat.HLS
            path.endsWith(".ts") -> StreamFormat.MPEG_TS
            path.endsWith(".mp4") -> StreamFormat.PROGRESSIVE_MP4
            path.endsWith(".mpd") -> StreamFormat.CMAF_FMP4
            else -> StreamFormat.UNKNOWN
        }
    }

    /** One parsed DEBUG_COMMAND. */
    sealed class DebugCommand {
        /** `cmd=play` with a usable URL; [format] is null when the sender omitted/unknown. */
        data class Play(val url: String, val format: StreamFormat?) : DebugCommand()

        /** `cmd=zap`: next channel in the deterministic list. */
        object Zap : DebugCommand()

        /** `cmd=quit`: stop playback and the foreground service. */
        object Quit : DebugCommand()

        /** `cmd=crash`: debug-only uncaught exception for the crash-reporting test. */
        object Crash : DebugCommand()

        /** `cmd=quality`: cycle the fixed quality presets for the test harness. */
        object Quality : DebugCommand()
    }

    /**
     * Parse one broadcast. Null means "not a command this build accepts"; the receiver ignores it
     * silently instead of starting a playback with a guessed URL.
     */
    fun parseDebugCommand(cmd: String?, url: String?, format: String?): DebugCommand? {
        return when (cmd?.trim()?.lowercase()) {
            CMD_PLAY -> {
                val requested = url?.trim()
                if (requested.isNullOrEmpty()) null
                else DebugCommand.Play(requested, formatFromName(format) ?: formatFromUrl(requested))
            }
            CMD_ZAP -> DebugCommand.Zap
            CMD_QUIT -> DebugCommand.Quit
            CMD_CRASH -> DebugCommand.Crash
            CMD_QUALITY -> DebugCommand.Quality
            else -> null
        }
    }
}
