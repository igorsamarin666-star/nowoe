package com.phonebridge.core.network

import android.content.Context
import java.util.UUID

/** Настройки подключения. Токен хранится в приватном хранилище приложения. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("pb", Context.MODE_PRIVATE)

    var host: String
        get() = sp.getString("host", "") ?: ""
        set(v) { sp.edit().putString("host", v).apply() }
    val port: Int get() = 48800
    var code: String
        get() = sp.getString("code", "") ?: ""
        set(v) { sp.edit().putString("code", v).apply() }
    var token: String?
        get() = sp.getString("token", null)
        set(v) { sp.edit().putString("token", v).apply() }
    var pinnedFp: String?
        get() = sp.getString("pinnedFp", null)
        set(v) { sp.edit().putString("pinnedFp", v).apply() }
    val deviceId: String
        get() = sp.getString("deviceId", null) ?: UUID.randomUUID().toString().also { sp.edit().putString("deviceId", it).apply() }

    var theme: String
        get() = sp.getString("theme", "system") ?: "system"
        set(v) { sp.edit().putString("theme", v).apply() }
    var autoConnect: Boolean
        get() = sp.getBoolean("auto", true)
        set(v) { sp.edit().putBoolean("auto", v).apply() }

    fun clearPairing() { sp.edit().remove("token").remove("pinnedFp").remove("code").apply() }
}
