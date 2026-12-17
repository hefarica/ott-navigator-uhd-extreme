package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.TestFacts
import com.hfrc.ottnavigator.uhdextreme.settings.SettingKind
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsCatalog
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReproductorCatalogTest {

    @Test
    fun `top labels and order match the t62 capture`() {
        assertEquals(
            listOf(
                "Interfaz del reproductor",
                "Imagen",
                "Sonido y subtítulos",
                "Configurar preferencias de códecs",
                "Ajustes de códecs…",
                "Red y errores",
                "Tamaño del búfer de emisión…",
                "Atrás desde el reproductor",
                "Detener la reproducción",
                "⌂ Entrar automáticamente en el modo imagen en imagen del sistema al cambiar del reproductor a la pantalla de inicio",
                "Sonido con la pantalla apagada",
                "Posición de la imagen en imagen",
                "Tamaño de la imagen en imagen",
                "Selección de códecs para imagen en imagen",
                "Retardo antes del cambio rápido de canal",
                "Temporizador de apagado",
            ),
            ReproductorCatalog.top.map { it.label },
        )
    }

    @Test
    fun `t62 punctuation and codecs order are exact`() {
        assertEquals(
            "Dónde mostrar el estado (búfer, volumen)",
            ReproductorCatalog.rowsFor("Interfaz del reproductor")[6].label,
        )
        assertEquals("Zoom, %", ReproductorCatalog.rowsFor("Imagen")[1].label)
        val codecs = ReproductorCatalog.rowsFor("Configurar preferencias de códecs").map { it.label }
        assertEquals("Usar decodificador de audio de software", codecs[1])
        assertEquals("Calidad del códec de hardware", codecs[2])
    }

    @Test
    fun `subpages keep the t62 labels and order`() {
        assertEquals(
            listOf("Interfaz del reproductor", "Imagen", "Sonido y subtítulos", "Configurar preferencias de códecs", "Red y errores"),
            ReproductorCatalog.sections.keys.toList(),
        )
        assertEquals(
            listOf(
                "Relación de aspecto",
                "Zoom, %",
                "Cambiar automáticamente la tasa de fotogramas para igualar el vídeo",
                "Usar resolución de pantalla fija",
                "Más opciones de tasa de fotogramas",
            ),
            ReproductorCatalog.rowsFor("Imagen").map { it.label },
        )
        assertEquals(
            listOf(
                "Tamaño del búfer de emisión",
                "Veces que reintentar la carga del vídeo cuando se produce un error",
                "Eliminar canales rotos del cambio rápido",
            ),
            ReproductorCatalog.rowsFor("Red y errores").map { it.label },
        )
    }

    @Test
    fun `only existing SettingsCatalog rows are supported`() {
        val supported = ReproductorCatalog.supportedRows
        assertTrue(supported.isNotEmpty())
        for (row in supported) {
            val spec = SettingsCatalog.rows.firstOrNull { it.id == row.settingId }
            assertNotNull("missing spec for " + row.label, spec)
            assertEquals("kind mismatch for " + row.label, spec!!.kind, ReproductorCatalog.expectedKind(row))
            assertEquals(true, ReproductorCatalog.isSupported(row))
        }
        val unknowns = (ReproductorCatalog.top + ReproductorCatalog.sections.values.flatten())
            .filter { it.kind == ReproductorRowKind.UNKNOWN }
        assertTrue(unknowns.isNotEmpty())
        for (row in unknowns) {
            assertEquals(null, row.settingId)
            assertFalse(ReproductorCatalog.isSupported(row))
            assertEquals(null, ReproductorCatalog.spec(row))
        }
        // Navigation rows also carry no setting id; they are intentional NAV, not UNKNOWN.
        val navs = ReproductorCatalog.top.filter { it.kind == ReproductorRowKind.NAV }
        assertTrue(navs.isNotEmpty())
        for (row in navs) assertEquals(null, row.settingId)
    }

    @Test
    fun `supported mutations persist through a reload`() {
        val profile = TestFacts.twoGigabyteProfile()
        val model = SettingsModel()
        val buffer = SettingsCatalog.rows.first { it.id == "buffer_seconds" }
        val next = buffer.values[1]
        assertTrue(model.setValue("buffer_seconds", next, profile).accepted)
        val flip = model.flip("show_quality", profile)
        assertTrue(flip.accepted)
        assertEquals(flip.value, model.value("show_quality"))

        val persisted = model.snapshotValues()
        val reloaded = SettingsModel()
        assertTrue(reloaded.load(persisted) > 0)
        assertEquals(next, reloaded.value("buffer_seconds"))
        assertEquals(flip.value, reloaded.value("show_quality"))
    }

    @Test
    fun `unknown rows cannot be mutated or loaded into the model`() {
        val profile = TestFacts.twoGigabyteProfile()
        val model = SettingsModel()
        assertEquals(0, model.load(mapOf("not_a_t62_control" to "true")))
        assertEquals(null, model.value("not_a_t62_control"))
        assertFalse(model.setToggle("not_a_t62_control", true, profile).accepted)
        val unknown = (ReproductorCatalog.top + ReproductorCatalog.sections.values.flatten())
            .first { it.settingId == null }
        assertFalse(ReproductorCatalog.isSupported(unknown))
    }
}
