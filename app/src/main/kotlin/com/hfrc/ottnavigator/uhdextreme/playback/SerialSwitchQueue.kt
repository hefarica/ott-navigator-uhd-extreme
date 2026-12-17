package com.hfrc.ottnavigator.uhdextreme.playback

/**
 * Coalescing, single-flight switch queue for source changes and variant/quality changes.
 *
 * At most one switch action runs at a time. A request that arrives while a switch is in flight
 * replaces the pending one of its kind (source first), so 20 rapid zaps/quality presses cannot open 20
 * connections or race two ExoPlayer mutations. The action itself performs the Media3 call; the
 * queue owns ordering, coalescing and the single-flight guarantee.
 *
 * The executor is injectable: production posts to the main thread, tests run it synchronously or
 * on a controlled queue to prove the 20-change sequence never overlaps.
 */
class SerialSwitchQueue(
    private val executor: (Runnable) -> Unit = { runnable -> runnable.run() },
) {
    private val lock = Any()
    private var inFlight: Boolean = false
    private var pending: (() -> Unit)? = null
    // A quality key cannot evict an already accepted channel selection.
    private var pendingQuality: (() -> Unit)? = null
    private var lastSubmittedId: String? = null
    private var lastAppliedId: String? = null
    private var executedCount: Int = 0

    /** Submit a switch; IDs starting with "quality@" use the quality slot. */
    fun submit(id: String, action: () -> Unit) {
        synchronized(lock) {
            lastSubmittedId = id
            if (inFlight) {
                val job = { apply(id, action) }
                if (id.startsWith("quality@")) pendingQuality = job else pending = job
                return
            }
            inFlight = true
        }
        start(id, action)
    }

    fun isBusy(): Boolean = synchronized(lock) { inFlight }

    fun lastSubmitted(): String? = synchronized(lock) { lastSubmittedId }

    fun lastApplied(): String? = synchronized(lock) { lastAppliedId }

    fun executed(): Int = synchronized(lock) { executedCount }

    private fun start(id: String, action: () -> Unit) {
        executor(
            Runnable {
                try {
                    apply(id, action)
                } finally {
                    drain()
                }
            },
        )
    }

    private fun apply(id: String, action: () -> Unit) {
        synchronized(lock) {
            lastAppliedId = id
            executedCount++
        }
        action()
    }

    private fun drain() {
        val next: (() -> Unit)?
        synchronized(lock) {
            next = pending ?: pendingQuality
            if (pending != null) pending = null else pendingQuality = null
            if (next == null) inFlight = false
        }
        if (next != null) {
            // The pending lambda already captures its own id/action via apply(); run it directly.
            executor(Runnable { try { next() } finally { drain() } })
        }
    }
}
