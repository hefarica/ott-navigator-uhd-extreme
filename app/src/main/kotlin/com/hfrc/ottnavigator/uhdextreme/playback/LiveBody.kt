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
    private var zapTicket = com.hfrc.ottnavigator.lab.ZapSession.ticket()
    private var zapOwner = cristal.voraz.Wire.zapOwner()
    fun zapLease(serial: Long, owner: Any?) {
        zapTicket = serial
        zapOwner = owner
    }
    private fun verifyLease() {
        if (zapTicket != com.hfrc.ottnavigator.lab.ZapSession.ticket() || zapOwner !== cristal.voraz.Wire.zapOwner())
            throw java.io.InterruptedIOException("retired TS source")
    }
    override fun open(dataSpec: DataSpec): Long {
        verifyLease()
        finished = false
        ahead?.reset()
        ahead?.bindQueue(source)
        if (dataSpec.position != 0L) throw LiveBodyCut("range")
        source.open(dataSpec.buildUpon().setLength(C.LENGTH_UNSET.toLong()).build())
        try {
            verifyLease()
            if (!cristal.voraz.Wire.attachFrom(zapOwner,source))
                throw java.io.InterruptedIOException("retired TS open")
        } catch (e: java.io.InterruptedIOException) {
            try { source.close() } catch (_: IOException) { }
            throw e
        }
        return C.LENGTH_UNSET.toLong()
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (finished) return C.RESULT_END_OF_INPUT
        verifyLease()
        val n = try {
            // Even the one-shot test cut must not discard already staged bytes.
            when (if (ahead?.pending == true) null else fault()) {
                "eof" -> C.RESULT_END_OF_INPUT
                "io" -> throw IOException("lab read failure")
                else -> ahead?.read(buffer,offset,length) ?: source.read(buffer,offset,length)
            }
        } catch (e: IOException) {
            verifyLease()
            return finish("read",e)
        }
        verifyLease()
        if (n == C.RESULT_END_OF_INPUT) return finish("eof")
        cristal.voraz.Wire.extracted(source,n)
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
