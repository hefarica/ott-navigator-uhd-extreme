package com.hfrc.ottnavigator.uhdextreme.ui

/**
 * One-shot gate. Defer the destructive write itself for ten seconds so undo
 * needs no copy of credentials, no preference restore and no disk write.
 */
internal class Plazo924 {
    private var started: Long? = null
    private var closed = false

    fun confirm(now: Long): Boolean {
        if (closed || started != null || now < 0) return false
        started = now
        return true
    }
    fun cancel() { closed = true }
    fun remaining(now: Long): Long {
        val start = started ?: return 0L
        return if (closed) 0L else (10000L - (now - start).coerceAtLeast(0L)).coerceAtLeast(0L)
    }
    fun take(now: Long): Boolean {
        if (started == null || closed || remaining(now) > 0L) return false
        closed = true
        return true
    }
}
