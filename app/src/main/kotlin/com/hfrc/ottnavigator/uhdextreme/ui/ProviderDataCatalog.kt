package com.hfrc.ottnavigator.uhdextreme.ui

/**
 * Ajustes > Datos del proveedor, rendered from [AppUiState.ingest] only.
 *
 * The labels/order that t58 exposes for this section are the provider properties ("Conexiones
 * máximas permitidas", "API version"); the status rows use the field names the task defines. No
 * credential, authenticated URL or network action is represented here.
 */
internal object ProviderDataCatalog {

    val rows: List<GeneralAboutRow> = listOf(
        GeneralAboutRow("Conexión", GeneralAboutRowKind.INFO),
        GeneralAboutRow("Panel", GeneralAboutRowKind.INFO),
        GeneralAboutRow("Categorías", GeneralAboutRowKind.INFO),
        GeneralAboutRow("Canales", GeneralAboutRowKind.INFO),
        GeneralAboutRow("EPG", GeneralAboutRowKind.INFO),
        GeneralAboutRow("Metadata", GeneralAboutRowKind.INFO),
        GeneralAboutRow("Conexiones máximas permitidas", GeneralAboutRowKind.INFO),
        GeneralAboutRow("API version", GeneralAboutRowKind.UNKNOWN),
    )

    /**
     * A panel label is safe to show only when it cannot be a URL, query or userinfo. Anything that
     * looks like an authenticated URL is redacted to UNKNOWN.
     */
    fun safePanelLabel(raw: String): String {
        val value = raw.trim()
        if (value.isEmpty()) return "UNKNOWN"
        if (value.contains("://") || value.contains("@") || value.contains("?") || value.contains("=")) {
            return "UNKNOWN"
        }
        if (value.length > 64) return "UNKNOWN"
        return value
    }

    /** Keep status text only when it cannot carry an authenticated URL or query. */
    fun safeStatus(raw: String): String {
        val value = raw.trim()
        if (value.isEmpty()) return "UNKNOWN"
        if (value.contains("://") || value.contains("@") || value.contains("?") || value.contains("=")) {
            return "UNKNOWN"
        }
        return value.take(80)
    }
}
