package com.phonebridge.core.network

import kotlinx.coroutines.flow.MutableStateFlow

/** Состояние соединения для интерфейса. */
object BridgeState {
    val status = MutableStateFlow("Не запущено")
    val fingerprint = MutableStateFlow("")
    val connected = MutableStateFlow(false)
    val running = MutableStateFlow(false)
}
