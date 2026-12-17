package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.Context
import com.hfrc.ottnavigator.lab.Arranque
import java.security.MessageDigest

/** Keep the signed raw bytes intact. Only normalize the display suffix in the
 * parser's private input. The legacy version recognizer requires a numeric tail. */
internal object Lectura4 {
    const val NAME = "lab_bulletproof/lab-4.json"
    const val PIN = "6a9d08dc7e090d8ce8ce2b18730df7e4760a5c18a3aec00500c7797451df4f1f"
    const val CONTOURS = "1360431125442e3caa7c04f4ff97e63bb114f68fab4c6ec9d66eaa1a5b079f68"
    private const val VERSION = "Cristal 9.6 LAB BULLETPROOF TOMA 3.1 (APK 923)"
    fun active() = TomaDna.active?.sha == PIN && Arranque.current()?.labActive == true
    fun canonical(raw: ByteArray): ByteArray {
        require(MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it) } == PIN)
        val s = raw.toString(Charsets.UTF_8)
        val literal = "\""+VERSION+"\""
        require(s.indexOf(literal)>=0 && s.indexOf(literal)==s.lastIndexOf(literal))
        return s.replace(literal,"\""+VERSION.substringBefore(" (")+"\"").toByteArray(Charsets.UTF_8)
    }
    fun parse(bytes: ByteArray): Pair<LabPolicy,UhdReceiptProfile> {
        val (policy, receipt) = TomaDna.imported(canonical(bytes))
        return policy to receipt.copy(sha=PIN,version=VERSION)
    }
    fun read(context: Context): LabPolicy {
        check(Arranque.current()?.labActive == true)
        return TomaDna.apply(parse(context.assets.open(NAME).use { it.readBytes() }))
    }
}
