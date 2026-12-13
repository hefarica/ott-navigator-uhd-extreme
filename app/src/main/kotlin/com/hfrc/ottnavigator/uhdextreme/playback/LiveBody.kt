package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.IOException

/** Exclusive to linear live TS. Never satisfy a resumable file request with a new live body. */
internal class LiveBody(
    private val source: DataSource,
    private val fault: () -> String? = { null },
    private val ahead: LiveReadAhead? = null,
    private val onCut: ((String) -> Unit)? = null,
) : DataSource by source {
    private var finished = false
    override fun open(dataSpec: DataSpec): Long {
        finished = false
        ahead?.reset()
        if (dataSpec.position != 0L) throw LiveBodyCut("range")
        source.open(dataSpec.buildUpon().setLength(C.LENGTH_UNSET.toLong()).build())
        return C.LENGTH_UNSET.toLong()
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (finished) return C.RESULT_END_OF_INPUT
        val n = try {
            // Even the one-shot test cut must not discard already staged bytes.
            when (if (ahead?.pending == true) null else fault()) {
                "eof" -> C.RESULT_END_OF_INPUT
                "io" -> throw IOException("lab read failure")
                else -> ahead?.read(buffer,offset,length) ?: source.read(buffer,offset,length)
            }
        } catch (e: IOException) {
            return finish("read",e)
        }
        if (n == C.RESULT_END_OF_INPUT) return finish("eof")
        return n
    }

    private fun finish(kind: String, cause: IOException? = null): Int {
        val notify = onCut ?: throw LiveBodyCut(kind,cause)
        finished = true
        // Do not wait for Media3 to propagate ENDED after the queue drains.
        // Close on the loader thread; the old queue is still available to the decoder.
        try { source.close() } catch (_: IOException) { }
        notify(kind)
        return C.RESULT_END_OF_INPUT
    }
}
internal class LiveBodyCut(val kind: String, cause: IOException? = null) : IOException("live body ended",cause)
