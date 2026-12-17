package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import com.hfrc.ottnavigator.uhdextreme.player.PlayerState

/**
 * The `UHDSTATS {json}` contract from `scripts/device/README.md` section 2.
 *
 * One line, one JSON object, fixed key order, exactly the keys the soak script reads plus the
 * three the application brief adds (`rssMb`, `rung`, `codecMime`). The soak parser takes the last
 * `UHDSTATS` line and runs `ConvertFrom-Json` on the first `{...}` match, so this builder must
 * never emit a newline or an unbalanced brace.
 */
object StatsJson {

    fun line(
        droppedFrames: Long,
        thermalStatus: ThermalStatus,
        bufferMs: Long,
        playerState: PlayerState,
        rssMb: Int,
        rung: Int,
        codecMime: String?,
    ): String = buildString {
        append('{')
        append("\"droppedFrames\":").append(droppedFrames.coerceAtLeast(0L))
        append(",\"thermalStatus\":\"").append(escape(thermalStatus.name)).append('"')
        append(",\"bufferMs\":").append(bufferMs.coerceAtLeast(0L))
        append(",\"playerState\":\"").append(escape(playerState.name)).append('"')
        append(",\"rssMb\":").append(rssMb.coerceAtLeast(0))
        append(",\"rung\":").append(rung.coerceAtLeast(0))
        append(",\"codecMime\":")
        if (codecMime == null) append("null") else append('"').append(escape(codecMime)).append('"')
        append('}')
    }

    /** JSON string escaping for the only dynamic fields: thermal label, state name, MIME. */
    fun escape(value: String): String {
        val out = StringBuilder(value.length + 2)
        for (ch in value) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append(' ')
                '\r' -> out.append(' ')
                '\t' -> out.append(' ')
                else -> if (ch.code < 0x20) out.append(' ') else out.append(ch)
            }
        }
        return out.toString()
    }
}
