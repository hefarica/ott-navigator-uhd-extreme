package com.hfrc.ottnavigator.uhdextreme.module.ll

import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.DocumentBuilderFactory

/**
 * One `SegmentTimeline` `S` element: a segment duration and how many times it repeats.
 *
 * @property t the optional start time in timescale units.
 * @property d the segment duration in timescale units.
 * @property r the repeat count (0 means one segment).
 */
data class DashTimelineEntry(
    val t: Long?,
    val d: Long,
    val r: Long,
) {
    /** How many segments this entry declares. */
    val segmentCount: Int
        get() = (r + 1).toInt()
}

/**
 * The live-relevant subset of a DASH `SegmentTemplate`.
 *
 * @property timescale the template timescale.
 * @property duration the constant segment duration, when present.
 * @property startNumber the first `$Number$`, when present.
 * @property media the media template (`chunk-$RepresentationID$-$Number$.m4s` in the fixtures).
 * @property initialization the init template.
 * @property timeline the `SegmentTimeline` entries, empty when the template uses a constant
 *   duration instead.
 */
data class DashSegmentTemplate(
    val timescale: Long?,
    val duration: Long?,
    val startNumber: Long?,
    val media: String?,
    val initialization: String?,
    val timeline: List<DashTimelineEntry>,
) {
    /** How many segments the timeline declares; 0 when it declares none. */
    val segmentCount: Int
        get() = if (timeline.isEmpty()) 0 else timeline.sumOf { it.segmentCount }

    /** Nominal segment duration in seconds, from timescale+duration or the first timeline entry. */
    val segmentDurationSeconds: Double?
        get() {
            val scale = timescale ?: return null
            if (scale <= 0L) return null
            val units = duration ?: timeline.firstOrNull()?.d ?: return null
            return units.toDouble() / scale.toDouble()
        }
}

/**
 * The live-relevant subset of a DASH MPD.
 *
 * @property type the MPD `@type` (`static` / `dynamic`; the ffmpeg fixtures are static).
 * @property availabilityStartTimeMs the MPD wall-clock start, or null (the ffmpeg static
 *   fixtures omit it; the latency calculator then returns an explicit unknown).
 * @property mediaPresentationDurationMs the declared total duration, or null.
 * @property minBufferTimeMs the declared minimum buffer, or null.
 * @property segmentTemplates every `SegmentTemplate` found, in document order.
 */
data class DashManifest(
    val type: String?,
    val availabilityStartTimeMs: Long?,
    val mediaPresentationDurationMs: Long?,
    val minBufferTimeMs: Long?,
    val segmentTemplates: List<DashSegmentTemplate>,
) {
    /** The first template (the video one in the fixtures), or null. */
    val primaryTemplate: DashSegmentTemplate?
        get() = segmentTemplates.firstOrNull()

    /** Whether the MPD declares itself dynamic (a live presentation). */
    val isDynamic: Boolean
        get() = type?.equals("dynamic", ignoreCase = true) == true

    /** The segment count of the primary template, or 0. */
    val segmentCount: Int
        get() = primaryTemplate?.segmentCount ?: 0

    /** Whether any template carries a CMAF/fMP4 init segment and `.m4s` media template. */
    val usesFragmentedMp4: Boolean
        get() = segmentTemplates.any { template ->
            (template.initialization ?: "").endsWith(".m4s") &&
                (template.media ?: "").endsWith(".m4s")
        }
}

/**
 * A minimal DASH MPD parser for the live policy.
 *
 * It reads the MPD attributes and every `SegmentTemplate` (attributes plus `SegmentTimeline`
 * entries) and ignores everything else. XML parsing is hardened against DTD/external entities;
 * unknown or absent attributes stay null instead of being guessed.
 */
object DashManifestParser {

    /** Parse [xml]; throws IllegalArgumentException only when the document has no MPD root. */
    fun parse(xml: String): DashManifest {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        val document = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val root = document.documentElement ?: throw IllegalArgumentException("the MPD has no root element")

        val templates = mutableListOf<DashSegmentTemplate>()
        val templateNodes = root.getElementsByTagName("SegmentTemplate")
        for (index in 0 until templateNodes.length) {
            val element = templateNodes.item(index) as? Element ?: continue
            templates += templateOf(element)
        }
        return DashManifest(
            type = attribute(root, "type"),
            availabilityStartTimeMs = attribute(root, "availabilityStartTime")?.let { Iso8601.dateTimeMs(it) },
            mediaPresentationDurationMs = attribute(root, "mediaPresentationDuration")?.let { Iso8601.durationMs(it) },
            minBufferTimeMs = attribute(root, "minBufferTime")?.let { Iso8601.durationMs(it) },
            segmentTemplates = templates,
        )
    }

    private fun templateOf(element: Element): DashSegmentTemplate {
        val timeline = mutableListOf<DashTimelineEntry>()
        val entries = element.getElementsByTagName("S")
        for (index in 0 until entries.length) {
            val entry = entries.item(index) as? Element ?: continue
            val duration = attribute(entry, "d")?.toLongOrNull() ?: continue
            timeline += DashTimelineEntry(
                t = attribute(entry, "t")?.toLongOrNull(),
                d = duration,
                r = attribute(entry, "r")?.toLongOrNull() ?: 0L,
            )
        }
        return DashSegmentTemplate(
            timescale = attribute(element, "timescale")?.toLongOrNull(),
            duration = attribute(element, "duration")?.toLongOrNull(),
            startNumber = attribute(element, "startNumber")?.toLongOrNull(),
            media = attribute(element, "media"),
            initialization = attribute(element, "initialization"),
            timeline = timeline,
        )
    }

    private fun attribute(element: Element, name: String): String? {
        val value = element.getAttribute(name)
        return if (value.isNullOrEmpty()) null else value
    }
}

/** ISO-8601 helpers for the MPD attributes the live policy reads. */
internal object Iso8601 {
    private val DURATION = Regex(
        "^P(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+(?:\\.\\d+)?)S)?)?$",
    )
    private val PATTERNS = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
    )

    /** Parse an ISO-8601 duration (`PT16.0S`, `PT4S`, `P1DT2H`) into milliseconds. */
    fun durationMs(text: String): Long? {
        val match = DURATION.matchEntire(text.trim()) ?: return null
        val days = match.groupValues[1].toLongOrNull() ?: 0L
        val hours = match.groupValues[2].toLongOrNull() ?: 0L
        val minutes = match.groupValues[3].toLongOrNull() ?: 0L
        val seconds = match.groupValues[4].toDoubleOrNull() ?: 0.0
        val millis = (((days * 24L + hours) * 60L + minutes) * 60L + seconds.toLong()) * 1000L
        val fraction = ((seconds - seconds.toLong()) * 1000.0).toLong()
        return millis + fraction
    }

    /** Parse an ISO-8601 UTC timestamp such as `2026-12-10T10:00:00Z`. */
    fun dateTimeMs(text: String): Long? {
        for (pattern in PATTERNS) {
            val format = SimpleDateFormat(pattern, Locale.US)
            format.timeZone = TimeZone.getTimeZone("UTC")
            format.isLenient = false
            val position = ParsePosition(0)
            val date = format.parse(text.trim(), position) ?: continue
            if (position.index == text.trim().length) return date.time
        }
        return null
    }
}
