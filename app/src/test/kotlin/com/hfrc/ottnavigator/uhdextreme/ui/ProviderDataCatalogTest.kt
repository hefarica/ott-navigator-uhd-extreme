package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderDataCatalogTest {

    @Test
    fun `provider data labels and order are stable`() {
        assertEquals(
            listOf(
                "Conexión",
                "Panel",
                "Categorías",
                "Canales",
                "EPG",
                "Metadata",
                "Conexiones máximas permitidas",
                "API version",
            ),
            ProviderDataCatalog.rows.map { it.label },
        )
    }

    @Test
    fun `all provider data rows are display only and API version is UNKNOWN`() {
        for (row in ProviderDataCatalog.rows) {
            assertFalse(GeneralAboutCatalog.isEditable(row))
            assertTrue(row.kind == GeneralAboutRowKind.INFO || row.kind == GeneralAboutRowKind.UNKNOWN)
        }
        assertEquals(GeneralAboutRowKind.UNKNOWN, ProviderDataCatalog.rows.last().kind)
    }

    @Test
    fun `panel labels never expose URL or credentials`() {
        assertEquals("Provider IPTV", ProviderDataCatalog.safePanelLabel("Provider IPTV"))
        assertEquals("UNKNOWN", ProviderDataCatalog.safePanelLabel("http://user:pass@host/panel"))
        assertEquals("UNKNOWN", ProviderDataCatalog.safePanelLabel("host?username=x"))
        assertEquals("UNKNOWN", ProviderDataCatalog.safePanelLabel(""))
    }

    @Test
    fun `status text is redacted when it looks like a URL or query`() {
        assertEquals("connected: 3 categories, 5 channels", ProviderDataCatalog.safeStatus("connected: 3 categories, 5 channels"))
        assertEquals("UNKNOWN", ProviderDataCatalog.safeStatus("error at https://host/x?y=z"))
    }
}
