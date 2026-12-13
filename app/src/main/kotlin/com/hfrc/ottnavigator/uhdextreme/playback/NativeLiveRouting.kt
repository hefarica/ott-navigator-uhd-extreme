package com.hfrc.ottnavigator.uhdextreme.playback

internal object NativeLiveRouting {
    private val flag = Regex("""(?i)(?:^|[^a-z0-9])(?:4K|UHD|2160P|HDR(?:10)?|HLG)(?:$|[^a-z0-9])""")
    fun hint(title: String?) = flag.containsMatchIn(title.orEmpty())
    fun direct(height: Int, hdr: Boolean) = hdr || height >= 2160
}
