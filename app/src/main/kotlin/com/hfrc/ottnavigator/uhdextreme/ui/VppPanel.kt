package com.hfrc.ottnavigator.uhdextreme.ui

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackSnapshot
import com.hfrc.ottnavigator.uhdextreme.uhd.vpp.VppMode

/** A local trial requests a buffer size once. Only the surface callback reports actual size. */
internal class LabSurfaceSize {
    private var fixed: SurfaceView? = null

    fun update(next: SurfaceView?) {
        if (next === fixed) return
        fixed?.holder?.setSizeFromLayout()
        next?.holder?.setFixedSize(3840, 2160)
        fixed = next
    }
}

private val gold = Color(0xFFE6CA8E)
private val ink = Color(0xFF141618)
private val paper = Color(0xFFF4F2EB)
private val muted = Color(0xFFCBC8C1)

@Composable
internal fun VppButton(snapshot: PlaybackSnapshot) {
    var open by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val context = LocalContext.current
    fun hint(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    fun launchPicker(launch: () -> Unit) {
        try {
            launch()
        } catch (_: ActivityNotFoundException) {
            hint("Este dispositivo no tiene un selector de archivos disponible.")
        } catch (_: SecurityException) {
            hint("El dispositivo no permite acceder al selector de archivos.")
        }
    }

    // These launchers outlive the dialog. Cancellation leaves the current video untouched.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                AppGraph.controller?.playLabClip(uri) ?: hint("El reproductor no está disponible.")
            } else hint("Selecciona un archivo MP4 desde el dispositivo.")
        }
    }
    val save = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-ndjson"),
    ) { uri ->
        if (uri != null && uri.scheme == ContentResolver.SCHEME_CONTENT) {
            AppGraph.controller?.exportVpp(uri) ?: hint("El reproductor no está disponible.")
        }
    }
    BasicText(
        "Imagen",
        Modifier.testTag("vpp-open").onFocusChanged { focused = it.isFocused }
            .background(if (focused) gold else Color(0x99000000))
            .clickable(role = Role.Button) { open = true }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        style = TextStyle(color = if (focused) ink else paper, fontSize = 14.sp),
        maxLines = 1,
    )
    if (!open) return
    Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val first = remember { FocusRequester() }
        val controller = AppGraph.controller
        val profiles = controller?.vppProfiles().orEmpty()
        val ready = snapshot.vppReady && snapshot.active && snapshot.renderedFirstFrame
        fun applyMode(mode: VppMode, id: String? = null) {
            controller?.setVppMode(mode, id)
            open = false
        }
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth().fillMaxHeight(0.9f)
                .background(ink, RoundedCornerShape(12.dp)).padding(18.dp).testTag("vpp-panel"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText("Imagen", Modifier.weight(1f), style = TextStyle(
                    color = paper, fontWeight = FontWeight.SemiBold, fontSize = 22.sp,
                ))
                BasicText("Atrás para cerrar", style = TextStyle(color = muted, fontSize = 13.sp))
            }
            BasicText(
                controller?.vppInfo()?.lineSequence()?.take(3)?.joinToString("\n") ?: "Esperando al reproductor…",
                style = TextStyle(color = gold, fontSize = 14.sp, lineHeight = 18.sp),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (controller == null) {
                VppRow("Cerrar", "close", Modifier.focusRequester(first)) { open = false }
            } else {
                VppRow(
                    if (snapshot.vppOverlay) "Ocultar medidor" else "Mostrar medidor",
                    "meter", Modifier.focusRequester(first),
                ) {
                    controller.setVppOverlay(!snapshot.vppOverlay)
                    open = false
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (!snapshot.vppLab) item {
                        VppRow("Crystal 4K · Todos los canales", "crystal") { applyMode(VppMode.CRYSTAL) }
                    }
                    if (!snapshot.vppLab) item { VppRow("Automático", "auto") { applyMode(VppMode.AUTO) } }
                    item { VppRow(
                        if (snapshot.vppTrial) "Finalizar prueba y quitar efectos" else "Deportes · Sin efectos de la app",
                        "native",
                    ) { applyMode(VppMode.DIRECT) } }
                    item { VppRow("Exportar mediciones", "export") {
                        open = false
                        launchPicker { save.launch("Crystal-VPP.jsonl") }
                    } }
                    item {
                        BasicText(
                            if (ready) "Pruebas SDR · Hasta 30 s por ajuste"
                            else if (snapshot.vppTrial) "Prueba en curso · Retorno automático en un máximo de 30 s"
                            else if (snapshot.vppLab) "Se requiere un MP4 SDR estable, una pista de vídeo y superficie 4K."
                            else "Para probar ajustes, elige un MP4 local SDR. Al abrirlo se sustituirá el vídeo actual.",
                            Modifier.padding(vertical = 6.dp),
                            style = TextStyle(color = muted, fontSize = 14.sp, lineHeight = 18.sp),
                        )
                    }
                    item { VppRow("Abrir MP4 local", "clip") {
                        open = false
                        launchPicker { pick.launch(arrayOf("video/mp4")) }
                    } }
                    item {
                        VppRow("Control GL · 30 s", "gl", enabled = ready) { applyMode(VppMode.GL) }
                    }
                    itemsIndexed(profiles, key = { _, profile -> profile.id }) { index, profile ->
                        VppRow("MQF · " + profile.name + " · 30 s", "profile-$index", enabled = ready) {
                            applyMode(VppMode.MQF, profile.id)
                        }
                    }
                    if (profiles.isEmpty()) item {
                        BasicText(
                            "El dispositivo no ofrece perfiles MQF a la aplicación.",
                            Modifier.padding(vertical = 5.dp),
                            style = TextStyle(color = muted, fontSize = 14.sp),
                        )
                    }
                    itemsIndexed(controller.vppInfo().lines().drop(3)) { i, line ->
                        VppRow(line, "detail-$i") { hint(line) }
                    }
                    item { VppRow("Cerrar", "close") { open = false } }
                }
            }
        }
        LaunchedEffect(controller) {
            withFrameNanos { }
            first.requestFocus()
        }
    }
}

@Composable
private fun VppRow(
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    action: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    BasicText(
        label,
        modifier.fillMaxWidth().testTag("vpp-$tag").onFocusChanged { focused = it.isFocused }
            .background(if (focused) gold else Color(0xFF282C30), RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = action)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        style = TextStyle(
            color = when {
                !enabled -> Color(0xFF9D9FA1)
                focused -> ink
                else -> paper
            },
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}
