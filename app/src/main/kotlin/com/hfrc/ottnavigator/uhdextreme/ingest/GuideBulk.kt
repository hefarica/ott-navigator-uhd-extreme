package com.hfrc.ottnavigator.uhdextreme.ingest

import android.os.SystemClock
import android.util.Log
import android.util.Xml
import com.hfrc.ottnavigator.uhdextreme.net.XtreamUrls
import org.xmlpull.v1.XmlPullParser
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/** XMLTV is optional. A short HTTP error or truncated snapshot must never
 * invalidate the previous schedule or advance a conditional request token. */
internal object GuideBulk {
    private const val NET = 20L*1024*1024
    private const val EXPANDED = 192L*1024*1024
    private class Meter(source: InputStream, val limit: Long, val check: () -> Unit) : FilterInputStream(source) {
        var size = 0L
        private var next = 0L
        private fun counted(n: Int) {
            if (n <= 0) return
            size += n
            if (size > limit) throw IOException("limit")
            if (size >= next) { check(); next = size+32768 }
        }
        override fun read(): Int = super.read().also { if (it >= 0) counted(1) }
        override fun read(b: ByteArray, off: Int, len: Int) = super.read(b,off,len).also { counted(it) }
    }

    fun fetch(store: IngestSettingsStore, account: SavedIngest, ledger: GuideLedger, active: () -> Boolean,
              publish: (Set<String>) -> Unit, push: (URL) -> Unit) {
        val now = System.currentTimeMillis()/1000L
        val start = SystemClock.elapsedRealtime()
        val url = URL(XtreamUrls.xmltvUrl(account.baseUrl,account.username,account.password))
        val con = url.openConnection() as HttpURLConnection
        var status = 0
        var received = 0
        var kept = 0
        var changed = 0
        var meter: Meter? = null
        var result = "unavailable"
        val validator = store.validator(account)?.takeIf { ledger.populated(now) }
        var notices = false
        try {
            con.connectTimeout = 3000
            con.readTimeout = 5000
            con.instanceFollowRedirects = false
            con.useCaches = false
            con.setRequestProperty("Accept","application/xml,text/xml,application/gzip,*/*")
            con.setRequestProperty("Accept-Encoding","gzip")
            if (validator != null) {
                if (validator.startsWith("E:")) con.setRequestProperty("If-None-Match",validator.drop(2))
                else if (validator.startsWith("M:")) con.setRequestProperty("If-Modified-Since",validator.drop(2))
            }
            if (!active()) return
            status = con.responseCode
            val endpoint = GuideEvents.endpoint(url,con.getHeaderField("Link"))
            if (endpoint != null) { notices = true; push(endpoint) }
            if (status == 304) { result = "unchanged"; return }
            if (status == 401 || status == 403 || status == 429) {
                GuideRefresh.cooldownUntil = now+300
                return
            }
            if (status != 200) return
            if (con.contentLength > NET) { result="over_budget"; return }
            val raw = Meter(con.inputStream,NET) {
                if (!active() || SystemClock.elapsedRealtime()-start > 110000) throw InterruptedIOException()
            }
            meter = raw
            val header = BufferedInputStream(raw,16384)
            header.mark(4)
            val gz = header.read() == 31 && header.read() == 139
            header.reset()
            val input = Meter(if (gz) GZIPInputStream(header,16384) else header,EXPANDED) {
                if (!active()) throw InterruptedIOException()
            }
            val xml = Xml.newPullParser()
            xml.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false)
            xml.setInput(input,null)
            var channel = ""
            var from = 0L
            var until = 0L
            var title = ""
            var desc = ""
            var tv = false
            var closed = false
            val pending = ArrayList<GuideEvent>(96)
            fun flush() {
                if (pending.isEmpty()) return
                if (!active()) throw InterruptedIOException()
                val count = ledger.apply(pending)
                changed += count
                if (count > 0) publish(pending.mapTo(mutableSetOf()) { it.channel })
                pending.clear()
            }
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.depth > 32) throw IOException("depth")
                if (xml.eventType == XmlPullParser.START_TAG) {
                    when (xml.name) {
                        "tv" -> tv = xml.depth == 1
                        "programme" -> {
                            if (!tv || xml.depth != 2) throw IOException("root")
                            received++
                            channel = xml.getAttributeValue(null,"channel")?.trim().orEmpty()
                            from = GuideEvent.epoch(xml.getAttributeValue(null,"start").orEmpty()) ?: 0
                            until = GuideEvent.epoch(xml.getAttributeValue(null,"stop").orEmpty()) ?: 0
                            title = ""; desc = ""
                            if (from <= 0 || until <= now || from >= now+28800) channel = ""
                        }
                        "title" -> if (channel.isNotEmpty() && xml.depth == 3 && title.isEmpty())
                            title = xml.nextText().trim().take(384)
                        "desc" -> if (channel.isNotEmpty() && xml.depth == 3 && desc.isEmpty())
                            desc = xml.nextText().trim().take(1536)
                    }
                } else if (xml.eventType == XmlPullParser.END_TAG) {
                    if (xml.name == "programme") {
                        val entry = GuideEvent(channel,from,until,title,desc)
                        if (entry.useful(now)) { pending.add(entry); kept++ }
                        if (pending.size >= 96) flush()
                        channel = ""
                        if (kept >= 32000) { result = "row_budget"; flush(); return }
                    } else if (xml.name == "tv" && xml.depth == 1) closed = tv
                }
            }
            if (!closed || !active() || kept == 0) { result = "empty"; return }
            flush()
            val tag = con.getHeaderField("ETag")?.let { "E:$it" }
                ?: con.getHeaderField("Last-Modified")?.let { "M:$it" }
            store.validateGuide(account,tag?.takeIf { it.length < 512 && it.none(Char::isISOControl) })
            result = "complete"
        } catch (_: InterruptedIOException) { result = "deferred" }
        catch (e: Exception) { result = e.javaClass.simpleName }
        finally {
            runCatching { meter?.close() }
            con.disconnect()
            Log.i("UHDEPG","bulk=$result http=$status received=$received relevant=$kept changed=$changed" +
                " bytes=" + (meter?.size ?: 0) + " ms=" + (SystemClock.elapsedRealtime()-start) +
                " conditional=" + (validator != null) + " push=$notices")
        }
    }
}
