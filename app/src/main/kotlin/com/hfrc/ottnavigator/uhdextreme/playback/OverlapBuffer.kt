package com.hfrc.ottnavigator.uhdextreme.playback

/**
 * MPEG-TS readers announce a sample AFTER writing its bytes, possibly including a
 * prefix of the next sample (offset). While seeking to the last submitted frame,
 * keep only that sample and prefix, never feed discarded data to Media3's allocator.
 * Released on first accepted sample. No per-frame work after the splice.
 */
internal class OverlapBuffer(private val cap: Int) {
    var bytes = ByteArray(minOf(4096,cap))
        private set
    var size = 0
        private set

    fun append(src: ByteArray, position: Int, length: Int) {
        if (length < 0 || length > cap - size) throw StaleLiveTransport()
        if (size + length > bytes.size) {
            bytes = bytes.copyOf(minOf(cap,maxOf(size + length,bytes.size * 2)))
        }
        src.copyInto(bytes,size,position,position + length)
        size += length
    }

    fun discard(offset: Int) {
        if (offset !in 0..size) throw StaleLiveTransport()
        if (offset > 0) bytes.copyInto(bytes,0,size-offset,size)
        size = offset
    }
}
