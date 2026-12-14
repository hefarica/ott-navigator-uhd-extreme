package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import com.hfrc.ottnavigator.uhdextreme.uhd.receipt.UhdDropsSource
import com.hfrc.ottnavigator.uhdextreme.uhd.receipt.UhdReceipt
import com.hfrc.ottnavigator.uhdextreme.uhd.receipt.UhdReceiptProfile
import com.hfrc.ottnavigator.uhdextreme.uhd.receipt.UhdReceiptState
import org.json.JSONObject
import java.io.IOException

/** No PII, frame images, content identifiers, opaque system profile IDs or provider fields. */
internal class VppEvidence {
    private val records = ArrayDeque<String>()
    private var exporting = false

    fun append(record: String) {
        if (records.size >= 600) records.removeFirst()
        records.addLast(record)
    }

    /** Only a user-selected destination, only complete immutable records. */
    fun export(context: Context, uri: Uri) {
        if (exporting || uri.scheme != "content") return
        if (records.isEmpty()) {
            Toast.makeText(context, "Activa el medidor o reproduce un clip de prueba", Toast.LENGTH_LONG).show()
            return
        }
        exporting = true
        val snapshot = records.toList()
        Thread({
            val ok = try {
                val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
                stream.bufferedWriter(Charsets.UTF_8).use { output ->
                    snapshot.forEach { output.append(it).append('\n') }
                }
                true
            } catch (_: Exception) {
                false
            }
            Handler(Looper.getMainLooper()).post {
                exporting = false
                val text = if (ok) "Mediciones exportadas" else "No se pudo guardar el archivo"
                Toast.makeText(context, text, Toast.LENGTH_LONG).show()
            }
        }, "vpp-export").start()
    }

    /** Never manufacture the compositor, a GPU timer, an actual presentation PTS or approval. */
    fun receipt(
        debug: Boolean,
        run: String,
        sample: Int,
        path: UhdPresentationPath,
        surface: UhdPresented,
        decision: VppDecision,
        drops: Int?,
    ): String = UhdReceipt(
        state = UhdReceiptState.N_D,
        debugBuild = debug,
        profile = UhdReceiptProfile(
            decision.mode.name, "VppQualityEngine", "1",
            mapOf("runId" to run, "sample" to sample.toString(), "reason" to decision.reason),
        ),
        presentationPath = path,
        presented = surface,
        drops = drops?.toLong(),
        dropsSource = drops?.let { UhdDropsSource.RENDERER },
    ).toJson()
}

internal fun JSONObject.fact(name: String, value: Any?): JSONObject = put(name, value ?: JSONObject.NULL)
