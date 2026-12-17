package com.hfrc.ottnavigator.uhdextreme.ui

/**
 * Pure channel-row text. The only input is the real [XtreamLiveStream.num] and its name; quality is
 * never inferred or appended. `show_numbers=false` keeps exactly the original name.
 */
internal object ChannelRowFormatter {

    fun format(name: String, number: Int, showNumbers: Boolean): String =
        if (showNumbers) number.toString() + "  " + name else name
}
