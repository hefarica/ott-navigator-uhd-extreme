package com.hfrc.ottnavigator.uhdextreme.playback.net

import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException

/** What kind of HTTP failure the playback data source observed. */
enum class HttpFailureKind {
    /** 401: authentication missing/expired; the injectable hook may refresh the token. */
    UNAUTHORIZED,

    /** 403: a token/URL may have expired; the injectable hook can rotate it. */
    FORBIDDEN,

    /** 404: the current URL is gone; the injectable hook may re-resolve it. */
    NOT_FOUND,

    /** Any other 4xx: a client error that is not retried. */
    CLIENT_ERROR,

    /** 5xx: retried with exponential backoff + jitter. */
    SERVER_ERROR,

    /** Connect/read timeout: retried. */
    TIMEOUT,

    /** Socket/IO failure: retried. */
    NETWORK,

    /** A response or failure this layer cannot classify. */
    UNEXPECTED,
}

/**
 * One classified failure.
 *
 * @property statusCode the HTTP status when a response arrived, else null.
 * @property detail a short reason. It never contains a credential-bearing URL: the data source
 *   never puts the URL in a message or a log line.
 */
data class HttpFailure(
    val kind: HttpFailureKind,
    val statusCode: Int? = null,
    val detail: String = "",
)

/** Raised by the resilient engine as an [IOException] so Media3 sees a normal data-source error. */
class ResilientHttpException(
    val failure: HttpFailure,
    cause: Throwable? = null,
) : IOException(
    failure.kind.name + (failure.statusCode?.let { " (HTTP " + it + ")" } ?: "") +
        (if (failure.detail.isEmpty()) "" else ": " + failure.detail),
    cause,
)

/**
 * Maps an HTTP status or an exception to [HttpFailureKind]. Kept free of Android/Media3 types so
 * every branch can be unit-tested on the JVM.
 */
object HttpFailureClassifier {

    fun fromStatus(status: Int): HttpFailure = when {
        status == 401 -> HttpFailure(HttpFailureKind.UNAUTHORIZED, status)
        status == 403 -> HttpFailure(HttpFailureKind.FORBIDDEN, status)
        status == 404 -> HttpFailure(HttpFailureKind.NOT_FOUND, status)
        status in 400..499 -> HttpFailure(HttpFailureKind.CLIENT_ERROR, status)
        status in 500..599 -> HttpFailure(HttpFailureKind.SERVER_ERROR, status)
        else -> HttpFailure(HttpFailureKind.UNEXPECTED, status)
    }

    fun fromException(exception: Throwable): HttpFailure = when (exception) {
        is SocketTimeoutException -> HttpFailure(HttpFailureKind.TIMEOUT, detail = "timeout")
        is InterruptedIOException -> HttpFailure(HttpFailureKind.TIMEOUT, detail = "interrupted")
        is IOException -> HttpFailure(HttpFailureKind.NETWORK, detail = exception.javaClass.simpleName)
        else -> HttpFailure(HttpFailureKind.UNEXPECTED, detail = exception.javaClass.simpleName)
    }
}
