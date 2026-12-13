package com.hfrc.ottnavigator.uhdextreme.ingest

import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import java.io.*
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Immutable snapshot, only stored inside the account's encrypted preference file. */
internal data class GuideBatch(
    val zone: String, val completed: Long = 0L,
    val pages: Map<Int,GuidePage> = emptyMap()
) {
    fun due(now: Long) = completed <= 0L || now < completed || now-completed >= INTERVAL
    fun encode(): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(GZIPOutputStream(out)).use { w ->
            w.writeInt(1)
            w.writeUTF(zone.take(100))
            w.writeLong(completed)
            val kept = pages.entries.filter { it.value.rows.isNotEmpty() }.takeLast(64)
            w.writeInt(kept.size)
            for ((id,page) in kept) {
                w.writeInt(id)
                w.writeLong(page.checkedAt)
                w.writeBoolean(page.full)
                val current = page.rows.indexOfFirst { it.stopTimestamp.toLong() > page.checkedAt }
                val rows = page.rows.drop(current.coerceAtLeast(0)).take(8)
                w.writeInt(rows.size)
                for (row in rows) {
                    with (row) {
                        w.writeUTF(row.id.take(128)); w.writeUTF(epgId.take(128))
                        w.writeUTF(title.take(384)); w.writeUTF(lang.take(20))
                        w.writeUTF(start); w.writeUTF(end); w.writeUTF(description.take(768))
                        w.writeUTF(channelId.take(128)); w.writeUTF(startTimestamp); w.writeUTF(stopTimestamp)
                    }
                }
            }
        }
        return out.toByteArray()
    }
    companion object {
        const val INTERVAL = 7200L
        const val MAX_NETWORK = 24
        fun priority(active: List<Int>, favourites: List<Int>, recent: List<Int>, cached: List<Int>) =
            (active + favourites + recent + cached).filter { it > 0 }.distinct().take(MAX_NETWORK)
        fun decode(bytes: ByteArray, now: Long): GuideBatch? = runCatching {
            require(bytes.size in 1..524288)
            DataInputStream(GZIPInputStream(bytes.inputStream())).use { r ->
                require(r.readInt() == 1)
                val zone = r.readUTF()
                val completed = r.readLong()
                val pages = linkedMapOf<Int,GuidePage>()
                repeat(r.readInt().also { require(it in 0..64) }) {
                    val id = r.readInt()
                    val checked = r.readLong()
                    val full = r.readBoolean()
                    val rows = List(r.readInt().also { require(it in 0..8) }) {
                        EpgListing(r.readUTF(),r.readUTF(),r.readUTF(),r.readUTF(),r.readUTF(),
                            r.readUTF(),r.readUTF(),r.readUTF(),r.readUTF(),r.readUTF())
                    }.filter { it.startTimestamp.toLong() < it.stopTimestamp.toLong() }
                    if (now-checked in 0..86400L && rows.any { it.stopTimestamp.toLong() > now })
                        pages[id] = GuidePage(rows,GuideStatus.READY,checked,full)
                }
                require(r.read() == -1)
                GuideBatch(zone,completed,pages)
            }
        }.getOrNull()
    }
}
