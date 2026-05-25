package com.example.easytdlib.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.easytdlib.MainActivity
import com.example.easytdlib.data.CallHistoryStore
import com.example.easytdlib.engine.TelegramManager
import com.example.easytdlib.service.CallListenerService
import com.example.easytdlib.service.OverlayService
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

// ── Color palette ────────────────────────────────────────────────
private val BgDark   = Color(0xFF0D1117)
private val BgCard   = Color(0xFF161B22)
private val BgCard2  = Color(0xFF1C2128)
private val Accent   = Color(0xFF2188FF)
private val Green    = Color(0xFF56D364)
private val Orange   = Color(0xFFE3B341)
private val TextPri  = Color(0xFFE6EDF3)
private val TextSec  = Color(0xFF8B949E)
private val Divider  = Color(0xFF21262D)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(manager: TelegramManager, activity: MainActivity) {
    val ctx = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Send, null, tint = Accent,
                            modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("VoyWho", fontWeight = FontWeight.Bold, color = TextPri)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgCard),
                actions = {
                    IconButton(onClick = {
                        val phone = "+998914188048"
                        val recordId = java.util.UUID.randomUUID().toString()
                        com.example.easytdlib.data.CallHistoryStore.save(ctx, com.example.easytdlib.data.CallHistoryStore.CallRecord(
                            id = recordId, phone = phone, timestamp = System.currentTimeMillis(),
                            found = false, firstName = "", lastName = "", username = "", bio = "", photoPath = "", userId = 0L, source = "call"
                        ))
                        val testIntent = Intent(ctx, com.example.easytdlib.service.CallListenerService::class.java).apply {
                            action = com.example.easytdlib.service.CallListenerService.ACTION_LOOKUP
                            putExtra(com.example.easytdlib.service.CallListenerService.EXTRA_PHONE, phone)
                            putExtra(com.example.easytdlib.service.CallListenerService.EXTRA_RECORD_ID, recordId)
                        }
                        androidx.core.content.ContextCompat.startForegroundService(ctx, testIntent)
                        Toast.makeText(ctx, "Тест входящего звонка", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.BugReport, "Тест звонка", tint = TextSec)
                    }
                    if (selectedTab == 0) {
                        IconButton(onClick = { refreshTrigger++ }) {
                            Icon(Icons.Default.Refresh, "Обновить", tint = TextSec)
                        }
                    }
                    IconButton(onClick = { manager.logout() }) {
                        Icon(Icons.Default.Logout, "Logout", tint = TextSec)
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = BgCard, contentColor = Accent) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick  = { selectedTab = 0 },
                    icon     = { Icon(Icons.Default.History, null) },
                    label    = { Text("История") },
                    colors   = NavigationBarItemDefaults.colors(
                        selectedIconColor = Accent, selectedTextColor = Accent,
                        unselectedIconColor = TextSec, unselectedTextColor = TextSec,
                        indicatorColor = BgCard2
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick  = { selectedTab = 1 },
                    icon     = { Icon(Icons.Default.PersonSearch, null) },
                    label    = { Text("Поиск") },
                    colors   = NavigationBarItemDefaults.colors(
                        selectedIconColor = Accent, selectedTextColor = Accent,
                        unselectedIconColor = TextSec, unselectedTextColor = TextSec,
                        indicatorColor = BgCard2
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick  = { selectedTab = 2 },
                    icon     = { Icon(Icons.Default.Settings, null) },
                    label    = { Text("Настройки") },
                    colors   = NavigationBarItemDefaults.colors(
                        selectedIconColor = Accent, selectedTextColor = Accent,
                        unselectedIconColor = TextSec, unselectedTextColor = TextSec,
                        indicatorColor = BgCard2
                    )
                )
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (selectedTab) {
                0 -> HistoryTab(ctx, manager, refreshTrigger)
                1 -> SearchTab(manager, ctx)
                2 -> SettingsTab(activity, manager)
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────
// TAB 1: History
// ──────────────────────────────────────────────────────────────────
@Composable
fun HistoryTab(ctx: Context, manager: TelegramManager, refreshTrigger: Int) {
    var records by remember { mutableStateOf(CallHistoryStore.getAll(ctx)) }
    var selectedRecord by remember { mutableStateOf<CallHistoryStore.CallRecord?>(null) }
    var syncing by remember { mutableStateOf(false) }

    LaunchedEffect(refreshTrigger) {
        records = CallHistoryStore.getAll(ctx)
    }

    DisposableEffect(ctx) {
        val prefs = ctx.getSharedPreferences("tele_sync_prefs", Context.MODE_PRIVATE)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "records") {
                records = CallHistoryStore.getAll(ctx)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (records.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.PhoneCallback, null, tint = TextSec,
                        modifier = Modifier.size(64.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("История звонков пуста", color = TextSec, fontSize = 16.sp)
                    Text("Звонки появятся здесь автоматически", color = TextSec, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(records, key = { it.id }) { record ->
                    CallRecordCard(record,
                        onDelete = {
                            CallHistoryStore.delete(ctx, record.id)
                            records = CallHistoryStore.getAll(ctx)
                        },
                        onClick = { selectedRecord = record }
                    )
                }
            }
        }

        Button(
            onClick = {
                syncing = true
                val recentCalls = CallHistoryStore.fetchTodayCalls(ctx)
                if (recentCalls.isEmpty()) {
                    Toast.makeText(ctx, "Нет звонков за сегодня или нет прав", Toast.LENGTH_SHORT).show()
                    syncing = false
                    return@Button
                }

                var completed = 0
                for (info in recentCalls.reversed()) {
                    val p = info.phone.trim()
                    val existing = CallHistoryStore.getAll(ctx).find { it.phone == p }
                    
                    if (existing != null) {
                        CallHistoryStore.updateRecord(ctx, existing.id) {
                            copy(
                                timestamp = info.date,
                                totalDuration = info.totalDuration,
                                incomingCount = info.incomingCount,
                                outgoingCount = info.outgoingCount,
                                lastCallType = info.lastCallType
                            )
                        }
                        if (existing.found) {
                            completed++
                            if (completed == recentCalls.size) {
                                records = CallHistoryStore.getAll(ctx)
                                syncing = false
                            }
                            continue
                        }
                    } else {
                        val id = UUID.randomUUID().toString()
                        CallHistoryStore.save(ctx, CallHistoryStore.CallRecord(
                            id = id, phone = p, timestamp = info.date,
                            found = false, firstName = "", lastName = "", username = "",
                            bio = "", photoPath = "", userId = 0L, source = "sync",
                            totalDuration = info.totalDuration, incomingCount = info.incomingCount, outgoingCount = info.outgoingCount, lastCallType = info.lastCallType
                        ))
                    }

                    val updateId = existing?.id ?: CallHistoryStore.getAll(ctx).find { it.phone == p }?.id ?: continue
                    manager.lookupPhoneNumber(p) { res ->
                        if (res.found) {
                            CallHistoryStore.updateRecord(ctx, updateId) {
                                copy(found = true, firstName = res.firstName, lastName = res.lastName,
                                    username = res.username, bio = res.bio, photoPath = res.photoPath,
                                    userId = res.userId)
                            }
                        }
                        completed++
                        if (completed == recentCalls.size) {
                            records = CallHistoryStore.getAll(ctx)
                            syncing = false
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            enabled = !syncing,
            colors = ButtonDefaults.buttonColors(containerColor = Accent)
        ) {
            if (syncing) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Синхронизация...", color = Color.White)
            } else {
                Text("Обновить контакты", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    selectedRecord?.let { rec ->
        RecordDetailSheet(rec, onDismiss = { selectedRecord = null }, ctx = ctx)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordDetailSheet(rec: CallHistoryStore.CallRecord, onDismiss: () -> Unit, ctx: Context) {
    ModalBottomSheet(onDismissRequest = onDismiss,
        containerColor = BgCard,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {

        Column(Modifier.padding(24.dp).fillMaxWidth()) {
            // Photo + name
            Row(verticalAlignment = Alignment.CenterVertically) {
                PhotoCircle(rec.photoPath, 56.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(rec.displayName, fontWeight = FontWeight.Bold,
                        fontSize = 18.sp, color = TextPri)
                    if (rec.found)
                        Text("Найден в Telegram", color = Green, fontSize = 12.sp)
                    else
                        Text("Не найден в Telegram", color = Orange, fontSize = 12.sp)
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = Divider)

            // Fields
            CopyableField(ctx, "📞 Телефон",  rec.phone)
            if (rec.found) {
                if (rec.username.isNotEmpty())
                    CopyableField(ctx, "💬 Username", "@${rec.username}")
                if (rec.bio.isNotEmpty())
                    CopyableField(ctx, "📝 Bio", rec.bio)
                if (rec.firstName.isNotEmpty() || rec.lastName.isNotEmpty())
                    CopyableField(ctx, "👤 Имя", rec.displayName)
            }
            CopyableField(ctx, "🕐 Время",
                SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault())
                    .format(Date(rec.timestamp)))
            
            if (rec.totalDuration > 0 || rec.incomingCount > 0 || rec.outgoingCount > 0) {
                val m = rec.totalDuration / 60
                val s = rec.totalDuration % 60
                val durText = if (m > 0) "$m мин $s сек" else "$s сек"
                val statsText = "Всего: ${rec.incomingCount + rec.outgoingCount} " +
                        "(Входящие: ${rec.incomingCount}, Исходящие: ${rec.outgoingCount})\n" +
                        "Общее время разговора: $durText"
                CopyableField(ctx, "📊 Статистика звонков", statsText)
            }

            CopyableField(ctx, "📌 Источник",
                if (rec.source == "manual") "Ручной поиск" else "Входящий звонок")

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun CopyableField(ctx: Context, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = TextSec, fontSize = 11.sp)
            Text(value, color = TextPri, fontSize = 14.sp)
        }
        IconButton(onClick = {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, value))
            Toast.makeText(ctx, "Скопировано", Toast.LENGTH_SHORT).show()
        }) {
            Icon(Icons.Default.ContentCopy, null, tint = Accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun CallRecordCard(
    record: CallHistoryStore.CallRecord,
    onDelete: () -> Unit,
    onClick: () -> Unit
) {
    Card(onClick = onClick, shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = if (record.found) Accent.copy(alpha = 0.15f) else BgCard),
        border = if (record.found) BorderStroke(1.dp, Accent.copy(alpha = 0.5f)) else null,
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PhotoCircle(record.photoPath, 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                val nameColor = if (record.found) Accent else TextPri
                Text(record.displayName, fontWeight = FontWeight.SemiBold,
                    color = nameColor, fontSize = 15.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                Text(record.phone, color = TextSec, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val totalCalls = record.incomingCount + record.outgoingCount
                    val isIncomingMore = record.incomingCount > record.outgoingCount
                    val arrowIcon = if (isIncomingMore) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward
                    val countColor = if (isIncomingMore) Color(0xFFDA3633) else Green
                    
                    Icon(arrowIcon, null, tint = countColor, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(totalCalls.toString(), color = countColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    
                    Text("  •  ", color = TextSec, fontSize = 11.sp)
                    Text(SimpleDateFormat("HH:mm dd.MM", Locale.getDefault()).format(Date(record.timestamp)), color = TextSec, fontSize = 11.sp)
                }
            }
            if (record.found) {
                val ctx = LocalContext.current
                IconButton(onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("tg://resolve?phone=${record.phone.replace("+", "")}"))
                    try {
                        ctx.startActivity(intent)
                    } catch (e: Exception) {
                        Toast.makeText(ctx, "Telegram не установлен", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(Icons.Default.Send, "Написать в Telegram", tint = Accent, modifier = Modifier.size(20.dp))
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, null, tint = TextSec,
                    modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun PhotoCircle(path: String, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(BgCard2),
        contentAlignment = Alignment.Center) {
        if (path.isNotEmpty()) {
            val bmp = remember(path) {
                try {
                    BitmapFactory.decodeFile(path)
                } catch (_: Exception) {
                    null
                }
            }
            if (bmp != null) {
                Image(bmp.asImageBitmap(), null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop)
            } else {
                DefaultAvatar()
            }
        } else { DefaultAvatar() }
    }
}

@Composable
fun DefaultAvatar() {
    Icon(Icons.Default.Person, null, tint = TextSec,
        modifier = Modifier.fillMaxSize().padding(8.dp))
}

// ──────────────────────────────────────────────────────────────────
// TAB 2: Manual Search
// ──────────────────────────────────────────────────────────────────
@Composable
fun SearchTab(manager: TelegramManager, ctx: Context) {
    var phone by remember { mutableStateOf("") }
    val loading by manager.lookupLoading.collectAsState()
    val result  by manager.lookupResult.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Поиск по номеру", fontSize = 20.sp, fontWeight = FontWeight.Bold,
            color = TextPri)
        Text("Введите номер для ручной проверки", color = TextSec, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))

        OutlinedTextField(
            value = phone, onValueChange = { phone = it },
            label = { Text("Номер телефона (+998…)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Accent, unfocusedBorderColor = Divider,
                focusedTextColor = TextPri, unfocusedTextColor = TextPri,
                focusedLabelColor = Accent, unfocusedLabelColor = TextSec
            )
        )
        Spacer(Modifier.height(12.dp))

        Button(
            onClick = {
                val p = phone.trim()
                if (p.isNotEmpty()) {
                    // Save manual record
                    val id = UUID.randomUUID().toString()
                    CallHistoryStore.save(ctx, CallHistoryStore.CallRecord(
                        id = id, phone = p,
                        timestamp = System.currentTimeMillis(),
                        found = false, firstName = "", lastName = "",
                        username = "", bio = "", photoPath = "", userId = 0L,
                        source = "manual"
                    ))
                    manager.lookupPhoneNumber(p) { res ->
                        if (res.found) {
                            CallHistoryStore.updateRecord(ctx, id) {
                                copy(found = true, firstName = res.firstName,
                                    lastName = res.lastName, username = res.username,
                                    bio = res.bio, photoPath = res.photoPath,
                                    userId = res.userId)
                            }
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = phone.isNotBlank() && !loading,
            colors = ButtonDefaults.buttonColors(containerColor = Accent)
        ) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp),
                    color = Color.White, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(if (loading) "Поиск…" else "Найти в Telegram")
        }

        Spacer(Modifier.height(24.dp))

        // Result card
        result?.let { r ->
            SearchResultCard(r, ctx)
        }
    }
}

@Composable
fun SearchResultCard(r: TelegramManager.LookupResult, ctx: Context) {
    Card(shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = BgCard),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                PhotoCircle(r.photoPath, 56.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(r.displayName, fontWeight = FontWeight.Bold,
                        fontSize = 17.sp, color = TextPri)
                    Text(if (r.found) "✅ Найден в Telegram" else "❌ Не найден",
                        color = if (r.found) Green else Orange, fontSize = 12.sp)
                }
            }

            if (r.found) {
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Divider)
                CopyableField(ctx, "📞 Телефон", r.phone)
                if (r.username.isNotEmpty())
                    CopyableField(ctx, "💬 Username", "@${r.username}")
                if (r.bio.isNotEmpty())
                    CopyableField(ctx, "📝 Bio", r.bio)
                if (r.firstName.isNotEmpty() || r.lastName.isNotEmpty())
                    CopyableField(ctx, "👤 Имя", "${r.firstName} ${r.lastName}".trim())
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────
// TAB 3: Settings
// ──────────────────────────────────────────────────────────────────
@Composable
fun SettingsTab(activity: MainActivity, manager: TelegramManager) {
    val ctx = LocalContext.current

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("Настройки", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TextPri)
        Spacer(Modifier.height(20.dp))

        // Status cards
        SettingStatusCard("📞 Разрешение звонков",
            if (activity.hasPhonePermission()) "Предоставлено" else "Не предоставлено",
            activity.hasPhonePermission())

        Spacer(Modifier.height(8.dp))

        val hasOverlay = activity.hasOverlayPermission()
        SettingStatusCard("🪟 Наложение поверх окон",
            if (hasOverlay) "Предоставлено" else "Требуется для overlay",
            hasOverlay)

        if (!hasOverlay) {
            Spacer(Modifier.height(8.dp))
            Button(onClick = { activity.requestOverlayPermission() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Orange)) {
                Text("Выдать разрешение overlay", color = Color.Black)
            }
        }

        Spacer(Modifier.height(8.dp))

        val hasRole = activity.hasCallRedirectionRole()
        SettingStatusCard("📞 Исходящие звонки (Роль)",
            if (hasRole) "Разрешено" else "Требуется для исходящих",
            hasRole)

        if (!hasRole) {
            Spacer(Modifier.height(8.dp))
            Button(onClick = { activity.requestCallRedirectionRole() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Orange)) {
                Text("Разрешить перехват исходящих", color = Color.Black)
            }
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = Divider)
        Spacer(Modifier.height(16.dp))

        // Service control
        Text("Фоновый сервис", color = TextSec, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                ctx.startForegroundService(
                    Intent(ctx, com.example.easytdlib.service.CallListenerService::class.java))
                Toast.makeText(ctx, "Сервис запущен", Toast.LENGTH_SHORT).show()
            }, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Green)) {
                Text("▶ Запустить", color = Color.Black, fontSize = 12.sp)
            }
            OutlinedButton(onClick = {
                ctx.stopService(
                    Intent(ctx, com.example.easytdlib.service.CallListenerService::class.java))
                Toast.makeText(ctx, "Сервис остановлен", Toast.LENGTH_SHORT).show()
            }, modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, TextSec)) {
                Text("■ Стоп", color = TextSec, fontSize = 12.sp)
            }
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = Divider)
        Spacer(Modifier.height(16.dp))

        // Diagnostics
        Text("Диагностика", color = TextSec, fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                Toast.makeText(ctx, "Сбор логов...", Toast.LENGTH_SHORT).show()
                kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    try {
                        val process = Runtime.getRuntime().exec("logcat -d -v time -t 1500")
                        val logs = process.inputStream.bufferedReader().use { it.readText() }
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Логи VoyWho")
                                putExtra(Intent.EXTRA_TEXT, logs)
                            }
                            ctx.startActivity(Intent.createChooser(sendIntent, "Отправить логи"))
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            Toast.makeText(ctx, "Ошибка сбора логов", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = BgCard2, contentColor = Accent)
        ) {
            Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Поделиться логами (Logcat)", fontSize = 14.sp)
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = Divider)
        Spacer(Modifier.height(16.dp))

        // Cache scheduler
        var cacheEnabled by remember { mutableStateOf(com.example.easytdlib.engine.CacheScheduler.isEnabled(ctx)) }
        var cacheHour by remember { mutableStateOf(com.example.easytdlib.engine.CacheScheduler.getHour(ctx)) }
        var cacheMinute by remember { mutableStateOf(com.example.easytdlib.engine.CacheScheduler.getMinute(ctx)) }
        val folderUri by activity.folderUriState

        val timePickerDialog = remember {
            android.app.TimePickerDialog(
                ctx,
                { _, h, m ->
                    cacheHour = h
                    cacheMinute = m
                    com.example.easytdlib.engine.CacheScheduler.setSchedule(ctx, cacheEnabled, h, m)
                    Toast.makeText(ctx, "Время очистки: ${String.format(Locale.getDefault(), "%02d:%02d", h, m)}", Toast.LENGTH_SHORT).show()
                },
                cacheHour, cacheMinute, true
            )
        }

        Card(shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = BgCard),
            modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Очистка пользовательской папки", color = TextPri, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                if (folderUri == null) {
                    Text("Папка не выбрана", color = Orange, fontSize = 12.sp)
                } else {
                    val path = try { android.net.Uri.parse(folderUri).path } catch (e: Exception) { folderUri }
                    Text("Выбрана папка: $path", color = Green, fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { activity.folderPickerLauncher.launch(null) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                        Text("Выбрать папку", color = Color.White, fontSize = 12.sp)
                    }
                    if (folderUri != null) {
                        Button(onClick = { 
                            Toast.makeText(ctx, "Удаление начато...", Toast.LENGTH_SHORT).show()
                            val serviceIntent = Intent(ctx, com.example.easytdlib.service.CallListenerService::class.java).apply {
                                action = com.example.easytdlib.service.CallListenerService.ACTION_CLEAR_CUSTOM_FOLDER
                            }
                            androidx.core.content.ContextCompat.startForegroundService(ctx, serviceIntent)
                        },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDA3633))) {
                            Text("Удалить сейчас", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Divider)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Автоочистка", color = TextPri, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Каждый день в заданное время", color = TextSec, fontSize = 12.sp)
                    }
                    Switch(
                        checked = cacheEnabled,
                        onCheckedChange = {
                            cacheEnabled = it
                            com.example.easytdlib.engine.CacheScheduler.setSchedule(ctx, it, cacheHour, cacheMinute)
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Accent, checkedTrackColor = Accent.copy(alpha = 0.5f))
                    )
                }
                if (cacheEnabled) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = { timePickerDialog.show() },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, Accent)) {
                        Text("Время очистки: ${String.format(Locale.getDefault(), "%02d:%02d", cacheHour, cacheMinute)}", color = TextPri)
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = Divider)
        Spacer(Modifier.height(16.dp))

        // Clear history
        OutlinedButton(onClick = {
            CallHistoryStore.clear(ctx)
            Toast.makeText(ctx, "История очищена", Toast.LENGTH_SHORT).show()
        }, modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, Color(0xFFDA3633))) {
            Icon(Icons.Default.DeleteForever, null, tint = Color(0xFFDA3633))
            Spacer(Modifier.width(8.dp))
            Text("Очистить историю", color = Color(0xFFDA3633))
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = Divider)
        Spacer(Modifier.height(16.dp))

        // Logout
        Button(onClick = { manager.logout() },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1C2128))) {
            Icon(Icons.Default.Logout, null, tint = TextSec)
            Spacer(Modifier.width(8.dp))
            Text("Выйти из Telegram", color = TextSec)
        }

        Spacer(Modifier.height(24.dp))
        Text("VoyWho v1.0 • TDLib", color = TextSec, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
fun SettingStatusCard(title: String, status: String, ok: Boolean) {
    Card(shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = BgCard),
        modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = TextPri, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(status, color = if (ok) Green else Orange, fontSize = 12.sp)
            }
            Icon(if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
                null, tint = if (ok) Green else Orange)
        }
    }
}
