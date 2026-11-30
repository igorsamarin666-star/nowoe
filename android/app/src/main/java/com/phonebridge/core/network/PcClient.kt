package com.phonebridge.core.network

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/**
 * WSS-клиент с закреплением сертификата (pinning).
 * pairing=true: принимаем любой сертификат и запоминаем отпечаток (его сверяют с ПК глазами).
 * pairing=false: сертификат обязан совпасть с сохранённым отпечатком.
 */
class PcClient(
    private val prefs: Prefs,
    private val pairing: Boolean,
    private val onOpen: (fingerprint: String) -> Unit,
    private val onMessage: (type: String, id: String, payload: JSONObject) -> Unit,
    private val onClosed: (reason: String) -> Unit,
) {
    @Volatile var seenFingerprint: String? = null
    @Volatile private var dead = false
    private var ws: WebSocket? = null

    private fun sha256Hex(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02X".format(it) }

    fun connect() {
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                val fp = sha256Hex(chain[0].encoded)
                seenFingerprint = fp
                if (!pairing && prefs.pinnedFp != fp) throw CertificateException("Отпечаток ПК не совпал")
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }
        val ctx = SSLContext.getInstance("TLS").apply { init(null, arrayOf(tm), null) }
        val client = OkHttpClient.Builder()
            .sslSocketFactory(ctx.socketFactory, tm)
            .hostnameVerifier { _, _ -> true } // личность проверяется отпечатком, не именем
            .connectTimeout(8, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
        val req = Request.Builder().url("wss://${prefs.host}:${prefs.port}/pb").build()
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!dead) onOpen(seenFingerprint ?: "")
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (dead) return
                try {
                    val o = JSONObject(text)
                    onMessage(o.getString("type"), o.optString("id"), o.optJSONObject("payload") ?: JSONObject())
                } catch (_: Exception) {}
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!dead) onClosed("Соединение закрыто")
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!dead) onClosed(t.message ?: "Ошибка соединения")
            }
        })
    }

    fun send(text: String): Boolean = ws?.send(text) ?: false

    fun close() {
        dead = true
        ws?.close(1000, null)
    }
}
