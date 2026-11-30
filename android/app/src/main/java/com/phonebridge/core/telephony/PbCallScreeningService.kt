package com.phonebridge.core.telephony

import android.telecom.Call
import android.telecom.CallScreeningService

/**
 * Даёт номер входящего звонка без READ_CALL_LOG. Звонок НЕ блокирует.
 * Требует роль ROLE_CALL_SCREENING (запрашивается в MainActivity).
 */
class PbCallScreeningService : CallScreeningService() {
    override fun onScreenCall(details: Call.Details) {
        if (details.callDirection == Call.Details.DIRECTION_INCOMING) {
            val number = details.handle?.schemeSpecificPart
            val name = ContactResolver(this).nameFor(number)
            CallEventBus.emit(CallEvent(CallState.RINGING, number, name))
        }
        respondToCall(details, CallResponse.Builder().build())
    }
}
