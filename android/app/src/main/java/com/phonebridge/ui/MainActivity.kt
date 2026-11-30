package com.phonebridge.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.phonebridge.core.network.BridgeService
import com.phonebridge.core.network.BridgeState
import com.phonebridge.core.network.Prefs
import com.phonebridge.core.telephony.CallEvent
import com.phonebridge.core.telephony.CallEventBus
import com.phonebridge.core.telephony.CallState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = Prefs(this)
        if (prefs.autoConnect && prefs.token != null && prefs.host.isNotBlank() && !BridgeState.running.value) {
            runCatching { startForegroundService(Intent(this, BridgeService::class.java).putExtra("pairing", false)) }
        }
        setContent { PhoneBridgeApp(prefs) }
    }
}

@Composable
fun PhoneBridgeApp(prefs: Prefs) {
    var theme by remember { mutableStateOf(prefs.theme) }
    val dark = when (theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val ctx = LocalContext.current
    MaterialTheme(colorScheme = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)) {
        Shell(theme) { theme = it; prefs.theme = it }
    }
}

@Composable
private fun Shell(theme: String, onTheme: (String) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var current by remember { mutableStateOf<CallEvent?>(null) }
    LaunchedEffect(Unit) {
        CallEventBus.events.collect { e ->
            current = when (e.state) {
                CallState.RINGING -> e
                CallState.ACTIVE -> CallEvent(CallState.ACTIVE, current?.number, current?.name)
                CallState.ENDED -> null
            }
        }
    }
    LaunchedEffect(current?.state) { if (current?.state == CallState.RINGING) tab = 1 }

    val items = listOf(
        "Главная" to Icons.Filled.Home, "Звонки" to Icons.Filled.Call, "Контакты" to Icons.Filled.Person,
        "История" to Icons.Filled.DateRange, "Настройки" to Icons.Filled.Settings
    )
    Scaffold(bottomBar = {
        NavigationBar {
            items.forEachIndexed { i, (label, icon) ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icon, label) }, label = { Text(label) })
            }
        }
    }) { pad ->
        Box(Modifier.padding(pad)) {
            when (tab) {
                0 -> HomeScreen()
                1 -> CallsScreen(current)
                2 -> ContactsScreen()
                3 -> HistoryScreen()
                else -> SettingsScreen(theme, onTheme)
            }
        }
    }
}
