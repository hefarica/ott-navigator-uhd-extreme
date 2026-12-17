package com.hfrc.ottnavigator.uhdextreme.playback

internal object NativeLiveRouting {
    private val flag = Regex("""(?i)(?:^|[^a-z0-9])(?:4K|UHD|2160P|HDR(?:10)?|HLG)(?:$|[^a-z0-9])""")
    fun hint(title: String?) = !ContourLab.enabled() && flag.containsMatchIn(title.orEmpty())
    fun direct(height: Int, hdr: Boolean): Boolean {
        if (!ContourLab.enabled()) return hdr || height >= 2160
        val w = (height*16+8)/9
        return if (hdr) !ContourLab.permitsHdr(w,height) else !ContourLab.permits(w,height,w,height)
    }
}
