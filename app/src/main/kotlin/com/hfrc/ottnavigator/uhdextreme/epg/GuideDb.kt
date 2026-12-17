package com.hfrc.ottnavigator.uhdextreme.epg

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * One application-private database. Only one account owns its current snapshot.
 * Reader queries test ownership inside the same SQL statement as the data lookup.
 * A nonexclusive WAL transaction publishes channels, events and bindings together.
 */
internal class GuideDb(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "cristal-guide-924.db", null, 1) {
    init { setWriteAheadLoggingEnabled(true) }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE snapshot(owner TEXT PRIMARY KEY,saved INTEGER,catalog TEXT,bytes INTEGER,bad INTEGER,fetch INTEGER)")
        db.execSQL("CREATE TABLE channels(id TEXT PRIMARY KEY,names TEXT NOT NULL,icon TEXT)")
        db.execSQL("CREATE TABLE programmes(channel TEXT NOT NULL,start INTEGER NOT NULL,stop INTEGER NOT NULL,title TEXT,descr TEXT,cat TEXT,epi TEXT,icon TEXT)")
        db.execSQL("CREATE UNIQUE INDEX channel_start ON programmes(channel,start)")
        db.execSQL("CREATE TABLE bindings(stream INTEGER PRIMARY KEY,channel TEXT NOT NULL,tvg TEXT)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        throw IllegalStateException("epg_schema")
    }

