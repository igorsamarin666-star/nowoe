package com.phonebridge.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import android.provider.ContactsContract
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun Context.granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

data class ContactItem(val name: String, val number: String)

data class CallItem(val number: String, val name: String?, val type: Int, val date: Long, val duration: Int) {
    val title: String get() = if (name.isNullOrBlank()) number.ifBlank { "Скрытый номер" } else name
    val dirText: String get() = when (type) {
        CallLog.Calls.INCOMING_TYPE -> "Входящий"
        CallLog.Calls.OUTGOING_TYPE -> "Исходящий"
        CallLog.Calls.MISSED_TYPE -> "Пропущенный"
        else -> "Другой"
    }
    val subtitle: String get() = "$dirText • " + SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(date))
}

object ContactsRepo {
    fun load(ctx: Context): List<ContactItem> {
        if (!ctx.granted(Manifest.permission.READ_CONTACTS)) return emptyList()
        val out = ArrayList<ContactItem>()
        val p = ContactsContract.CommonDataKinds.Phone
        ctx.contentResolver.query(
            p.CONTENT_URI, arrayOf(p.DISPLAY_NAME, p.NUMBER), null, null, "${p.DISPLAY_NAME} COLLATE NOCASE ASC"
        )?.use { c -> while (c.moveToNext()) out.add(ContactItem(c.getString(0) ?: "", c.getString(1) ?: "")) }
        return out
    }
}

object CallLogRepo {
    fun load(ctx: Context, limit: Int = 200): List<CallItem> {
        if (!ctx.granted(Manifest.permission.READ_CALL_LOG)) return emptyList()
        val out = ArrayList<CallItem>()
        ctx.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
            null, null, "${CallLog.Calls.DATE} DESC"
        )?.use { c ->
            while (c.moveToNext() && out.size < limit)
                out.add(CallItem(c.getString(0) ?: "", c.getString(1), c.getInt(2), c.getLong(3), c.getInt(4)))
        }
        return out
    }
}
