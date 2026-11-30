package com.phonebridge.core.telephony

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.telecom.TelecomManager

/** Управление звонком по командам с ПК. Mute/маршрутизация потребуют InCallService (этап 7). */
class CallController(private val context: Context) {
    private val telecom = context.getSystemService(TelecomManager::class.java)

    @SuppressLint("MissingPermission")
    fun answer() = telecom.acceptRingingCall()          // ANSWER_PHONE_CALLS

    @SuppressLint("MissingPermission")
    fun endOrReject(): Boolean = telecom.endCall()      // ANSWER_PHONE_CALLS, API 28+

    @SuppressLint("MissingPermission")
    fun dial(number: String) =                          // CALL_PHONE
        telecom.placeCall(Uri.fromParts("tel", number, null), null)
}
