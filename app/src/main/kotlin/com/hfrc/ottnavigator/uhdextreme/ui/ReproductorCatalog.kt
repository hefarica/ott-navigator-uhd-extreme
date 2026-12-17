package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.settings.SettingKind
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsCatalog

/**
 * The Reproductor sheet shown from the Home settings list.
 *
 * Labels and order come from the t62 capture (`08_reproductor_top2` and subpages 15-19). Only
 * labels whose control already exists in [SettingsCatalog] carry a setting id; every other label
 * stays UNKNOWN and is rendered read-only. No value/default is stored in this catalogue.
 */
internal enum class ReproductorRowKind { NAV, TOGGLE, CHOICE, INFO, UNKNOWN }

internal data class ReproductorRow(
    val label: String,
    val kind: ReproductorRowKind,
    val settingId: String? = null,
    val subpage: String? = null,
)

internal object ReproductorCatalog {

    const val TITLE: String = "Reproductor"

    val top: List<ReproductorRow> = listOf(
        ReproductorRow("Interfaz del reproductor", ReproductorRowKind.NAV, subpage = "Interfaz del reproductor"),
        ReproductorRow("Imagen", ReproductorRowKind.NAV, subpage = "Imagen"),
        ReproductorRow("Sonido y subtítulos", ReproductorRowKind.NAV, subpage = "Sonido y subtítulos"),
        ReproductorRow(
            "Configurar preferencias de códecs",
            ReproductorRowKind.NAV,
            subpage = "Configurar preferencias de códecs",
        ),
        ReproductorRow(
            "Ajustes de códecs…",
            ReproductorRowKind.NAV,
            subpage = "Configurar preferencias de códecs",
        ),
        ReproductorRow("Red y errores", ReproductorRowKind.NAV, subpage = "Red y errores"),
        ReproductorRow("Tamaño del búfer de emisión…", ReproductorRowKind.CHOICE, "buffer_seconds"),
        ReproductorRow("Atrás desde el reproductor", ReproductorRowKind.UNKNOWN),
        ReproductorRow("Detener la reproducción", ReproductorRowKind.UNKNOWN),
        ReproductorRow(
            "⌂ Entrar automáticamente en el modo imagen en imagen del sistema al cambiar del reproductor a la pantalla de inicio",
            ReproductorRowKind.UNKNOWN,
        ),
        ReproductorRow("Sonido con la pantalla apagada", ReproductorRowKind.UNKNOWN),
        ReproductorRow("Posición de la imagen en imagen", ReproductorRowKind.UNKNOWN),
        ReproductorRow("Tamaño de la imagen en imagen", ReproductorRowKind.UNKNOWN),
        ReproductorRow("Selección de códecs para imagen en imagen", ReproductorRowKind.UNKNOWN),
        ReproductorRow("Retardo antes del cambio rápido de canal", ReproductorRowKind.INFO, "quick_switch_ms"),
        ReproductorRow("Temporizador de apagado", ReproductorRowKind.UNKNOWN),
    )

    val sections: Map<String, List<ReproductorRow>> = linkedMapOf(
        "Interfaz del reproductor" to listOf(
            ReproductorRow("Estilo de la interfaz del reproductor", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Estilo visual del menú", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Ocultar la interfaz durante la reproducción en", ReproductorRowKind.INFO, "menu_hide_seconds"),
            ReproductorRow("Mostrar calidad del flujo", ReproductorRowKind.TOGGLE, "show_quality"),
            ReproductorRow("Tiempo para ocultar el menú", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Reloj en el reproductor", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Dónde mostrar el estado (búfer, volumen)", ReproductorRowKind.UNKNOWN),
            ReproductorRow("No mostrar el estado de búfer", ReproductorRowKind.UNKNOWN),
            ReproductorRow(
                "No mostrar la visualización de información al actualizarse una emisión",
                ReproductorRowKind.UNKNOWN,
            ),
        ),
        "Imagen" to listOf(
            ReproductorRow("Relación de aspecto", ReproductorRowKind.INFO, "resize_mode"),
            ReproductorRow("Zoom, %", ReproductorRowKind.UNKNOWN),
            ReproductorRow(
                "Cambiar automáticamente la tasa de fotogramas para igualar el vídeo",
                ReproductorRowKind.TOGGLE,
                "auto_frame_rate",
            ),
            ReproductorRow("Usar resolución de pantalla fija", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Más opciones de tasa de fotogramas", ReproductorRowKind.UNKNOWN),
        ),
        "Sonido y subtítulos" to listOf(
            ReproductorRow("Mostrar subtítulos", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Elegir automáticamente", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Idioma de la pista (Audio)", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Idioma de la pista (Subtítulos)", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Estilo de subtítulos", ReproductorRowKind.UNKNOWN),
            ReproductorRow(
                "Ajuste manual fino del volumen de audio (limitado por el volumen del sistema)",
                ReproductorRowKind.UNKNOWN,
            ),
            ReproductorRow("Usar decodificador de audio de software", ReproductorRowKind.UNKNOWN),
        ),
        "Configurar preferencias de códecs" to listOf(
            ReproductorRow("Códec", ReproductorRowKind.INFO, "codec_mode"),
            ReproductorRow("Usar decodificador de audio de software", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Calidad del códec de hardware", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Activar corrección de resolución (AmLogic)", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Selección de pista por bitrate", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Selección automática de pista de vídeo según la resolución", ReproductorRowKind.UNKNOWN),
            ReproductorRow("Reproductor externo", ReproductorRowKind.UNKNOWN),
        ),
        "Red y errores" to listOf(
            ReproductorRow("Tamaño del búfer de emisión", ReproductorRowKind.CHOICE, "buffer_seconds"),
            ReproductorRow(
                "Veces que reintentar la carga del vídeo cuando se produce un error",
                ReproductorRowKind.INFO,
                "retry_times",
            ),
            ReproductorRow("Eliminar canales rotos del cambio rápido", ReproductorRowKind.UNKNOWN),
        ),
    )

    val supportedRows: List<ReproductorRow> = (top + sections.values.flatten()).filter { it.settingId != null }

    fun rowsFor(page: String?): List<ReproductorRow> = if (page == null) top else sections[page].orEmpty()

    fun spec(row: ReproductorRow) = row.settingId?.let { id -> SettingsCatalog.rows.firstOrNull { it.id == id } }

    /** Only a row backed by an existing catalogue spec can mutate anything. */
    fun isSupported(row: ReproductorRow): Boolean = spec(row) != null

    fun expectedKind(row: ReproductorRow): SettingKind? = spec(row)?.kind
}
