package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneralAboutCatalogTest {

    @Test
    fun `General labels and order match t68`() {
        assertEquals(
            listOf(
                "Idioma de la aplicación",
                "Usar formato de 12 horas (am/pm)",
                "Nivel de experiencia del usuario",
                "Perfiles de usuario",
                "Copia de seguridad y restauración",
                "Hacer copia de seguridad de la configuración actual…",
                "Integración con servicios externos",
                "Ajustes del sistema",
                "Restablecer todos los ajustes",
            ),
            GeneralAboutCatalog.general.map { it.label },
        )
    }

    @Test
    fun `Acerca labels and order match t68`() {
        assertEquals(
            listOf(
                "Versión y número de instalación",
                "Contactar con el desarrollador",
                "Privacy Policy",
                "Preguntas frecuentes",
                "Canal de actualización",
                "Buscar actualizaciones",
            ),
            GeneralAboutCatalog.about.map { it.label },
        )
    }

    @Test
    fun `every General and Acerca row is display only`() {
        val rows = GeneralAboutCatalog.general + GeneralAboutCatalog.about
        assertTrue(rows.isNotEmpty())
        for (row in rows) {
            assertFalse("row must be display-only: " + row.label, GeneralAboutCatalog.isEditable(row))
            assertTrue(
                "unsupported row must be INFO/UNKNOWN: " + row.label,
                row.kind == GeneralAboutRowKind.INFO || row.kind == GeneralAboutRowKind.UNKNOWN,
            )
        }
    }

    @Test
    fun `version formatter never invents a version`() {
        assertEquals("1.2.3 (7)", GeneralAboutCatalog.formatVersion("1.2.3", 7))
        assertEquals("UNKNOWN (UNKNOWN)", GeneralAboutCatalog.formatVersion(null, null))
        assertEquals("UNKNOWN (UNKNOWN)", GeneralAboutCatalog.formatVersion("", null))
    }
}
