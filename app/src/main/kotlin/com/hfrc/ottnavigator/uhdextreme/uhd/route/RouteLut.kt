package com.hfrc.ottnavigator.uhdextreme.uhd.route

import java.io.InputStream
import java.util.zip.CRC32

/**
 * Lector edge de route_lut.bin (assets/krystal). Sin estado, sin asignaciones en decide(),
 * inmutable y determinista: el solver Python elige la ruta; la APK solo consulta.
 * Formato: "KRL1" | u16 version | u32 cells | u8 5,4,16,8,3,2 | u32 crc32(payload) | u16[cells]
 */
object RouteLut {
    const val MAGIC = 0x314C524B // "KRL1"
    private const val VERSION = 2
    private const val PRES_N = 16
    private const val HEADER = 20

    @Volatile private var cells: ShortArray? = null
    @Volatile private var conf: ByteArray? = null

    val isLoaded: Boolean get() = cells != null
    val cellsCount: Int get() = cells?.size ?: 0

    fun load(input: InputStream): Boolean = runCatching { from(input.readBytes()) }.getOrNull()?.let {
        cells = it[0] as ShortArray
        conf = it[1] as ByteArray
        true
    } ?: false

    fun from(bytes: ByteArray): Array<Any> {
        require(bytes.size > HEADER && readInt(bytes, 0) == MAGIC) { "magic invalido" }
        val version = readShort(bytes, 4)
        val n = readInt(bytes, 6)
        require(version == VERSION) { "version incompatible" }
        require(bytes[10] == 5.toByte() && bytes[11] == 4.toByte() && bytes[12] == PRES_N.toByte() &&
            bytes[13] == 8.toByte() && bytes[14] == 3.toByte() && bytes[15] == 2.toByte()) { "forma incompatible" }
        require(n == 15360) { "celdas inesperadas" }
        val payload = bytes.size - HEADER
        val confBytes = n / 8
        require(payload == n * 2 + confBytes) { "payload invalido" }
        val crc = CRC32().apply { update(bytes, HEADER, payload) }.value.toInt()
        require(crc == readInt(bytes, 16)) { "LUT corrupta" }
        val out = ShortArray(n)
        var p = HEADER
        for (i in 0 until n) {
            out[i] = ((bytes[p].toInt() and 0xFF) or ((bytes[p + 1].toInt() and 0xFF) shl 8)).toShort()
            p += 2
        }
        val confBits = ByteArray(confBytes) { bytes[HEADER + n * 2 + it] }
        return arrayOf(out, confBits)
    }

    /** 1 = celda apoyada en un techo medido; 0 = supuesta. */
    fun confidence(codec: Int, res: Int, presRatio: Float, netMbps: Float, ramMb: Int, hw: Boolean): Int {
        val c = conf ?: return 0
        val i = index(codec, res, presRatio, netMbps, ramMb, hw)
        return (c[i shr 3].toInt() shr (i and 7)) and 1
    }

    /** Devuelve la accion empaquetada o 0 si la LUT no esta cargada. */
    fun decide(codec: Int, res: Int, presRatio: Float, netMbps: Float, ramMb: Int, hw: Boolean): Int {
        val c = cells ?: return STATIC_HW_DIRECT
        return c[index(codec, res, presRatio, netMbps, ramMb, hw)].toInt() and 0xFFFF
    }

    /** Fail-closed: LUT ausente/corrupta nunca deja la TV sin politica (HW directo, FMP4, 4.5 s). */
    const val STATIC_HW_DIRECT = (0 or (1 shl 2) or (1 shl 4) or (0 shl 7) or (0 shl 9) or (0 shl 10) or (0 shl 12))

    private fun index(codec: Int, res: Int, presRatio: Float, netMbps: Float, ramMb: Int, hw: Boolean): Int {
        val pb = ((presRatio * 10f + 0.5f).toInt()).coerceIn(0, PRES_N - 1)
        val nb = netBin(netMbps)
        val rb = if (ramMb < 200) 0 else if (ramMb < 600) 1 else 2
        val r = res.coerceIn(0, 3)
        return ((((codec.coerceIn(0, 4) * 4 + r) * PRES_N + pb) * 8 + nb) * 3 + rb) * 2 + (if (hw) 1 else 0)
    }

    private val NET = intArrayOf(5, 10, 20, 40, 80, 160, 320, 640)
    private fun netBin(m: Float): Int {
        for (k in NET.indices) if (m <= NET[k]) return k
        return 7
    }

    // Decodificacion de la accion (15 bits): motor|cont|buffer|segmento|ll|pref|gl
    val MOTORS = arrayOf("HW_DIRECT", "HW_GL", "SW_FFMPEG")
    val CONTAINERS = arrayOf("TS", "FMP4_CMAF", "HLS_LL")
    private val BUFFER_MS = intArrayOf(1500, 4500, 7000, 10000, 14000)
    private val SEG_MS = intArrayOf(1000, 1500, 2000)
    private val PREF = arrayOf("hevc>av1>avc", "av1>hevc>avc", "avc", "none")

    fun motor(a: Int) = MOTORS[a and 3]
    fun container(a: Int) = CONTAINERS[(a shr 2) and 3]
    fun bufferMs(a: Int) = BUFFER_MS[(a shr 4) and 7]
    fun segmentMs(a: Int) = SEG_MS[(a shr 7) and 3]
    fun lowLatency(a: Int) = (a shr 9) and 1 == 1
    fun prefer(a: Int) = PREF[(a shr 10) and 3]
    fun gl(a: Int) = (a shr 12) and 1 == 1

    private fun readInt(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or
        ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)

    private fun readShort(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8))
}
