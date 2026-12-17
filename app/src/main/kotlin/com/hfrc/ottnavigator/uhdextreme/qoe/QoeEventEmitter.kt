package com.hfrc.ottnavigator.uhdextreme.qoe

import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeDispatcher
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeEvent

/**
 * The enqueue-only boundary between the player thread and the QoE pipeline.
 *
 * Implementations must return immediately: the player path calls [emit] for every transition and
 * must never wait for a sink. The production implementation [QoeDispatcherEmitter] delegates to
 * [QoeDispatcher.dispatch], which is bounded and non-blocking; a broken dispatcher call is
 * contained by [QoePlayerObserver].
 */
fun interface QoeEventEmitter {
    fun emit(event: QoeEvent)
}

/** Production emitter: hands the event to the non-blocking [QoeDispatcher]. */
class QoeDispatcherEmitter(private val dispatcher: QoeDispatcher) : QoeEventEmitter {
    override fun emit(event: QoeEvent) {
        dispatcher.dispatch(event)
    }
}
