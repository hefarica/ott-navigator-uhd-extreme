package com.hfrc.ottnavigator.uhdextreme.ingest

import com.hfrc.ottnavigator.uhdextreme.net.XtreamCategory
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import java.io.*
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Cache for an authenticated account. Only its key goes in encrypted preferences. */
internal data class CatalogSnapshot(
    val categories: List<XtreamCategory>,
    val streams: List<XtreamLiveStream>,
    val savedAt: Long,
) {
    fun firstPage() = copy(streams = streams.take(96))
    fun encode(key: ByteArray): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(BufferedOutputStream(GZIPOutputStream(bytes))).use { out ->
            out.writeInt(VERSION)
            out.writeLong(savedAt)
            out.writeInt(categories.size)
            for (c in categories) {
                out.writeUTF(c.categoryId)
                out.writeUTF(c.categoryName)
                out.writeInt(c.parentId)
            }
            out.writeInt(streams.size)
            for (s in streams) {
                out.writeInt(s.num)
                out.writeUTF(s.name)
                out.writeUTF(s.streamType)
                out.writeInt(s.streamId)
                out.writeUTF(s.streamIcon)
                out.writeUTF(s.epgChannelId)
                out.writeUTF(s.added)
                out.writeUTF(s.categoryId)
                out.writeUTF(s.customSid)
                out.writeInt(s.tvArchive)
                // Playback always uses the current client's URL, never a cached direct URL.
                out.writeInt(s.tvArchiveDuration)
                out.writeInt(s.categoryIds.size)
                s.categoryIds.forEach { out.writeUTF(it) }
            }
        }
        val nonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
        return nonce + cipher(Cipher.ENCRYPT_MODE, key, nonce).doFinal(bytes.toByteArray())
    }
    companion object {
        private const val VERSION = 1
        const val FRESH_MS = 15L * 60_000
        private fun cipher(op: Int, key: ByteArray, nonce: ByteArray) =
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(op, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            }

        fun decode(data: ByteArray, key: ByteArray, now: Long): CatalogSnapshot? = try {
            val raw = cipher(Cipher.DECRYPT_MODE, key, data.copyOfRange(0,12))
                .doFinal(data,12,data.size-12)
            DataInputStream(BufferedInputStream(GZIPInputStream(raw.inputStream()))).use { input ->
                require(input.readInt() == VERSION)
                val time = input.readLong()
                require(now - time in 0..86_400_000L)
                val groups = List(input.readInt().also { require(it in 0..20_000) }) {
                    XtreamCategory(input.readUTF(),input.readUTF(),input.readInt())
                }
                val streams = List(input.readInt().also { require(it in 1..150_000) }) {
                    XtreamLiveStream(input.readInt(),input.readUTF(),input.readUTF(),input.readInt(),
                        input.readUTF(),input.readUTF(),input.readUTF(),input.readUTF(),input.readUTF(),
                        input.readInt(),"",input.readInt(),
                        List(input.readInt().also { require(it in 0..1000) }) { input.readUTF() })
                }
                CatalogSnapshot(groups,streams,time)
            }
        } catch (_: Exception) { null }
    }
}
