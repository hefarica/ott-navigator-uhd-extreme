package com.hfrc.ottnavigator.uhdextreme.ui

/**
 * Ajustes > Controles from t67. The rows below are observed labels/values only: this class
 * deliberately has no key code, action or mutation field, so no key mapping can be invented.
 */
internal data class ControlRow(
    val label: String,
    val value: String? = null,
    val premium: Boolean = false,
    val header: Boolean = false,
)

internal data class ControlPage(
    val title: String,
    val summary: String,
    val rows: List<ControlRow>,
)

internal object ControlsCatalog {

    const val TITLE: String = "Controles"

    val remote: List<ControlRow> = listOf(
        ControlRow("🆗 OK", "Abrir menú"),
        ControlRow("← Izquierda", "Cambiar al canal anterior"),
        ControlRow("→ Derecha", "Cambiar al canal siguiente"),
        ControlRow("↑ Arriba", "Abrir lista de canales"),
        ControlRow("↓ Abajo", "Muestra el archivo → Abrir programación"),
        ControlRow("Acción para el botón rojo", premium = true),
        ControlRow("Acción para el botón verde", premium = true),
        ControlRow("Acción para el botón amarillo", premium = true),
        ControlRow("Acción para el botón azul", premium = true),
        ControlRow("🔉 VOL-", premium = true),
        ControlRow("🔉 VOL+", premium = true),
        ControlRow("🔎 Buscar", "Búsqueda por voz"),
        ControlRow("⌫ Retroceso"),
    )

    val touch: List<ControlRow> = listOf(
        ControlRow("Arriba a la izquierda", premium = true),
        ControlRow("Arriba al centro", premium = true),
        ControlRow("Arriba a la derecha", premium = true),
        ControlRow("Centro", "Abrir menú"),
        ControlRow("Abajo a la izquierda", premium = true),
        ControlRow("Abajo al centro", premium = true),
        ControlRow("Abajo a la derecha", premium = true),
        ControlRow("DOBLE TOQUE", header = true),
        ControlRow("Arriba a la izquierda", premium = true),
        ControlRow("Arriba al centro", premium = true),
        ControlRow("Arriba a la derecha", premium = true),
        ControlRow("Centro izquierda", premium = true),
        ControlRow("Centro", "Información sobre la emisión actual"),
    )

    val pages: List<ControlPage> = listOf(
        ControlPage(
            title = "Configurar el mando a distancia",
            summary = "🆗 ← ↑ → ↓",
            rows = remote,
        ),
        ControlPage(
            title = "Configuración de zonas táctiles",
            summary = "Doble toque, deslizamiento horizontal, deslizamiento vertical",
            rows = touch,
        ),
    )

    /** No row is editable: t67 is read-only evidence, not a key-binding implementation. */
    fun isEditable(@Suppress("UNUSED_PARAMETER") row: ControlRow): Boolean = false
}
