package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.net.EpgListing

/** UTC seconds for lookup. Only the final hour label uses the device's local zone. */
internal object GuideLogic {
    const val WINDOW = 12 * 3_600L
    fun hour(current: Int, delta: Int) = (current + delta).coerceIn(-12, 12)
    fun pivot(now: Long, hours: Int) = now + hours.coerceIn(-12, 12) * 3_600L
    fun overlap(item: EpgListing, now: Long): Boolean {
        val start = epgSeconds(item.startTimestamp) ?: return false
        val stop = epgSeconds(item.stopTimestamp) ?: return false
        return start < stop && stop > now - WINDOW && start <= now + WINDOW
    }
    fun pick(items: List<EpgListing>, at: Long): Int {
        val current = items.indexOfFirst { it.isCurrent(at) }
        if (current >= 0) return current
        val next = items.indexOfFirst { (epgSeconds(it.startTimestamp) ?: Long.MIN_VALUE) >= at }
        return if (next >= 0) next else items.lastIndex.coerceAtLeast(0)
    }
    /** Check the provider's advertised archive in days before starting catch-up. */
    fun replayError(days: Int, event: EpgListing, now: Long): String? {
        val from = epgSeconds(event.startTimestamp)
        val to = epgSeconds(event.stopTimestamp)
        return when {
            days <= 0 -> "Canal sin archivo. Pulsa OK para ver el directo."
            from == null || to == null || to <= from -> "Horario inválido. Actualiza la guía."
            to > now -> "Programa sin terminar. Pulsa OK para ver el directo."
            from < now - days * 86_400L -> "El archivo venció. Elegí un programa más reciente."
            else -> null
        }
    }
    fun cause(error: String?): String = when (error) {
        "http_401", "http_403" -> "Acceso a la guía rechazado. Revisa el proveedor."
        "http_404" -> "El proveedor no encontró la guía XMLTV."
        "timeout" -> "La descarga de XMLTV agotó el tiempo."
        "not_xml", "root_not_tv" -> "El proveedor devolvió un formato de guía no válido."
        "no_channels" -> "XMLTV sin canales. Revisa el origen de la guía."
        "too_large" -> "La guía supera el límite de descarga."
        "no_programmes" -> "XMLTV sin programas. Revisa el proveedor."
        "offline" -> "Sin conexión. Comprueba la red y reintenta."
        null, "" -> ""
        else -> "No se pudo actualizar la guía. Reintenta."
    }
    fun source(code: String?): String = when (code) {
        "XMLTV" -> "XMLTV"
        "metadata.php" -> "Metadatos"
        "get_short_epg" -> "Guía corta"
        else -> "Sin fuente"
    }
}
