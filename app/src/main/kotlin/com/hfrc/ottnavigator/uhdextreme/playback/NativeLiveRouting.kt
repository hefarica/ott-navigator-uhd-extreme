package com.hfrc.ottnavigator.uhdextreme.playback

internal object NativeLiveRouting {
    private val flag = Regex("""(?i)(?:^|[^a-z0-9])(?:4K|UHD|2160P|HDR(?:10)?|HLG)(?:$|[^a-z0-9])""")
    private val hdrHint = Regex("""(?i)(?:^|[^a-z0-9])(?:HDR(?:10)?|HLG|DV|DOLBY[ -]?VISION)(?:$|[^a-z0-9])""")
    fun hint(title: String?) = if (ContourLab.enabled(2160)) hdrHint.containsMatchIn(title.orEmpty())
        else flag.containsMatchIn(title.orEmpty())
    fun direct(height: Int, hdr: Boolean) = hdr || if (ContourLab.enabled())
        !ContourLab.permits((height*16+8)/9,height,(height*16+8)/9,height) else height >= 2160
}
