package com.hfrc.ottnavigator.uhdextreme.net

/**
 * The failure taxonomy of the ingestion layer.
 *
 * The app shows [message] inline; [code] is stable for logs and tests. Parsers fail loudly:
 * a missing, extra or wrongly-typed field is a [CODES] error, never a silently defaulted value.
 */
class IngestException(
    val code: String,
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause) {

    companion object {
        const val TRANSPORT: String = "transport"
        const val HTTP_STATUS: String = "http_status"
        const val AUTH_FAILED: String = "auth_failed"
        const val JSON_INVALID: String = "json_invalid"
        const val MISSING_FIELD: String = "missing_field"
        const val EXTRA_FIELD: String = "extra_field"
        const val WRONG_TYPE: String = "wrong_type"
        const val BASE64_INVALID: String = "base64_invalid"
        const val XML_INVALID: String = "xml_invalid"
        const val PLAYLIST_INVALID: String = "playlist_invalid"
        const val EMPTY_RESPONSE: String = "empty_response"
        const val INVALID_BASE_URL: String = "invalid_base_url"

        fun transport(detail: String, cause: Throwable? = null): IngestException =
            IngestException(TRANSPORT, detail, cause)

        fun http(status: Int, detail: String = ""): IngestException =
            IngestException(HTTP_STATUS, "HTTP " + status + if (detail.isEmpty()) "" else ": " + detail)

        fun auth(): IngestException = IngestException(AUTH_FAILED, "the panel rejected the credentials")

        fun json(detail: String): IngestException = IngestException(JSON_INVALID, detail)

        fun missing(path: String): IngestException =
            IngestException(MISSING_FIELD, "required field missing: " + path)

        fun extra(path: String): IngestException =
            IngestException(EXTRA_FIELD, "unexpected field: " + path)

        fun wrongType(path: String, expected: String): IngestException =
            IngestException(WRONG_TYPE, path + " must be " + expected)

        fun base64(path: String): IngestException =
            IngestException(BASE64_INVALID, path + " is not valid base64")

        fun xml(detail: String): IngestException = IngestException(XML_INVALID, detail)

        fun playlist(detail: String): IngestException = IngestException(PLAYLIST_INVALID, detail)

        fun empty(detail: String): IngestException = IngestException(EMPTY_RESPONSE, detail)

        fun invalidBaseUrl(detail: String): IngestException = IngestException(INVALID_BASE_URL, detail)
    }
}
