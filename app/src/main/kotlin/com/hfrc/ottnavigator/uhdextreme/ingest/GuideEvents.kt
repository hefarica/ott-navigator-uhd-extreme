package com.hfrc.ottnavigator.uhdextreme.ingest

import com.hfrc.ottnavigator.uhdextreme.net.*
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/** Optional server-sent metadata, advertised explicitly by XMLTV. Never build an
 * endpoint from a channel address or copy panel credentials to the event URL. */
internal object GuideEvents {
    fun endpoint(origin: URL, link: String?): URL? {
        if (origin.protocol != "https" || link == null) return null
        for (item in link.split(',')) {
            val parts = item.split(';')
            val params = parts.drop(1).map { it.trim().lowercase().replace("\"","") }
            if ("rel=updates" !in params || "type=text/event-stream" !in params) continue
            val path = parts[0].trim()
            if (!path.startsWith("<") || !path.endsWith(">")) continue
            val u = runCatching { URL(origin,path.drop(1).dropLast(1)) }.getOrNull() ?: continue
            if (u.protocol == "https" && u.host.equals(origin.host,true) && u.userInfo == null &&
                (if (u.port == -1) 443 else u.port) == (if (origin.port == -1) 443 else origin.port)) return u
        }
        return null
    }
    fun listen(url: URL, feed: GuideFeed, active: () -> Boolean,
               change: (String,Long,GuideEvent?) -> Unit) {
        var cursor = ""
        var delay = 5000L
        while (active()) {
            val con = url.openConnection() as HttpURLConnection
            try {
                con.instanceFollowRedirects = false
                con.connectTimeout = 3000
                con.readTimeout = 45000
                con.setRequestProperty("Accept","text/event-stream")
                if (cursor.isNotBlank()) con.setRequestProperty("Last-Event-ID",cursor)
                if (con.responseCode in 400..499) return
                if (con.responseCode == 200 && con.contentType?.substringBefore(';') == "text/event-stream") {
                    InputStreamReader(con.inputStream,Charsets.UTF_8).buffered().use { r ->
                        var event = "programme"
                        var data = ""
                        var id = ""
                        val line = StringBuilder()
                        while (active()) {
                            val c = r.read()
                            if (c < 0) break
                            if (c == 13) continue
                            if (c != 10) { if (line.length > 16384) return; line.append(c.toChar()); continue }
                            val s = line.toString()
                            line.setLength(0)
                            when {
                                s.startsWith("id:") -> id = s.drop(3).trim()
                                s.startsWith("event:") -> event = s.drop(6).trim()
                                s.startsWith("data:") -> {
                                    if (data.length + s.length > 32768) return
                                    data += s.drop(5).trimStart()+"\n"
                                }
                                s.isEmpty() -> {
                                    val obj = runCatching { Json.parse(data) as? JsonValue.Obj }.getOrNull()
                                    if (obj != null && active()) {
                                        val entry = feed.row(obj)
                                        if (event == "programme" && entry != null) {
                                            val update = GuideEvent(entry.channelId,entry.startTimestamp.toLong(),
                                                entry.stopTimestamp.toLong(),entry.title,entry.description)
                                            if (update.useful(System.currentTimeMillis()/1000L))
                                                change(update.channel,update.from,update)
                                        } else if (event == "delete") {
                                            val channel = (obj.fields["channel_id"] as? JsonValue.Str)?.value
                                            val start = obj.fields["start_timestamp"]
                                            val epoch = ((start as? JsonValue.Num)?.raw ?: (start as? JsonValue.Str)?.value)?.toLongOrNull()
                                            if (!channel.isNullOrBlank() && epoch != null) change(channel,epoch,null)
                                        }
                                        if (id.length in 1..128 && id.all { it.code in 32..126 }) cursor=id
                                    }
                                    event = "programme"; data = ""; id = ""
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) { /* Bounded backoff while the foreground session is active. */ }
            finally { con.disconnect() }
            if (active()) Thread.sleep(delay)
            delay = minOf(120000L,delay*2)
        }
    }
}
