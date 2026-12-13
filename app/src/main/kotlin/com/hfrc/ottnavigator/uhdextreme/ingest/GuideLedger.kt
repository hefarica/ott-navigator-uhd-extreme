package com.hfrc.ottnavigator.uhdextreme.ingest

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import java.io.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Rows are addressed by exact XMLTV identifier and UTC start. Titles, descriptions
 * and programme identifiers are never used as filenames or diagnostic labels. */
internal data class GuideEvent(val channel: String, val from: Long, val until: Long,
                               val title: String, val description: String) {
    fun useful(now: Long) = channel.isNotBlank() && channel.length <= 512 &&
        from < until && until > now && from < now + 8*3600 && title.isNotBlank()
    fun bytes(): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use {
            it.writeUTF(channel)
            it.writeLong(from)
            it.writeLong(until)
            it.writeUTF(title.take(384))
            it.writeUTF(description.take(1536))
        }
        return out.toByteArray()
    }
    companion object {
        fun decode(raw: ByteArray) = DataInputStream(raw.inputStream()).use {
            GuideEvent(it.readUTF(),it.readLong(),it.readLong(),it.readUTF(),it.readUTF())
        }
        fun epoch(raw: String): Long? {
            val parts = raw.trim().split(' ',limit=2)
            if (parts.size != 2 || parts[0].length != 14 || parts[1].trim().length != 5) return null
            val f = times.get() ?: return null
            return runCatching { f.parse(parts[0]+parts[1].trim())?.time?.div(1000) }.getOrNull()
        }
        private val times = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue() = SimpleDateFormat("yyyyMMddHHmmssZ",Locale.US).apply { isLenient=false }
        }
    }
}

internal class GuideLedger(dir: File, private val key: ByteArray, zone: String) : Closeable {
    private val sha = MessageDigest.getInstance("SHA-256")
    private fun hash(bytes: ByteArray) = android.util.Base64.encodeToString(sha.digest(bytes),11)
    private val provider = hash(key).take(18)
    private val db = SQLiteDatabase.openOrCreateDatabase(File(dir,"epg-$provider.db"),null)
    private val random = SecureRandom()
    private val secret = SecretKeySpec(key,"AES")
    private val clock = SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US).apply { timeZone = TimeZone.getTimeZone(zone) }
    init {
        db.execSQL("CREATE TABLE IF NOT EXISTS programs (ch TEXT,begin_s INTEGER,stop_s INTEGER,digest TEXT,data BLOB,PRIMARY KEY(ch,begin_s))")
    }
    fun populated(now: Long): Boolean =
        db.rawQuery("SELECT 1 FROM programs WHERE stop_s>? LIMIT 1",arrayOf(now.toString())).use { it.moveToFirst() }
    @Synchronized fun delete(channel: String, start: Long) =
        db.delete("programs","ch=? AND begin_s=?",arrayOf(name(channel),start.toString()))
    fun expire(now: Long) {
        db.delete("programs","stop_s<=?",arrayOf(now.toString()))
    }
    private fun name(channel: String) = hash(channel.trim().toByteArray(Charsets.UTF_8))
    @Synchronized fun apply(events: List<GuideEvent>): Int {
        var changed = 0
        db.beginTransaction()
        try {
            for (event in events) {
                val id = name(event.channel)
                val plain = event.bytes()
                val digest = hash(plain)
                val same = db.rawQuery("SELECT digest FROM programs WHERE ch=? AND begin_s=?",
                    arrayOf(id,event.from.toString())).use { it.moveToFirst() && it.getString(0) == digest }
                if (same) continue
                val iv = ByteArray(12).also { random.nextBytes(it) }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE,secret,GCMParameterSpec(128,iv))
                val row = ContentValues().apply {
                    put("ch",id); put("begin_s",event.from); put("stop_s",event.until)
                    put("digest",digest); put("data",iv+cipher.doFinal(plain))
                }
                db.delete("programs","ch=? AND begin_s < ? AND stop_s > ?",
                    arrayOf(id,event.until.toString(),event.from.toString()))
                db.insertOrThrow("programs",null,row)
                changed++
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return changed
    }
    @Synchronized fun page(channel: String, now: Long): GuidePage? {
        if (channel.isBlank()) return null
        val rows = mutableListOf<EpgListing>()
        db.rawQuery("SELECT data FROM programs WHERE ch=? AND stop_s>? ORDER BY begin_s LIMIT 16",
            arrayOf(name(channel),now.toString())).use { c ->
            while (c.moveToNext()) {
                val raw = c.getBlob(0)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE,secret,GCMParameterSpec(128,raw,0,12))
                val v = GuideEvent.decode(cipher.doFinal(raw,12,raw.size-12))
                if (v.channel.trim() != channel.trim() || !v.useful(now)) continue
                rows.add(EpgListing("xml-" + v.from,"",v.title,"",clock.format(Date(v.from*1000)),
                    clock.format(Date(v.until*1000)),v.description,v.channel,v.from.toString(),v.until.toString()))
            }
        }
        return GuidePage(rows,GuideStatus.READY,now).takeIf { it.current(now) != null }
    }
    @Synchronized override fun close() = db.close()
}
