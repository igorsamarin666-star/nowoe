package com.phonebridge.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.phonebridge.core.network.BridgeService
import com.phonebridge.core.network.BridgeState
import com.phonebridge.core.network.Prefs
import com.phonebridge.core.telephony.CallController
import com.phonebridge.core.telephony.CallEvent
import com.phonebridge.core.telephony.CallState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val ALL_PERMS = arrayOf(
    Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG,
    Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.CALL_PHONE, Manifest.permission.POST_NOTIFICATIONS
)

private fun dial(ctx: Context, number: String) {
    if (number.isNotBlank() && ctx.granted(Manifest.permission.CALL_PHONE)) runCatching { CallController(ctx).dial(number) }
}

@Composable
private fun PbCard(content: @Composable ColumnScope.() -> Unit) = Card(
    Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }

@Composable private fun Title(t: String) = Text(t, style = MaterialTheme.typography.headlineSmall)
@Composable private fun Section(t: String) = Text(t, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

@Composable
private fun Page(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp), content = content
)

// ---------- Главная ----------
@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    val connected by BridgeState.connected.collectAsState()
    val status by BridgeState.status.collectAsState()
    var number by remember { mutableStateOf("") }
    var last by remember { mutableStateOf<CallItem?>(null) }
    LaunchedEffect(Unit) { last = withContext(Dispatchers.IO) { CallLogRepo.load(ctx, 1).firstOrNull() } }

    Page {
        Title("Главная")
        PbCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(if (connected) Color(0xFF2E7D32) else Color.Gray))
                Text(if (connected) "ПК подключён" else "ПК не подключён", style = MaterialTheme.typography.titleMedium)
            }
            Text(status, style = MaterialTheme.typography.bodySmall)
            Text(last?.let { "Последний звонок: ${it.title}, ${it.subtitle}" } ?: "Последний звонок: нет данных",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PbCard {
            Text("Быстрый набор", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(number, { number = it }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Номер телефона") }, shape = RoundedCornerShape(16.dp))
            Button({ dial(ctx, number.trim()) }, Modifier.fillMaxWidth()) { Text("Позвонить") }
        }
    }
}

// ---------- Звонки ----------
@Composable
fun CallsScreen(current: CallEvent?) {
    val ctx = LocalContext.current
    Page {
        Title("Звонки")
        if (current == null) {
            Text("Нет активного звонка", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else PbCard {
            Text(if (current.state == CallState.ACTIVE) "Идёт разговор" else "Входящий звонок", style = MaterialTheme.typography.labelLarge)
            Text(current.name ?: "Неизвестный номер", style = MaterialTheme.typography.titleLarge)
            Text(current.number ?: "")
            if (current.state == CallState.RINGING) {
                Button({ runCatching { CallController(ctx).answer() } }, Modifier.fillMaxWidth()) { Text("Принять") }
                OutlinedButton({ runCatching { CallController(ctx).endOrReject() } }, Modifier.fillMaxWidth()) { Text("Отклонить") }
            } else {
                Button({ runCatching { CallController(ctx).endOrReject() } }, Modifier.fillMaxWidth()) { Text("Завершить") }
            }
        }
    }
}

// ---------- Контакты ----------
@Composable
fun ContactsScreen() {
    val ctx = LocalContext.current
    var all by remember { mutableStateOf<List<ContactItem>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var hasPerm by remember { mutableStateOf(ctx.granted(Manifest.permission.READ_CONTACTS)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPerm = it }
    LaunchedEffect(hasPerm) { if (hasPerm) all = withContext(Dispatchers.IO) { ContactsRepo.load(ctx) } }
    val shown = remember(all, query) {
        if (query.isBlank()) all else all.filter { it.name.contains(query, true) || it.number.contains(query) }
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("Контакты")
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text("Поиск по имени или номеру") },
            leadingIcon = { Icon(Icons.Filled.Search, null) }, shape = RoundedCornerShape(16.dp))
        if (!hasPerm) {
            Text("Нет доступа к контактам")
            Button({ launcher.launch(Manifest.permission.READ_CONTACTS) }) { Text("Разрешить") }
        } else if (shown.isEmpty()) {
            Text("Контактов нет", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else LazyColumn(Modifier.weight(1f)) {
            items(shown) { c ->
                ListItem(
                    headlineContent = { Text(c.name) },
                    supportingContent = { Text(c.number) },
                    trailingContent = { IconButton({ dial(ctx, c.number) }) { Icon(Icons.Filled.Call, "Позвонить") } },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
        }
    }
}

// ---------- История ----------
@Composable
fun HistoryScreen() {
    val ctx = LocalContext.current
    var all by remember { mutableStateOf<List<CallItem>>(emptyList()) }
    var filter by remember { mutableIntStateOf(0) }
    var hasPerm by remember { mutableStateOf(ctx.granted(Manifest.permission.READ_CALL_LOG)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPerm = it }
    LaunchedEffect(hasPerm) { if (hasPerm) all = withContext(Dispatchers.IO) { CallLogRepo.load(ctx) } }
    val shown = remember(all, filter) { if (filter == 0) all else all.filter { it.type == filter } }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Title("История")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Все", "Входящие", "Исходящие", "Пропущенные").forEachIndexed { i, t ->
                FilterChip(selected = filter == i, onClick = { filter = i }, label = { Text(t) })
            }
        }
        if (!hasPerm) {
            Text("Нет доступа к журналу вызовов")
            Button({ launcher.launch(Manifest.permission.READ_CALL_LOG) }) { Text("Разрешить") }
        } else if (shown.isEmpty()) {
            Text("История пуста.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else LazyColumn(Modifier.weight(1f)) {
            items(shown) { c ->
                ListItem(
                    headlineContent = { Text(c.title) },
                    supportingContent = { Text(c.subtitle) },
                    trailingContent = { IconButton({ dial(ctx, c.number) }) { Icon(Icons.Filled.Call, "Позвонить") } },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
        }
    }
}

// ---------- Настройки ----------
@Composable
fun SettingsScreen(theme: String, onTheme: (String) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var host by remember { mutableStateOf(prefs.host) }
    var code by remember { mutableStateOf("") }
    var auto by remember { mutableStateOf(prefs.autoConnect) }
    val status by BridgeState.status.collectAsState()
    val connected by BridgeState.connected.collectAsState()
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    fun start(pairing: Boolean) {
        prefs.host = host.trim()
        if (pairing) prefs.code = code.trim()
        ctx.startForegroundService(Intent(ctx, BridgeService::class.java).putExtra("pairing", pairing))
    }

    Page {
        Title("Настройки")
        Section("Подключение к ПК")
        PbCard {
            Text(if (connected) "Подключено" else "Нет связи", style = MaterialTheme.typography.titleMedium)
            Text(status, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(host, { host = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("IP-адрес ПК") }, shape = RoundedCornerShape(16.dp))
            OutlinedTextField(code, { code = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Код сопряжения (6 цифр)") }, shape = RoundedCornerShape(16.dp))
            Button({ start(true) }, Modifier.fillMaxWidth()) { Text("Сопрячь с ПК") }
            OutlinedButton({ start(false) }, Modifier.fillMaxWidth()) { Text("Подключиться (уже сопряжён)") }
            OutlinedButton({ ctx.stopService(Intent(ctx, BridgeService::class.java)) }, Modifier.fillMaxWidth()) { Text("Остановить") }
            OutlinedButton({ prefs.clearPairing() }, Modifier.fillMaxWidth()) { Text("Забыть этот ПК") }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Switch(auto, { auto = it; prefs.autoConnect = it })
                Text("Подключаться автоматически")
            }
        }
        Section("Разрешения")
        PbCard {
            Button({ permLauncher.launch(ALL_PERMS) }, Modifier.fillMaxWidth()) { Text("Выдать разрешения") }
            OutlinedButton({
                val rm = ctx.getSystemService(RoleManager::class.java)
                roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
            }, Modifier.fillMaxWidth()) { Text("Роль определения номера") }
        }
        Section("Тема")
        PbCard {
            listOf("system" to "Системная", "light" to "Светлая", "dark" to "Тёмная").forEach { (key, label) ->
                Row(Modifier.fillMaxWidth().clickable { onTheme(key) }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(theme == key, { onTheme(key) })
                    Text(label)
                }
            }
        }
    }
}
