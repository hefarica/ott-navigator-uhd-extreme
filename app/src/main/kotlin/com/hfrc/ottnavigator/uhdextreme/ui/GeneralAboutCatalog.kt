package com.hfrc.ottnavigator.uhdextreme.ui

/**
 * t68 labels/order for the General and Acerca pages.
 *
 * The port has no evidence-backed General/Acerca controls in SettingsCatalog, so every row is
 * informational. Rows are never editable; [label] and [order] come from the captured XML.
 */
internal enum class GeneralAboutRowKind { INFO, UNKNOWN }

internal data class GeneralAboutRow(
    val label: String,
    val kind: GeneralAboutRowKind,
)

internal object GeneralAboutCatalog {

    val general: List<GeneralAboutRow> = listOf(
        GeneralAboutRow("Idioma de la aplicación", GeneralAboutRowKind.INFO),
        GeneralAboutRow("Usar formato de 12 horas (am/pm)", GeneralAboutRowKind.UNKNOWN),
        GeneralAboutRow("Nivel de experiencia del usuario", GeneralAboutRowKind.UNKNOWN),
        GeneralAboutRow("Perfiles de usuario", GeneralAboutRowKind.INFO),
        GeneralAboutRow("Copia de seguridad y restauración", GeneralAboutRowKind.UNKNOWN),
        GeneralAboutRow("Hacer copia de seguridad de la configuración actual…", GeneralAboutRowKind.UNKNOWN),
        GeneralAboutRow("Integración con servicios externos", GeneralAboutRowKind.UNKNOWN),
        GeneralAboutRow("Ajustes del sistema", GeneralAboutRowKind.INFO),
        GeneralAboutRow("Restablecer todos los ajustes", GeneralAboutRowKind.UNKNOWN),
    )

    val about: List<GeneralAboutRow> = listOf(
        GeneralAboutRow("Versión y número de instalación", GeneralAboutRowKind.INFO),
        GeneralAboutRow("Contactar con el desarrollador", GeneralAboutRowKind.UNKNOWN),
        GeneralAboutRow("Privacy Policy", GeneralAboutRowKind.UNKNOWN),
        GeneralAboutRow("Preguntas frecuentes", GeneralAboutRowKind.UNKNOWN),
        GeneralAboutRow("Canal de actualización", GeneralAboutRowKind.UNKNOWN),
        GeneralAboutRow("Buscar actualizaciones", GeneralAboutRowKind.UNKNOWN),
    )

    /** Every row is display-only: there is no evidenced t68 control to wire. */
    fun isEditable(@Suppress("UNUSED_PARAMETER") row: GeneralAboutRow): Boolean = false

    fun formatVersion(versionName: String?, versionCode: Long?): String {
        val name = versionName?.takeIf { it.isNotBlank() } ?: "UNKNOWN"
        val code = versionCode?.toString() ?: "UNKNOWN"
        return name + " (" + code + ")"
    }
}
