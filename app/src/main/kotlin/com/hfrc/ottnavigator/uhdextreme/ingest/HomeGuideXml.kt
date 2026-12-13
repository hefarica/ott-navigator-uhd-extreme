package com.hfrc.ottnavigator.uhdextreme.ingest

import java.io.FilterReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.IOException
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler

/** Stream XMLTV. Only complete programmes with an exact channel ID and timezone survive.
 * Images on <channel> are station logos, never programme artwork. */
internal object HomeGuideXml {
    fun read(source: InputStream, ids: Map<String,List<Int>>, now: Long, check: () -> Unit): List<HomeProgramme> {
        val handler = Programmes(ids,now,check)
        val factory = SAXParserFactory.newInstance()
        factory.isNamespaceAware = false
        factory.isValidating = false
        // Android and the JVM expose different SAX feature sets. Refuse declarations
        // in the character stream itself, even if the device lacks the feature.
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities",false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false) }
        val reader = object : FilterReader(InputStreamReader(source,Charsets.UTF_8)) {
            private val declaration = "<!DOCTYPE"
            private var cursor = 0
            private fun accept(c: Char) {
                if (c == declaration[cursor]) {
                    if (++cursor == declaration.length) throw IOException("invalid guide declaration")
                } else cursor = if (c == '<') 1 else 0
            }
            override fun read() = super.read().also { if (it >= 0) accept(it.toChar()) }
            override fun read(buffer: CharArray, start: Int, length: Int): Int {
                val n = super.read(buffer,start,length)
                for (i in start until start+n) accept(buffer[i])
                return n
            }
        }
        factory.newSAXParser().parse(InputSource(reader),handler)
        check()
        return handler.result
    }

    private class Programmes(
        val ids: Map<String,List<Int>>, val now: Long, val check: () -> Unit,
    ) : DefaultHandler() {
        val result = ArrayList<HomeProgramme>()
        private val formatter = SimpleDateFormat("yyyyMMddHHmmss Z",Locale.US).apply { isLenient = false }
        private var target: List<Int>? = null
        private var depth = 0
        private var start = 0L
        private var stop = 0L
        private var title = ""
        private var description = ""
        private var category = ""
        private var artwork: String? = null
        private var home: String? = null
        private var away: String? = null
        private var homeBadge: String? = null
        private var awayBadge: String? = null
        private var limit = 0
        private val text = StringBuilder()
        private fun epoch(raw: String?): Long {
            val s = raw?.trim() ?: return 0L
            if (s.length != 20 || s[14] != ' ' || (s[15] != '+' && s[15] != '-')) return 0L
            val pos = ParsePosition(0)
            return formatter.parse(s,pos)?.time?.takeIf { pos.index == s.length }?.div(1000L) ?: 0L
        }

        override fun resolveEntity(publicId: String?, systemId: String?): InputSource {
            throw SAXException("external entity")
        }

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            depth++
            if (depth > 24 || depth == 1 && qName != "tv") throw SAXException("guide structure")
            if (depth == 2 && qName == "programme") {
                check()
                if (result.size >= 8192) return
                val channel = attributes.getValue("channel")?.trim() ?: return
                val matches = ids[channel] ?: return
                stop = epoch(attributes.getValue("stop"))
                if (stop <= now) return
                start = epoch(attributes.getValue("start"))
                if (!HomeGuide.valid(start,stop,now)) return
                target = matches
                title = ""
                category = ""
                description = ""
                artwork = null
                home = attributes.getValue("home_team")?.take(128)
                away = attributes.getValue("away_team")?.take(128)
                homeBadge = attributes.getValue("home_badge")?.take(2048)
                awayBadge = attributes.getValue("away_badge")?.take(2048)
            } else if (depth == 3 && target != null) {
                text.setLength(0)
                limit = when (qName) {
                    "title" -> 256
                    "desc" -> 768
                    "category", "home_team", "away_team", "home-team", "away-team" -> 128
                    "home_badge", "away_badge", "home-badge", "away-badge" -> 2048
                    else -> 0
                }
                if (qName == "icon" && artwork == null) {
                    artwork = attributes.getValue("src")?.trim()?.takeIf { it.length in 1..2048 }
                }
            }
        }

        override fun characters(ch: CharArray, offset: Int, length: Int) {
            if (depth == 3 && text.length < limit) text.append(ch,offset,minOf(length,limit-text.length))
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            if (depth == 3 && limit > 0) {
                val value = text.toString().trim()
                when (qName) {
                    "title" -> if (title.isEmpty()) title = value
                    "desc" -> if (description.isEmpty()) description = value
                    "home_team", "home-team" -> home = value.takeIf { it.isNotBlank() }
                    "away_team", "away-team" -> away = value.takeIf { it.isNotBlank() }
                    "home_badge", "home-badge" -> homeBadge = value.takeIf { it.isNotBlank() }
                    "away_badge", "away-badge" -> awayBadge = value.takeIf { it.isNotBlank() }
                    "category" -> category = (if (category.isEmpty()) value else "$category $value").take(128)
                }
                limit = 0
            } else if (depth == 2 && qName == "programme") {
                if (title.isNotBlank()) target?.forEach { id ->
                    if (result.size < 8192) result.add(HomeProgramme(id,title,start,stop,description,category,artwork,home,away,homeBadge,awayBadge))
                }
                target = null
            }
            depth--
        }
    }
}
