package com.hfrc.ottnavigator.uhdextreme.ui

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal data class HomePreferences(
    val enabled: Boolean = false,
    val themes: Set<HomeTheme> = setOf(HomeTheme.FOOTBALL),
    val quality: HomeQuality = HomeQuality.AUTO,
) {
    fun toggle(theme: HomeTheme): HomePreferences {
        val next = if (enabled && theme in themes && themes.size > 1) themes - theme else themes + theme
        return copy(enabled = true, themes = next)
    }

    fun save(prefs: SharedPreferences) {
        prefs.edit()
            .putBoolean(ENABLED, enabled)
            .putStringSet(THEMES, themes.ifEmpty { setOf(HomeTheme.FOOTBALL) }.map { it.name }.toSet())
            .putString(QUALITY, quality.name)
            .apply()
    }

    companion object {
        private const val ENABLED = "home.thematic.enabled"
        private const val THEMES = "home.thematic.themes"
        private const val QUALITY = "home.thematic.quality"

        fun load(prefs: SharedPreferences): HomePreferences = try {
            decode(prefs.getBoolean(ENABLED, false), prefs.getStringSet(THEMES, null).orEmpty(),
                prefs.getString(QUALITY, null))
        } catch (_: ClassCastException) {
            HomePreferences()
        }

        internal fun decode(enabled: Boolean, names: Set<String>, quality: String?): HomePreferences =
            HomePreferences(enabled,
                HomeTheme.values().filter { it.name in names }.toSet().ifEmpty { setOf(HomeTheme.FOOTBALL) },
                HomeQuality.values().firstOrNull { it.name == quality } ?: HomeQuality.AUTO)
    }
}

private val mint = Color(0xFF87F7DE)
private val navy = Color(0xFF071D2C)

@Composable
private fun PreferenceChoice(
    label: String,
    tag: String,
    checked: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val fill = when {
        focused -> mint
        checked -> Color(0x63499791)
        else -> Color(0x22B2D7ED)
    }
    val ink = when {
        focused -> navy
        checked -> mint
        else -> Color.White
    }
    Box(
        modifier.height(40.dp).testTag(tag).background(fill, RoundedCornerShape(9.dp))
            .semantics { selected = checked }
            .trackFocus { focused = it }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = TextStyle(fontFamily = Fira, fontSize = 15.sp,
            fontWeight = if (checked || focused) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center, color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (checked) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
            .size(18.dp, 2.dp).background(ink, RoundedCornerShape(1.dp)))
    }
}

@Composable
private fun PreferenceCaption(label: String) {
    BasicText(label, style = TextStyle(fontFamily = Fira, fontSize = 14.sp, color = Color(0xFFD3E4F4)))
}

/** The draft only touches shared state when Guardar is activated. Back and outside tap discard it. */
@Composable
internal fun HomePreferencesDialog(tv: CrystalState, dismiss: () -> Unit) {
    var draft by remember(tv) { mutableStateOf(tv.preferences) }
    val config = LocalConfiguration.current
    val wide = config.screenWidthDp >= 600 && config.screenWidthDp > config.screenHeightDp
    val columns = if (wide) 4 else 2
    val themeRows = remember(columns) { HomeTheme.values().toList().chunked(columns) }
    val qualityRows = remember(columns) { HomeQuality.values().toList().chunked(columns) }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val focus = LocalFocusManager.current
        val initial = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            initial.requestFocus()
        }
        Column(
            Modifier.widthIn(max = 760.dp).fillMaxWidth(.92f).heightIn(max = 560.dp)
                .background(Color(0xEC081C30), RoundedCornerShape(18.dp))
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val direction = when (event.key) {
                        Key.DirectionUp -> FocusDirection.Up
                        Key.DirectionDown -> FocusDirection.Down
                        Key.DirectionLeft -> FocusDirection.Left
                        Key.DirectionRight -> FocusDirection.Right
                        else -> return@onPreviewKeyEvent false
                    }
                    focus.moveFocus(direction)
                    true
                }
                .verticalScroll(rememberScrollState()).padding(horizontal = 23.dp, vertical = 17.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText("Pantalla principal", style = TextStyle(fontFamily = Fira, fontSize = 24.sp,
                color = Color.White, fontWeight = FontWeight.SemiBold))
            if (!wide) PreferenceCaption("La portada temática se muestra en televisores en horizontal.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PreferenceChoice("Clásica", "home_classic", !draft.enabled,
                    Modifier.weight(1f).focusRequester(initial)) { draft = draft.copy(enabled = false) }
                PreferenceChoice("Temática", "home_thematic", draft.enabled, Modifier.weight(1f)) {
                    draft = draft.copy(enabled = true)
                }
            }
            PreferenceCaption("Elige uno o varios temas para tu portada")
            for (choices in themeRows) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (theme in choices) {
                        PreferenceChoice(theme.label, "home_theme_" + theme.name, theme in draft.themes,
                            Modifier.weight(1f)) { draft = draft.toggle(theme) }
                    }
                }
            }
            PreferenceCaption("Resolución preferida · según lo anunciado por el canal")
            for (choices in qualityRows) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (quality in choices) {
                        PreferenceChoice(quality.label, "home_quality_" + quality.name,
                            quality == draft.quality, Modifier.weight(1f)) { draft = draft.copy(quality = quality) }
                    }
                }
            }
            PreferenceCaption("Si falta la preferida, se elige la mejor opción disponible.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PreferenceChoice("Guardar", "home_save", false, Modifier.weight(1f)) {
                    draft.save(tv.prefs)
                    tv.preferences = draft
                    dismiss()
                }
                PreferenceChoice("Cancelar", "home_cancel", false, Modifier.weight(1f), dismiss)
            }
        }
    }
}
