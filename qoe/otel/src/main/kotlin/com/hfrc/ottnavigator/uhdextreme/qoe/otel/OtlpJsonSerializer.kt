package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.sdk.trace.data.SpanData

/**
 * Minimal OTLP/HTTP JSON serializer for the spans this module produces.
 *
 * Only the fields the collector needs are written: resource (`service.name`), scope
 * (`name`/`version`) and one entry per span (ids, name, kind, start/end nanoseconds, attributes
 * and status). The payload follows the OTLP JSON mapping (`intValue` is a string, as proto3 JSON
 * requires); it makes no semconv claim.
 *
 * Deliberately dependency-free: no protobuf, no OkHttp, no grpc — the exporter posts this string
 * through `java.net.HttpURLConnection`.
 */
internal object OtlpJsonSerializer {

    private const val STATUS_CODE_ERROR = 2

    /**
     * Serializes [spans] as one OTLP/HTTP JSON traces request.
     *
     * @param serviceName value of the `service.name` resource attribute.
     * @param spanData spans to serialize; must not be empty.
     */
    fun serialize(serviceName: String, spans: Collection<SpanData>): String {
        require(spans.isNotEmpty()) { "cannot serialize an empty span batch" }

        val json = StringBuilder(512 + spans.size * 512)
        json.append("{\"resourceSpans\":[{")
        json.append("\"resource\":{\"attributes\":[")
        appendAttribute(json, "service.name", serviceName)
        json.append("]},")

        json.append("\"scopeSpans\":[{")
        val scope = spans.first().instrumentationScopeInfo
        json.append("\"scope\":{\"name\":")
        appendJsonString(json, scope.name)
        scope.version?.let { version ->
            json.append(",\"version\":")
            appendJsonString(json, version)
        }
        json.append("},")

        json.append("\"spans\":[")
        var first = true
        for (span in spans) {
            if (!first) json.append(',')
            first = false
            appendSpan(json, span)
        }
        json.append("]}]}]}")
        return json.toString()
    }

    private fun appendSpan(json: StringBuilder, span: SpanData) {
        json.append('{')
        json.append("\"traceId\":")
        appendJsonString(json, span.traceId)
        json.append(",\"spanId\":")
        appendJsonString(json, span.spanId)
        val parentSpanId = span.parentSpanId
        if (parentSpanId.isNotEmpty()) {
            json.append(",\"parentSpanId\":")
            appendJsonString(json, parentSpanId)
        }
        json.append(",\"name\":")
        appendJsonString(json, span.name)
        json.append(",\"kind\":").append(kindCode(span.kind))
        json.append(",\"startTimeUnixNano\":").append(span.startEpochNanos)
        json.append(",\"endTimeUnixNano\":").append(span.endEpochNanos)

        json.append(",\"attributes\":[")
        var first = true
        for (entry in span.attributes.asMap().entries) {
            if (!first) json.append(',')
            first = false
            appendAttribute(json, entry.key.key, entry.value)
        }
        json.append(']')

        val status = span.status
        if (status.statusCode == io.opentelemetry.api.trace.StatusCode.ERROR) {
            json.append(",\"status\":{\"code\":").append(STATUS_CODE_ERROR)
            if (status.description.isNotEmpty()) {
                json.append(",\"message\":")
                appendJsonString(json, status.description)
            }
            json.append('}')
        }
        json.append('}')
    }

    private fun kindCode(kind: SpanKind): Int = when (kind) {
        SpanKind.INTERNAL -> 1
        SpanKind.SERVER -> 2
        SpanKind.CLIENT -> 3
        SpanKind.PRODUCER -> 4
        SpanKind.CONSUMER -> 5
    }

    private fun appendAttribute(
        json: StringBuilder,
        key: String,
        value: Any?,
    ) {
        json.append("{\"key\":")
        appendJsonString(json, key)
        json.append(",\"value\":{")
        when (value) {
            is String -> {
                json.append("\"stringValue\":")
                appendJsonString(json, value)
            }

            is Boolean -> json.append("\"boolValue\":").append(value)
            is Long, is Int, is Short, is Byte ->
                json.append("\"intValue\":\"").append(value.toString()).append('"')

            is Double -> json.append("\"doubleValue\":").append(value)
            else -> {
                // Unknown attribute type: serialize its toString as a string rather than failing.
                json.append("\"stringValue\":")
                appendJsonString(json, value.toString())
            }
        }
        json.append("}}")
    }

    private fun appendJsonString(json: StringBuilder, value: String) {
        json.append('"')
        for (character in value) {
            when (character) {
                '"' -> json.append("\\\"")
                '\\' -> json.append("\\\\")
                '\n' -> json.append("\\n")
                '\r' -> json.append("\\r")
                '\t' -> json.append("\\t")
                '\b' -> json.append("\\b")
                '\u000C' -> json.append("\\f")
                else -> if (character < ' ') {
                    json.append("\\u").append(character.code.toString(16).padStart(4, '0'))
                } else {
                    json.append(character)
                }
            }
        }
        json.append('"')
    }
}
