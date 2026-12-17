package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelRowFormatterTest {

    @Test
    fun `show numbers on prefixes the real stream number`() {
        assertEquals("7  Canal Siete", ChannelRowFormatter.format("Canal Siete", 7, showNumbers = true))
        assertEquals("101  Noticias", ChannelRowFormatter.format("Noticias", 101, showNumbers = true))
    }

    @Test
    fun `show numbers off keeps exactly the original name`() {
        assertEquals("Canal Siete", ChannelRowFormatter.format("Canal Siete", 7, showNumbers = false))
        assertEquals("Noticias", ChannelRowFormatter.format("Noticias", 101, showNumbers = false))
    }

    @Test
    fun `the formatter never adds a quality tag`() {
        val name = "Canal Siete HD"
        assertEquals("Canal Siete HD", ChannelRowFormatter.format(name, 7, showNumbers = false))
        assertEquals("7  Canal Siete HD", ChannelRowFormatter.format(name, 7, showNumbers = true))
        // No FHD/UHD/4K token is introduced by the formatter.
        val formatted = ChannelRowFormatter.format("Canal Siete", 7, showNumbers = true)
        assertEquals("7  Canal Siete", formatted)
    }

    @Test
    fun `zero and large numbers are printed verbatim`() {
        assertEquals("0  Cero", ChannelRowFormatter.format("Cero", 0, showNumbers = true))
        assertEquals("9999  Alto", ChannelRowFormatter.format("Alto", 9999, showNumbers = true))
    }
}
