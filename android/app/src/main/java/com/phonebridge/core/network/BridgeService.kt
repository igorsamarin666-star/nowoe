package com.phonebridge.core.network

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.phonebridge.core.telephony.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.util.UUID

/** Foreground-служба: держит соединение с ПК, пересылает события звонков, исполняет команды ПК. */
class BridgeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var prefs: Prefs
    private var client: PcClient? = null
    private var pairing = false
    private var stopped = false
    private var retry = 0
    private var reconnectJob: Job? = null
    private var eventsJob: Job? = null
    private var monitor: CallStateMonitor? = null
    private val controller by lazy { CallController(this) }
    @Volatile private var authed = false
    private var callId: String? = null
    private var wasActive = false

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        prefs = Prefs(this)
        BridgeState.running.value = true
        startForeground(1, notification("Связь с ПК"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        pairing = intent?.getBooleanExtra("pairing", false) ?: false
        stopped = false
        retry = 0
        if (monitor == null && checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED) {
            monitor = CallStateMonitor(this).also { it.start() }
        }
        if (eventsJob == null) eventsJob = scope.launch { CallEventBus.events.collect { handleCall(it) } }
        connect()
        return START_STICKY
    }

    private fun notification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("bridge", "PhoneBridge", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, "bridge").setContentTitle("PhoneBridge").setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_call).setOngoing(true).build()
    }

    private fun connect() {
        reconnectJob?.cancel()
        client?.close()
        authed = false
        BridgeState.connected.value = false
        if (prefs.host.isBlank()) { BridgeState.status.value = "Укажите адрес ПК"; return }
        if (!pairing && prefs.token == null) { BridgeState.status.value = "Не сопряжено: выполните сопряжение"; return }
        BridgeState.status.value = "Подключение к ${prefs.host}..."
        val c = PcClient(prefs, pairing, ::onOpen, ::onMessage, ::onClosed)
        client = c
        c.connect()
    }

    private fun short(fp: String) = fp.take(12).chunked(4).joinToString("-")

    private fun onOpen(fp: String) {
        if (pairing) {
            BridgeState.fingerprint.value = short(fp)
            BridgeState.status.value = "Ожидание подтверждения на ПК. Сверьте отпечаток: ${short(fp)}"
            client?.send(Proto.frame("pair.request", JSONObject()
                .put("deviceId", prefs.deviceId).put("name", Build.MODEL).put("code", prefs.code)))
        } else {
            client?.send(Proto.frame("hello", JSONObject().put("deviceId", prefs.deviceId).put("token", prefs.token)))
        }
    }

    private fun onMessage(type: String, id: String, p: JSONObject) {
        when (type) {
            "pair.result" -> {
                if (p.optBoolean("ok")) {
                    prefs.token = p.optString("token")
                    prefs.pinnedFp = client?.seenFingerprint
                    prefs.code = ""
                    pairing = false
                    markConnected()
                } else {
                    stopped = true
                    BridgeState.status.value = "ПК отклонил сопряжение"
                }
            }
            "hello.ok" -> markConnected()
            "call.action" -> when (p.optString("action")) {
                "answer" -> controller.answer()
                "reject", "end" -> controller.endOrReject()
            }
            "call.dial" -> p.optString("number").takeIf { it.isNotBlank() }?.let { controller.dial(it) }
            "error" -> {
                BridgeState.status.value = p.optString("message", "Ошибка")
                if (pairing) stopped = true
            }
        }
    }

    private fun markConnected() {
        authed = true
        retry = 0
        BridgeState.connected.value = true
        BridgeState.status.value = "Подключено к ПК. Отпечаток ПК: ${short(prefs.pinnedFp ?: "")}"
        client?.send(Proto.frame("voice.capabilities", JSONObject().put("hybrid", true).put("voip", false).put("mute", false)))
    }

    private fun onClosed(reason: String) {
        authed = false
        BridgeState.connected.value = false
        BridgeState.status.value = "Нет связи: $reason"
        if (stopped || pairing || prefs.token == null) return
        val delaySec = minOf(30L, 1L shl minOf(retry, 5))
        retry++
        reconnectJob = scope.launch { delay(delaySec * 1000); if (!stopped) connect() }
    }

    private fun handleCall(e: CallEvent) {
        if (!authed) return
        when (e.state) {
            CallState.RINGING -> {
                callId = UUID.randomUUID().toString(); wasActive = false
                client?.send(Proto.frame("call.incoming", JSONObject()
                    .put("callId", callId).put("number", e.number ?: "").put("name", e.name ?: "")))
            }
            CallState.ACTIVE -> {
                if (callId == null) callId = UUID.randomUUID().toString()
                wasActive = true
                client?.send(Proto.frame("call.state", JSONObject().put("callId", callId).put("state", "active")))
            }
            CallState.ENDED -> {
                val id = callId ?: return
                val st = if (wasActive) "ended" else "missed"
                client?.send(Proto.frame("call.state", JSONObject().put("callId", id).put("state", st)))
                callId = null
            }
        }
    }

    override fun onDestroy() {
        stopped = true
        reconnectJob?.cancel()
        client?.close()
        monitor?.stop()
        scope.cancel()
        BridgeState.connected.value = false
        BridgeState.running.value = false
        BridgeState.status.value = "Остановлено"
        super.onDestroy()
    }
}
