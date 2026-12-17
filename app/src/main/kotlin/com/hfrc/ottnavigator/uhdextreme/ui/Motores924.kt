package com.hfrc.ottnavigator.uhdextreme.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.hfrc.ottnavigator.lab.Arranque
import com.hfrc.ottnavigator.uhdextreme.playback.Flujo
import com.hfrc.ottnavigator.uhdextreme.playback.LabStore
import com.hfrc.ottnavigator.uhdextreme.playback.Lectura4
import com.hfrc.ottnavigator.uhdextreme.ui.Ajustes924.text as tr
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

/** Read-only dashboard. Never samples a player, alters a route or logs a credential. */
internal object Motores924 {
    private const val EMPTY = "—"
    private val modes = listOf("Normal", "Limpieza HD", "Deportes", "Detalle", "Máximo", "Auto", "APE en vivo")
    private val token = Regex("[A-Za-z0-9_ +.·/()–-]{1,64}")

    fun open(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(9,27,42))
            val pad = (activity.resources.displayMetrics.density * 15).toInt()
            setPadding(pad,pad,pad,pad)
        }
        val scroll = ScrollView(activity).apply {
            addView(body)
            isFocusable = true
        }
        fun line(size: Float, color: Int) = TextView(activity).apply {
            textSize = size
            setTextColor(color)
            setLineSpacing(3f,1.05f)
            body.addView(this)
        }
        val current = line(15f, Color.WHITE)
        val integrity = line(13f, Color.rgb(165,225,244))
        val dialog = AlertDialog.Builder(activity)
            .setTitle(tr("Estado de motores","Engine status"))
            .setView(scroll)
            .setNeutralButton(tr("Actualizar","Refresh"),null)
            .setNegativeButton(tr("Cerrar","Close"),null)
            .create()
        dialog.setOwnerActivity(activity)
        dialog.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        fun visible() = dialog.isShowing && !activity.isFinishing && !activity.isDestroyed
        val pulse = object : Runnable {
            override fun run() {
                if (!visible()) return
                current.text = render(activity)
                current.postDelayed(this,500L)
            }
        }
        fun reload() {
            if (!visible()) return
            val button = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
            button.isEnabled = false
            current.text = render(activity)
            integrity.text = tr("\nCalculando huellas…","\nComputing digests…")
            val app = activity.applicationContext
            LabStore.worker.execute {
                val hashes = digests(app)
                activity.runOnUiThread {
                    if (visible()) {
                        integrity.text = hashes
                        button.isEnabled = true
                    }
                }
            }
        }
        dialog.setOnDismissListener { current.removeCallbacks(pulse) }
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { reload() }
        reload()
        current.postDelayed(pulse,500L)
    }

    private fun digests(app: Context): String = buildString {
        append("\nSHA-256\n")
        for (name in listOf("lab-4.json","lut.bin","contours-4.json","identidad.json")) {
            val hash = try {
                val sha = MessageDigest.getInstance("SHA-256")
                app.assets.open("lab_bulletproof/" + name).use { input ->
                    val block = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(block)
                        if (n < 0) break
                        if (n != 0) sha.update(block,0,n)
                    }
                }
                sha.digest().joinToString("") { "%02x".format(Locale.ROOT,it) }
            } catch (_: Exception) {
                tr("Lectura fallida · pulsá Actualizar","Read failed · select Refresh")
            }
            append(name).append('\n').append(hash).append('\n')
        }
    }

    private fun thermal(ctx: Context): String {
        if (Build.VERSION.SDK_INT < 29) return EMPTY
        val value = runCatching {
            (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus
        }.getOrNull() ?: return EMPTY
        return listOf("NONE","LIGHT","MODERATE","SEVERE","CRITICAL","EMERGENCY","SHUTDOWN")
            .getOrNull(value) ?: EMPTY
    }

    private fun render(ctx: Context): String = buildString {
        val boot = Arranque.current()
        val active = Lectura4.active()
        append("LAB 4 · ").append(when {
            boot == null -> tr("Comprobación pendiente","Checking integrity")
            !boot.labActive -> tr("Inactivo · ","Inactive · ") + boot.reason
            !active -> tr("Inactivo · ","Inactive · ") + LabStore.native4
            else -> tr("Activo · ","Active · ") + LabStore.native4 + " · LUT " + boot.lutCombo
        }).append('\n')
        append(tr("Térmica","Thermal")).append(" · ").append(thermal(ctx)).append('\n')
        val now = SystemClock.elapsedRealtime()
        append("AFR · ").append(CadenceReport924.label()).append('\n')
        val row = Flujo.motor924?.takeIf { now - it.optLong("elapsed_ms",-1) in 0L..4000L }
        val mode = row?.optInt("visual_mode",-1)
            ?: runCatching { cristal.krystal.Lab.visualCost()[2].toInt() }.getOrDefault(-1)
        append(tr("Imagen seleccionada","Selected image mode")).append(" · ")
            .append(modes.getOrNull(mode) ?: EMPTY).append('\n')
        if (row == null) {
            append(tr("Sin muestra reciente. Sintonizá un canal y pulsá Actualizar.",
                "No recent sample. Tune to a channel and select Refresh.")).append('\n')
            return@buildString
        }
        fun code(o: JSONObject?, key: String) = (o?.opt(key) as? String)?.takeIf { token.matches(it) } ?: EMPTY
        fun n(o: JSONObject?, key: String) = (o?.opt(key) as? Number)?.let {
            if (it is Double || it is Float) String.format(Locale.ROOT,"%.2f",it.toDouble()) else it.toString()
        } ?: EMPTY
        append(tr("Muestra","Sample")).append(" #").append(n(row,"generation")).append(" · ")
            .append(now - row.optLong("elapsed_ms")).append(" ms · ").append(code(row,"state")).append('\n')
        val av = (Flujo.lastAv ?: row.optJSONObject("av_sync"))?.takeIf {
            now - it.optLong("elapsed_ms",-1) in 0L..1000L &&
                it.optLong("generation",-1) == row.optLong("generation",-2)
        }
        append("AvSyncGuard · ").append(if (av == null)
            tr("Sin muestra reciente","No recent sample") else code(av,"status")).append('\n')
        append(tr("Deriva ","Drift ")).append(n(av,"drift_us")).append(" µs · ")
            .append(tr("Aplicado ","Applied ")).append(when (av?.opt("applied")) {
                true -> tr("Sí","Yes")
                false -> "No"
                else -> EMPTY
            }).append(" · ").append(n(av,"offset_applied_ms")).append(" ms\n")
        append(tr("Entrega","Delivery")).append(" · ").append(code(row,"delivery"))
            .append(" · ").append(n(row,"width")).append("×").append(n(row,"height")).append('\n')
        append(tr("Cadencia","Pacing")).append(" · ").append(code(row,"cadence"))
            .append(" · ").append(n(row,"fps")).append(" fps · ").append(n(row,"hz")).append(" Hz\n")
        append(tr("Descartes ","Dropped ")).append(n(row,"dropped_frames"))
            .append(" · ").append(code(row,"continuidad")).append('\n')
        append(tr("Reserva / objetivo ","Reserve / target ")).append(n(row,"playable_ms")).append(" / ")
            .append(n(row,"target_ms")).append(" ms · LAB ").append(n(row,"lab4_reference_s")).append(" s\n")
        append(tr("Red / objetivo ","Input / target ")).append(n(row,"v6_input_mbps")).append(" / ")
            .append(n(row,"v6_required_mbps")).append(" Mbps\n")
        append(tr("Contornos","Contours")).append(" · ").append(code(row,"contour_state"))
            .append(" · ").append(tr("Pasadas ","Passes ")).append(n(row,"visual_passes")).append('\n')
        append(tr("Margen visual ","Visual lead ")).append(n(row,"visual_lead_ms")).append(" ms\n")
    }
}
