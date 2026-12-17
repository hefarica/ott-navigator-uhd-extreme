package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.settings.SettingSpec
import com.hfrc.ottnavigator.uhdextreme.settings.SettingsCatalog
import java.util.Locale

/**
 * Both former catalogues use SettingsStore("uhd_settings"). Keep its key space,
 * including unknown keys and hidden controls, intact on every normal launch.
 * No second preference file or rewritten default for an absent buffer_seconds.
 */
internal object Ajustes924 {
    const val legacy = false
    val rows: List<SettingSpec> = SettingsCatalog.rows.filterNot { it.id == "recording" }
    val controls = setOf("buffer_seconds", "auto_frame_rate", "show_numbers", "pip")
    fun en(): Boolean = Locale.getDefault().language == "en"
    fun text(es: String, english: String): String = if (en()) english else es

    /** The standalone Gradle build resolves R resources. In the signed 923AP
     * shell the same XMLs are bundled as assets to keep all original resource IDs. */
    fun titles(context: android.content.Context, english: Boolean): Map<String,String> {
        val result = HashMap<String,String>()
        val res = context.resources
        for (row in rows) {
            val id = res.getIdentifier("cristal924_" + row.id, "string", context.packageName)
            if (id != 0) result[row.id] = res.getString(id)
        }
        if (result.size != rows.size) {
            result.clear()
            val file = if (english) "en" else "es"
            context.assets.open("idiomas924/ajustes-" + file + ".xml").use { stream ->
                val parser = android.util.Xml.newPullParser()
                parser.setInput(stream, "UTF-8")
                while (parser.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == "string") {
                        val name = parser.getAttributeValue(null, "name").removePrefix("cristal924_")
                        result[name] = parser.nextText()
                    }
                }
            }
        }
        check(result.keys == rows.map { it.id }.toSet())
        return result
    }

    // Fallback while the resource table is loading.
    private val sections = mapOf(
        "Proveedor" to "Provider", "Datos del proveedor" to "Provider details",
        "Reproductor" to "Player and capabilities", "Laboratorio UHD" to "UHD lab",
        "Controles" to "Controls", "Tele-guía EPG" to "Programme guide",
        "Biblioteca multimedia" to "Media library", "General" to "General",
        "Acerca de la aplicación" to "About"
    )
    fun section(key: String): String = if (en()) sections[key] ?: key else
        if (key == "Reproductor") "Reproductor y capacidades" else key

    private val es = mapOf(
        "buffer_seconds" to "Reserva solicitada (s)", "resize_mode" to "Escala de imagen",
        "codec_mode" to "Decodificación", "auto_frame_rate" to "Ajustar frecuencia de pantalla",
        "retry_times" to "Reintentos", "quick_switch_ms" to "Cambio rápido de canal (ms)",
        "hud_style" to "Estilo de indicadores", "menu_hide_seconds" to "Ocultar menú (s)",
        "audio_delay_ms" to "Retardo global de audio (ms)", "pip" to "Imagen en imagen al salir",
        "show_numbers" to "Números de canal", "show_quality" to "Indicadores de calidad",
        "remove_sd" to "Ocultar duplicados SD", "favorites_first" to "Favoritos primero",
        "merge_categories" to "Unir categorías", "guide_catchup" to "Repetición global desde la guía",
        "tunneled_playback" to "Reproducción en túnel", "ml_upscaling" to "Escalado neuronal",
        "ml_chain_x4" to "Cadena neuronal ×4", "ml_model_real_esrgan_x4" to "Modelo neuronal ×4",
        "sharpen_chain_cas" to "Nitidez CAS", "sharpen_chain_rcas" to "Nitidez RCAS",
        "hdr10_output" to "Salida HDR10", "hlg_output" to "Salida HLG",
        "dolby_vision_output" to "Salida Dolby Vision", "hevc_main10" to "HEVC Main10",
        "av1_decode" to "Decodificación AV1", "audio_passthrough_ac3" to "Audio directo AC3",
        "audio_passthrough_eac3" to "Audio directo E-AC3",
        "audio_passthrough_atmos" to "Audio directo Atmos", "multiview" to "Multivista",
        "picture_in_picture" to "Capacidad de imagen en imagen", "resolution_4k" to "4K nativo",
        "upscale_to_4k" to "Escalado a 4K", "resolution_6k" to "6K",
        "operating_rate" to "Frecuencia del decodificador", "cast_media_session" to "Enviar a Google Cast",
        "decoder_instances" to "Decodificadores simultáneos"
    )
    fun title(row: SettingSpec, english: Boolean = en()): String =
        if (english) row.label else es[row.id] ?: row.label

    // No generic enable-by-capability: each enabled control has a concrete consumer.
    fun block(id: String, ready: Boolean, cadence: Boolean, pip: Boolean): String? {
        val why = when {
            id == "audio_delay_ms" -> text("Usá A/V por canal", "Use per-channel A/V")
            id == "guide_catchup" -> text("Depende del programa y del proveedor", "Programme and provider specific")
            id == "picture_in_picture" -> text("La capacidad la determina el equipo", "Determined by the device")
            id !in controls -> text("Sin control conectado al motor", "No connected player control")
            !ready -> text("Esperando el perfil del equipo", "Waiting for device profile")
            id == "auto_frame_rate" && !cadence -> text("Pantalla sin modos compatibles", "No compatible display modes")
            id == "pip" && !pip -> text("El perfil o el equipo impiden PiP", "Device or profile disallows PiP")
            else -> return null
        }
        return text("No disponible · ", "Unavailable · ") + why
    }

    fun hint(id: String): String? = when (id) {
        "buffer_seconds" -> text("Próxima reproducción · el LAB calcula la reserva efectiva",
            "Next playback · LAB determines the effective reserve")
        "auto_frame_rate" -> text("En pantallas compatibles, conserva la resolución",
            "Keeps the current resolution on compatible displays")
        "pip" -> text("Al salir durante la reproducción", "When leaving during playback")
        else -> null
    }
}
