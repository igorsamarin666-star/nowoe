package com.phonebridge.core.telephony

import android.content.Context
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager

/** Следит за состоянием звонка (API 31+: TelephonyCallback). Номер берётся из screening-сервиса. */
class CallStateMonitor(private val context: Context) {
    private val tm = context.getSystemService(TelephonyManager::class.java)
    private var cb: Callback? = null

    private class Callback : TelephonyCallback(), TelephonyCallback.CallStateListener {
        override fun onCallStateChanged(state: Int) {
            when (state) {
                TelephonyManager.CALL_STATE_OFFHOOK -> CallEventBus.emit(CallEvent(CallState.ACTIVE))
                TelephonyManager.CALL_STATE_IDLE -> CallEventBus.emit(CallEvent(CallState.ENDED))
                // RINGING с номером приходит из PbCallScreeningService
            }
        }
    }

    /** Нужно разрешение READ_PHONE_STATE. */
    fun start() {
        if (cb != null) return
        cb = Callback().also { tm.registerTelephonyCallback(context.mainExecutor, it) }
    }

    fun stop() {
        cb?.let { tm.unregisterTelephonyCallback(it) }
        cb = null
    }
}