    private inline fun <T> write(block: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try {
            val result = block(db)
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    private fun clearIn(db: SQLiteDatabase) {
        db.execSQL("DELETE FROM snapshot")
        db.execSQL("DELETE FROM bindings")
        db.execSQL("DELETE FROM programmes")
        db.execSQL("DELETE FROM channels")
    }

    fun forget() = write { clearIn(it) }

    fun recordTiming(owner: String, milliseconds: Long) {
        writableDatabase.execSQL("UPDATE snapshot SET fetch=? WHERE owner=?", arrayOf<Any>(milliseconds, owner))
    }

    data class Cache(val saved: Long, val stats: EpgStats)

    private fun bind(
        db: SQLiteDatabase,
        streams: List<XtreamLiveStream>,
        index: GuidePolicy.Index,
        tvg: (XtreamLiveStream) -> String?,
    ) {
        db.execSQL("DELETE FROM bindings")
        db.compileStatement("INSERT OR REPLACE INTO bindings(stream,channel,tvg) VALUES(?,?,?)").use { insert ->
            for (s in streams) {
                val alias = tvg(s)
                val channel = index.resolve(s.epgChannelId, alias, s.name) ?: continue
                insert.bindLong(1, s.streamId.toLong())
                insert.bindString(2, channel)
                insert.bindString(3, alias.orEmpty())
                insert.executeInsert()
            }
        }
    }

    /** Rebind an authenticated changed catalogue without re-downloading an unexpired XMLTV. */
    fun prepare(owner: String, catalog: String, streams: List<XtreamLiveStream>, now: Long) = write { db ->
        val fingerprint = db.rawQuery("SELECT catalog FROM snapshot WHERE owner=?", arrayOf(owner)).use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        if (fingerprint == null) return@write
        db.execSQL("DELETE FROM programmes WHERE stop<=?", arrayOf<Any>(now - GuidePolicy.RETAIN))
        if (catalog != fingerprint) {
            val aliases = hashMapOf<Int,String>()
            db.rawQuery("SELECT stream,tvg FROM bindings WHERE tvg<>''", null).use {
                while (it.moveToNext()) aliases[it.getInt(0)] = it.getString(1)
            }
            val index = channelIndex(db)
            bind(db, streams, index) { aliases[it.streamId] }
            db.execSQL("UPDATE snapshot SET catalog=?", arrayOf<Any>(catalog))
        }
    }

    private fun channelIndex(db: SQLiteDatabase): GuidePolicy.Index {
        val index = GuidePolicy.Index()
        db.rawQuery("SELECT id,names FROM channels", null).use {
            while (it.moveToNext()) index.add(it.getString(0), it.getString(1).split('\u001f'))
        }
        return index
    }

    fun remap(owner: String, streams: List<XtreamLiveStream>, tvg: GuidePolicy.Playlist) = write { db ->
        val owns = db.rawQuery("SELECT 1 FROM snapshot WHERE owner=?", arrayOf(owner)).use { it.moveToFirst() }
        if (owns) bind(db, streams, channelIndex(db)) { tvg.lookup(it.streamId, it.name) }
    }

    fun read(owner: String, total: Int, now: Long): Cache? {
        val args = arrayOf((now + GuidePolicy.LOOKAHEAD).toString(), now.toString(), owner)
        return readableDatabase.rawQuery(SUMMARY, args).use { c ->
            if (!c.moveToFirst()) return@use null
            val mapped = c.getInt(6)
            Cache(c.getLong(0), EpgStats(savedUtc = c.getLong(0),
                bytes = c.getLong(1), badTimes = c.getInt(2), fetchMs = c.getLong(3),
                channels = c.getInt(4), programmes = c.getInt(5), mapped = mapped,
                unmapped = (total - mapped).coerceAtLeast(0), covered = c.getInt(7),
            ))
        }
    }

    /** One call per download attempt. Any parser, cancellation or SQLite error rolls back. */
    fun replace(
        input: InputStream, owner: String, catalog: String, streams: List<XtreamLiveStream>,
        playlist: GuidePolicy.Playlist?, retainOnEmpty: Boolean, current: () -> Boolean,
    ): EpgParser.Stats = write { db ->
        val startNs = System.nanoTime()
        val now = System.currentTimeMillis() / 1000
        val cutoff = now - GuidePolicy.RETAIN
        val index = GuidePolicy.Index()
        // Preserve useful tvg-id bindings across XMLTV refreshes for this account only.
        val prior = hashMapOf<Int,String>()
        if (retainOnEmpty) db.rawQuery(
            "SELECT stream,tvg FROM bindings WHERE tvg<>'' AND EXISTS(SELECT 1 FROM snapshot WHERE owner=?)",
            arrayOf(owner)).use { c -> while (c.moveToNext()) prior[c.getInt(0)] = c.getString(1) }
        fun usable() = db.rawQuery(USABLE, arrayOf((now + GuidePolicy.LOOKAHEAD).toString(),now.toString()))
            .use { it.moveToFirst() }
        val preserve = retainOnEmpty && usable()
        clearIn(db)
        var retained = 0
        val result = db.compileStatement("INSERT OR REPLACE INTO channels(id,names,icon) VALUES(?,?,'')").use { ch ->
            db.compileStatement("INSERT OR REPLACE INTO programmes(channel,start,stop,title,descr,cat,epi,icon) VALUES(?,?,?,?,?,?,?,'')").use { ev ->
                EpgParser.parse(input, object : EpgParser.Sink {
                    override fun channel(id: String, names: List<String>, icon: String) {
                        if (!current()) throw EpgParser.Failure("cancelled")
                        // Icons may carry signed addresses. Do not persist them or locator-like IDs.
                        if (id.contains("://")) return
                        val aliases = names.filterNot { it.contains("://") }
                        index.add(id, aliases)
                        ch.bindString(1, id)
                        ch.bindString(2, aliases.joinToString("\u001f"))
                        ch.executeInsert()
                    }

                    override fun programme(channel: String, start: Long, stop: Long, title: String,
                                           descr: String, cat: String, epi: String, icon: String) {
                        if (!current()) throw EpgParser.Failure("cancelled")
                        if (stop <= cutoff || stop <= start || channel.contains("://")) return
                        ev.bindString(1, channel)
                        ev.bindLong(2, start)
                        ev.bindLong(3, stop)
                        ev.bindString(4, safeText(title))
                        ev.bindString(5, safeText(descr))
                        ev.bindString(6, safeText(cat))
                        ev.bindString(7, safeText(epi))
                        ev.executeInsert()
                        retained++
                    }
                })
            }
        }
        if (!current()) throw EpgParser.Failure("cancelled")
        if (retainOnEmpty && retained == 0) throw EpgParser.Failure("no_programmes")
        bind(db, streams, index) { playlist?.lookup(it.streamId, it.name) ?: prior[it.streamId] }
        // A syntactically valid, outdated XMLTV must not displace a working guide.
        if (preserve && !usable()) throw EpgParser.Failure("no_programmes")
        if (!current()) throw EpgParser.Failure("cancelled")
        db.execSQL("INSERT INTO snapshot(owner,saved,catalog,bytes,bad,fetch) VALUES(?,?,?,?,?,?)",
            arrayOf<Any>(owner, now, catalog, result.bytes, result.badTimes, (System.nanoTime()-startNs)/1_000_000L))
        result
    }

    /** Bounded to a visible page. No catalogue-wide list of EpgListing is created. */
    fun page(owner: String, ids: List<Int>, from: Long, to: Long, zone: TimeZone): Map<Int, List<EpgListing>> {
        if (ids.isEmpty() || ids.size > 200 || from >= to) return emptyMap()
        val args = ids.map { it.toString() } + listOf(to.toString(), from.toString(), owner)
        val sql = PAGE.replace("__IDS__", ids.joinToString(",") { "?" })
        val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = zone }
        val result = mutableMapOf<Int,MutableList<EpgListing>>()
        readableDatabase.rawQuery(sql, args.toTypedArray()).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getInt(0)
                val channel = cursor.getString(1)
                val first = cursor.getLong(2)
                val last = cursor.getLong(3)
                val list = result.getOrPut(id) { ArrayList() }
                list.add(EpgListing("x:$id:$first", channel, cursor.getString(4), "",
                    formatter.format(Date(first * 1000)), formatter.format(Date(last * 1000)),
                    cursor.getString(5), id.toString(), first.toString(), last.toString()))
            }
        }
        return result
    }

    companion object {
        private val LINK = Regex("(?i)(?:https?|rtsp|rtmp)://\\S+")
        private fun safeText(value: String) = if (value.contains("://")) LINK.replace(value, "") else value

        // Keep predicates half-open and correlate by stream, not by unique XML channel.
        private const val USABLE = """SELECT 1 FROM bindings AS b JOIN programmes AS p
            ON p.channel=b.channel WHERE p.start<? AND p.stop>? LIMIT 1"""
        private const val SUMMARY = """SELECT saved,bytes,bad,fetch,
            (SELECT COUNT(*) FROM channels),(SELECT COUNT(*) FROM programmes),
            (SELECT COUNT(*) FROM bindings),
            (SELECT COUNT(*) FROM bindings b WHERE EXISTS
                (SELECT 1 FROM programmes p WHERE p.channel=b.channel AND p.start<? AND p.stop>?))
            FROM snapshot WHERE owner=?"""
        private const val PAGE = """SELECT b.stream,p.channel,p.start,p.stop,p.title,p.descr
            FROM bindings b JOIN programmes p ON p.channel=b.channel
            WHERE b.stream IN (__IDS__) AND p.start<? AND p.stop>?
            AND EXISTS (SELECT 1 FROM snapshot WHERE owner=?)
            ORDER BY b.stream,p.start"""
    }
}
