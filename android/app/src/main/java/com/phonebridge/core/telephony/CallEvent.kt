package com.phonebridge.core.telephony

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

enum class CallState { RINGING, ACTIVE, ENDED }

data class CallEvent(
    val state: CallState,
    val number: String? = null,
    val name: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

/** Шина событий: сюда пишут монитор и screening-сервис, читает сетевой слой (этап 4). */
object CallEventBus {
    private val _events = MutableSharedFlow<CallEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<CallEvent> = _events
    fun emit(e: CallEvent) { _events.tryEmit(e) }
}
