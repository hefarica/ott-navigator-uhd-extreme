package com.hfrc.ottnavigator.uhdextreme.net

import java.io.StringReader
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource

/**
 * A strict XMLTV parser for the `xmltv.php` document.
 *
 * External entities and DTDs are disabled (the document comes from a panel over the network).
 * The root must be `<tv>` and at least one `<channel>` is required: an empty but well-formed
 * `<tv/>` must never look like a successful EPG. Programme start/stop values stay available both
 * raw and as epoch seconds; the epoch is only set when the document carries an explicit UTC offset
 * (no timezone is invented).
 */
object XmltvParser {

    private val EPG_TIME = Regex("^(\\d{14})(?:\\s+([+-]\\d{4}))?$")

    fun parse(xml: String): XmltvDocument {
        if (xml.isBlank()) throw IngestException.empty("empty XMLTV document")
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        factory.isExpandEntityReferences = false
        // Harden against XXE; Android's parser supports these where available.
        trySetFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true)
        trySetFeature(factory, "http://xml.org/sax/features/external-general-entities", false)
        trySetFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false)
        trySetFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false)

        val document = try {
            factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        } catch (e: Exception) {
            throw IngestException.xml("malformed XMLTV: " + (e.message ?: e.javaClass.simpleName))
        }
        val root = document.documentElement
            ?: throw IngestException.xml("XMLTV document has no root element")
        if (root.tagName != "tv") throw IngestException.xml("XMLTV root must be <tv>, found <" + root.tagName + ">")

        val channels = ArrayList<XmltvChannel>()
        val channelNodes = root.getElementsByTagName("channel")
        for (index in 0 until channelNodes.length) {
            val element = channelNodes.item(index) as? Element ?: continue
            val id = element.getAttribute("id")
            if (id.isBlank()) throw IngestException.xml("channel[" + index + "] has no id")
            val names = element.getElementsByTagName("display-name")
            val displayName = if (names.length > 0) names.item(0).textContent.trim() else id
            val icons = element.getElementsByTagName("icon")
            val icon = if (icons.length > 0) {
                val src = (icons.item(0) as? Element)?.getAttribute("src")
                if (src.isNullOrBlank()) null else src
            } else {
                null
            }
            channels += XmltvChannel(id = id, displayName = displayName, iconUrl = icon)
        }
        if (channels.isEmpty()) throw IngestException.empty("XMLTV document has no channels")

        val programmes = ArrayList<XmltvProgramme>()
        val programmeNodes = root.getElementsByTagName("programme")
        for (index in 0 until programmeNodes.length) {
            val element = programmeNodes.item(index) as? Element ?: continue
            val channelId = element.getAttribute("channel")
            val start = element.getAttribute("start")
            val stop = element.getAttribute("stop")
            if (channelId.isBlank() || start.isBlank() || stop.isBlank()) {
                throw IngestException.xml("programme[" + index + "] needs channel, start and stop")
            }
            val title = firstText(element, "title")
            val description = firstText(element, "desc")
            programmes += XmltvProgramme(
                channelId = channelId,
                startRaw = start,
                stopRaw = stop,
                startEpochSeconds = parseEpochSeconds(start),
                stopEpochSeconds = parseEpochSeconds(stop),
                title = title,
                description = description,
            )
        }
        return XmltvDocument(channels = channels, programmes = programmes)
    }

    private fun firstText(parent: Element, tag: String): String {
        val nodes = parent.getElementsByTagName(tag)
        return if (nodes.length == 0) "" else nodes.item(0).textContent.trim()
    }

    private fun parseEpochSeconds(raw: String): Long? {
        val match = EPG_TIME.matchEntire(raw.trim()) ?: return null
        val offset = match.groupValues[2]
        if (offset.isEmpty()) return null
        val format = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        format.isLenient = false
        val position = ParsePosition(0)
        val parsed = format.parse(match.groupValues[1] + " " + offset, position) ?: return null
        if (position.index != match.groupValues[1].length + 1 + offset.length) return null
        return parsed.time / 1000L
    }

    private fun trySetFeature(factory: DocumentBuilderFactory, feature: String, value: Boolean) {
        try {
            factory.setFeature(feature, value)
        } catch (t: Throwable) {
            // Feature not supported by this parser; the remaining hardening still applies.
        }
    }
}
