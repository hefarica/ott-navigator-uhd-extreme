package com.hfrc.ottnavigator.uhdextreme.uhd.engine

import android.content.Context
import android.util.Log
import org.json.JSONObject

/**
 * Solver determinista de motores (espejo exacto de krystal_route/engines.py).
 * La tabla vive en assets/krystal/engine_routes.json y solo se consulta (sin estado
 * de aprendizaje). util = 0.55*q + 0.35*s - 0.10*cpu. Una ruta "assumed" nunca
 * puede ganar a una "measured" equivalente (penalizacion -0.02 ya aplicada en la tabla).
 */
object EngineRouter {
    const val TAG = "UHDENGINE"
    data class Route(val codec: String, val res: Int, val engine: String, val q: Double,
                     val s: Double, val cpu: Double, val u: Double, val prov: String,
                     val containers: List<String>)

    @Volatile private var rows: List<Route> = emptyList()
    @Volatile var loadedRows: Int = 0; private set

    fun load(ctx: Context): Int {
        if (rows.isNotEmpty()) return rows.size
        return runCatching {
            val txt = ctx.assets.open("krystal/engine_routes.json").bufferedReader().use { it.readText() }
            val arr = JSONObject(txt).getJSONArray("rows")
            val out = ArrayList<Route>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val cs = ArrayList<String>()
                val ca = o.getJSONArray("containers")
                for (j in 0 until ca.length()) cs.add(ca.getString(j))
                out.add(Route(o.getString("codec"), o.getInt("res"), o.getString("engine"),
                    o.getDouble("q"), o.getDouble("s"), o.getDouble("cpu"), o.getDouble("u"),
                    o.getString("prov"), cs))
            }
            rows = out
            loadedRows = out.size
            Log.i(TAG, "routes=" + out.size)
            out.size
        }.getOrElse { e ->
            Log.w(TAG, "tabla de motores no disponible: " + e.message)
            0
        }
    }

    /** codec normalizado a la tabla: avc|hevc|hevc10|av1|vp9 (desconocido -> avc). */
    fun codecOf(mime: String?): String {
        val m = (mime ?: "").lowercase()
        return when {
            m.contains("hev") || m.contains("hvc") || m.contains("h265") -> "hevc"
            m.contains("av01") || m.contains("av1") -> "av1"
            m.contains("vp9") || m.contains("vp09") -> "vp9"
            else -> "avc"
        }
    }

    /** res: 0 le720p, 1 p1080, 2 p1440, 3 p2160. Devuelve la mejor ruta o null. */
    fun decide(codec: String, res: Int): Route? {
        val r = res.coerceIn(0, 3)
        var best: Route? = null
        for (row in rows) {
            if (row.codec != codec || row.res != r) continue
            if (best == null || row.u > best.u || (row.u == best.u && rank(row.engine) < rank(best.engine))) best = row
        }
        return best
    }

    fun routes(codec: String, res: Int): List<Route> {
        val r = res.coerceIn(0, 3)
        return rows.filter { it.codec == codec && it.res == r }.sortedWith(compareByDescending<Route> { it.u }.thenBy { rank(it.engine) })
    }

    private fun rank(e: String) = when (e) {
        "EXO_MEDIACODEC" -> 0; "LIBVLC" -> 1; "EXO_FFMPEG" -> 2; "SHAKA_WEBVIEW" -> 3; else -> 4
    }
}
