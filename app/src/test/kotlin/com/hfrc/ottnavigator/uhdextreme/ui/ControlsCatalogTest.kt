package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlsCatalogTest {

    @Test
    fun `top pages labels and order match t67`() {
        assertEquals(
            listOf("Configurar el mando a distancia", "Configuración de zonas táctiles"),
            ControlsCatalog.pages.map { it.title },
        )
        assertEquals("🆗 ← ↑ → ↓", ControlsCatalog.pages[0].summary)
        assertEquals(
            "Doble toque, deslizamiento horizontal, deslizamiento vertical",
            ControlsCatalog.pages[1].summary,
        )
    }

    @Test
    fun `remote labels, values and premium rows match t67`() {
        assertEquals(
            listOf(
                "🆗 OK",
                "← Izquierda",
                "→ Derecha",
                "↑ Arriba",
                "↓ Abajo",
                "Acción para el botón rojo",
                "Acción para el botón verde",
                "Acción para el botón amarillo",
                "Acción para el botón azul",
                "🔉 VOL-",
                "🔉 VOL+",
                "🔎 Buscar",
                "⌫ Retroceso",
            ),
            ControlsCatalog.remote.map { it.label },
        )
        assertEquals("Abrir menú", ControlsCatalog.remote[0].value)
        assertEquals("Abrir lista de canales", ControlsCatalog.remote[3].value)
        assertEquals("Búsqueda por voz", ControlsCatalog.remote[11].value)
        assertTrue(ControlsCatalog.remote[5].premium)
        assertFalse(ControlsCatalog.remote[0].premium)
    }

    @Test
    fun `touch page keeps the double-tap section and its order`() {
        val labels = ControlsCatalog.touch.map { it.label }
        assertEquals(13, labels.size)
        assertEquals("DOBLE TOQUE", labels[7])
        assertEquals(5, labels.subList(8, labels.size).size)
        assertEquals("Abrir menú", ControlsCatalog.touch[3].value)
        assertEquals("Información sobre la emisión actual", ControlsCatalog.touch.last().value)
        assertTrue(ControlsCatalog.touch[0].premium)
        assertFalse(ControlsCatalog.touch[3].premium)
    }

    @Test
    fun `no controls row is editable or carries a key mapping`() {
        val rows = ControlsCatalog.remote + ControlsCatalog.touch
        assertTrue(rows.isNotEmpty())
        for (row in rows) {
            assertFalse(ControlsCatalog.isEditable(row))
        }
        // The data model has no keycode/action field at all; a row can only expose t67 text.
    }
}
