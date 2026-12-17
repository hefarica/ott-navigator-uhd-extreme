package com.hfrc.ottnavigator.uhdextreme.ui

import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Toast
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import com.hfrc.ottnavigator.uhdextreme.ui.Ajustes924.text as tr

internal object Confirmar924 {
    private tailrec fun host(c: Context): Activity? = when (c) {
        is Activity -> c
        is ContextWrapper -> if (c.baseContext === c) null else host(c.baseContext)
        else -> null
    }

    fun reset(context: Context) {
        val activity = host(context) ?: return
        val title = tr("Restablecer todos los ajustes","Reset all settings")
        val explanation = tr(
            "Se restablecerán los ajustes del reproductor y de la lista. Se conservarán tus favoritos, proveedor, LAB, claves y ajustes A/V por canal.",
            "Reset player and list settings. Keep favourites, provider, LAB, credentials and per-channel A/V adjustments.")
        ask(activity,title,explanation) {
            val message = try {
                AppGraph.settingsStore.resetKnown924()
                AppGraph.resolved?.let { AppGraph.applyResolved(it) }
                tr("Ajustes restablecidos","Settings reset")
            } catch (_: Exception) {
                tr("No se pudo restablecer. Revisá el almacenamiento y volvé a intentarlo.",
                    "Reset failed. Check storage and try again.")
            }
            Toast.makeText(activity,message,Toast.LENGTH_LONG).show()
        }
    }

    fun ask(activity: Activity, title: String, detail: String, commit: () -> Unit) {
        if (activity.isFinishing || activity.isDestroyed) return
        val timer = Plazo924()
        val handler = Handler(Looper.getMainLooper())
        val modal = AlertDialog.Builder(activity)
            .setTitle(title)
            .setMessage(detail + "\n\n" + tr(
                "Después de confirmar tendrás 10 s para deshacer.",
                "After confirmation you have 10 seconds to undo."))
            .setNegativeButton(tr("Cancelar","Cancel"),null)
            .setPositiveButton(tr("Confirmar","Confirm"),null)
            .create()
        modal.setOwnerActivity(activity)
        modal.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val tick = object : Runnable {
            override fun run() {
                if (!modal.isShowing || activity.isFinishing || activity.isDestroyed) {
                    timer.cancel()
                    return
                }
                val now = SystemClock.elapsedRealtime()
                if (timer.take(now)) {
                    modal.dismiss()
                    commit()
                    return
                }
                val remaining = timer.remaining(now)
                if (remaining <= 0) return
                modal.setMessage(tr("Se aplicará en ", "Applying in ") + ((remaining + 999) / 1000) +
                    tr(" s. Pulsá Deshacer o Atrás para cancelar."," s. Press Undo or Back to cancel."))
                handler.postDelayed(this, minOf(1000L,remaining))
            }
        }
        fun cancel() {
            timer.cancel()
            handler.removeCallbacks(tick)
            if (modal.isShowing) modal.dismiss()
        }
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPaused(a: Activity) { if (a === activity) cancel() }
            override fun onActivityDestroyed(a: Activity) { if (a === activity) cancel() }
            override fun onActivityStopped(a: Activity) = Unit
            override fun onActivityStarted(a: Activity) = Unit
            override fun onActivityResumed(a: Activity) = Unit
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) = Unit
            override fun onActivityCreated(a: Activity, b: Bundle?) = Unit
        }
        modal.setOnDismissListener {
            timer.cancel()
            handler.removeCallbacks(tick)
            activity.application.unregisterActivityLifecycleCallbacks(callbacks)
        }
        modal.setOnCancelListener { cancel() }
        modal.show()
        activity.application.registerActivityLifecycleCallbacks(callbacks)
        val yes = modal.getButton(AlertDialog.BUTTON_POSITIVE)
        val no = modal.getButton(AlertDialog.BUTTON_NEGATIVE)
        no.setOnClickListener { cancel() }
        no.requestFocus()
        yes.setOnClickListener {
            if (timer.confirm(SystemClock.elapsedRealtime())) {
                yes.isEnabled = false
                yes.visibility = android.view.View.GONE
                no.text = tr("Deshacer","Undo")
                no.requestFocus()
                tick.run()
            }
        }
    }
}
