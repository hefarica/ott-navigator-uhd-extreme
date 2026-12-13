package com.hfrc.ottnavigator.uhdextreme.playback.net

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Media3 [DataSource] backed by [ResilientHttpEngine].
 *
 * It replaces the bare `DefaultHttpDataSource` for playback, so a 403/404/5xx/timeout is handled
 * by the resilient engine instead of reaching the player as a hard failure. Transfer listeners
 * are forwarded for Media3 statistics; the class keeps no password, header list or URL in a log.
 */
class ResilientDataSource(
    private val engineFactory: () -> ResilientHttpEngine,
) : DataSource {

    private val listeners = CopyOnWriteArrayList<TransferListener>()
    private var engine: ResilientHttpEngine? = null
    private var connection: ResilientHttpConnection? = null
    private var dataSpec: DataSpec? = null
    internal var liveSlot: LiveSlot? = null
    private var warmed: LiveHandoff? = null
    internal var traffic: com.hfrc.ottnavigator.uhdextreme.playback.LiveTraffic? = null
    internal fun availableBytes(): Int = connection?.availableBytes() ?: 0

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
    }

    override fun open(dataSpec: DataSpec): Long {
        close()
        this.dataSpec = dataSpec
        // Media3 reuses the same DataSource instance across load retries. A cancelled engine is
        // terminal, so every open gets a fresh one; reusing it would fail with "cancelled" and
        // trap live playback in a retry loop.
        val prime = if (dataSpec.position == 0L) liveSlot?.take() else null
        liveSlot = null
        warmed = prime
        val current = prime?.engine ?: engineFactory()
        engine = current
        val start = android.os.SystemClock.elapsedRealtime()
        val opened = prime?.connection ?: current.open(
            url = dataSpec.uri.toString(),
            position = dataSpec.position,
            requestedLength = dataSpec.length,
        )
        connection = opened
        if (dataSpec.uri.path?.contains("/live/") == true) {
            android.util.Log.i("UHDQOS","openMs=" + (android.os.SystemClock.elapsedRealtime()-start))
        }
        val spec = dataSpec
        for (listener in listeners) listener.onTransferInitializing(this, spec, true)
        for (listener in listeners) listener.onTransferStart(this, spec, true)
        return opened.length
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val opened = connection ?: return -1
        val prefix = warmed?.hasPrefix == true
        val read = warmed?.read(buffer,offset,length) ?: opened.read(buffer,offset,length)
        if (!prefix && read > 0) traffic?.received(read,android.os.SystemClock.elapsedRealtime())
        if (read > 0) {
            val spec = dataSpec
            if (spec != null) {
                for (listener in listeners) listener.onBytesTransferred(this, spec, true, read)
            }
        }
        return read
    }

    override fun getUri(): Uri? = connection?.url?.let { Uri.parse(it) } ?: dataSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        connection?.responseHeaders ?: emptyMap()

    override fun close() {
        val opened = connection
        connection = null
        warmed = null
        val current = engine
        engine = null
        current?.cancel()
        if (opened != null) {
            try {
                opened.close()
            } finally {
                val spec = dataSpec
                if (spec != null) {
                    for (listener in listeners) listener.onTransferEnd(this, spec, true)
                }
            }
        }
    }

    /** One resilient data source per Media3 load; the engine is created per open. */
    class Factory(
        private val engineFactory: () -> ResilientHttpEngine,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = ResilientDataSource(engineFactory)
    }
}
