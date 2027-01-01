package com.cv3x0.vlas

import android.os.Bundle
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.Date
import java.text.SimpleDateFormat
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import android.os.Build
import kotlinx.coroutines.delay
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import java.net.URI
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONArray
import java.util.concurrent.TimeUnit

private val Night = Color(0xFF101A2B)
private val Panel = Color(0xFF17243A)
private val Cyan = Color(0xFF58D5E8)
private val Muted = Color(0xFFA9C1CE)
private val ArcadeBlue = Color(0xFF2878B9)
private val ArcadeCream = Color(0xFFF3EDDA)
private val ArcadeOrange = Color(0xFFFF9B42)

// Set this to the HTTPS URL of your deployed VLAS backend + /chat.
// Never put your Groq API key in this Android project.
private const val PREFS_NAME = "vlas_settings"
private const val PREF_BACKEND_URL = "backend_chat_url"
private const val PREF_PERSONALITY = "assistant_personality"
private const val PREF_CHAT_HISTORY = "chat_history_v1"
private const val PREF_WIDGET_STATUS = "widget_status"
private const val PREF_WIDGET_DEVICE = "widget_device"
private const val PREF_WIDGET_ACTIONS = "widget_actions"
private const val PREF_LAST_HEALTH_SUCCESS = "last_health_success"
private const val PREF_ACTIVITY_LOG = "activity_log_v1"
private const val PREF_NOTIFICATIONS = "notifications_v1"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Cyan,
                background = Night,
                surface = Panel,
                onSurface = Color.White
            )) {
                Surface(Modifier.fillMaxSize(), color = Night) {
                    VlasApp()
                }
            }
        }
    }
}

@Composable
private fun VlasApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var backendUrl by remember { mutableStateOf(preferences.getString(PREF_BACKEND_URL, "").orEmpty()) }
    var personality by remember { mutableStateOf(preferences.getString(PREF_PERSONALITY, "balanced") ?: "balanced") }
    var showStatus by remember { mutableStateOf(preferences.getBoolean(PREF_WIDGET_STATUS, true)) }
    var showDevice by remember { mutableStateOf(preferences.getBoolean(PREF_WIDGET_DEVICE, true)) }
    var showActions by remember { mutableStateOf(preferences.getBoolean(PREF_WIDGET_ACTIONS, true)) }
    var screen by remember { mutableStateOf("home") }
    when (screen) {
        "chat" -> ChatScreen(backendUrl = backendUrl, personality = personality, onBack = { screen = "home" })
        "voice" -> VoiceCommandScreen(backendUrl = backendUrl, personality = personality, onBack = { screen = "home" }, onOpenChat = { screen = "chat" })
        "activity" -> ActivityLogScreen(onBack = { screen = "home" })
        "notifications" -> NotificationCenterScreen(onBack = { screen = "home" })
        "settings" -> SettingsScreen(initialUrl = backendUrl, initialPersonality = personality, showStatus = showStatus, showDevice = showDevice, showActions = showActions, onBack = { screen = "home" }, onSave = { newUrl, newPersonality, status, device, actions ->
            preferences.edit().putString(PREF_BACKEND_URL, newUrl).putString(PREF_PERSONALITY, newPersonality)
                .putBoolean(PREF_WIDGET_STATUS, status).putBoolean(PREF_WIDGET_DEVICE, device).putBoolean(PREF_WIDGET_ACTIONS, actions).apply()
            backendUrl = newUrl
            personality = newPersonality
            showStatus = status
            showDevice = device
            showActions = actions
            screen = "home"
        })
        else -> Dashboard(onOpenChat = { screen = "chat" }, onOpenVoice = { screen = "voice" }, onOpenSettings = { screen = "settings" }, onOpenActivity = { screen = "activity" }, onOpenNotifications = { screen = "notifications" }, backendConfigured = backendUrl.isNotBlank(), showStatus = showStatus, showDevice = showDevice, showActions = showActions)
    }
}

private fun appendNotification(context: Context, title: String, detail: String) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val old = runCatching { JSONArray(prefs.getString(PREF_NOTIFICATIONS, "[]")) }.getOrDefault(JSONArray())
    val updated = JSONArray().put(JSONObject().put("time", System.currentTimeMillis()).put("title", title.take(60)).put("detail", detail.take(180)).put("read", false))
    for (i in 0 until minOf(old.length(), 49)) updated.put(old.getJSONObject(i))
    prefs.edit().putString(PREF_NOTIFICATIONS, updated.toString()).apply()
}

private fun appendActivityLog(context: Context, event: String) {
    when {
        event.contains("failed", ignoreCase = true) -> appendNotification(context, "Connection or chat issue", event)
        event.contains("connection lost", ignoreCase = true) -> appendNotification(context, "Network disconnected", event)
        event.contains("connection restored", ignoreCase = true) -> appendNotification(context, "Network restored", event)
        event.contains("health check: connected", ignoreCase = true) -> appendNotification(context, "Backend connected", event)
    }
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val old = runCatching { JSONArray(prefs.getString(PREF_ACTIVITY_LOG, "[]")) }.getOrDefault(JSONArray())
    val updated = JSONArray().put(JSONObject().put("time", System.currentTimeMillis()).put("event", event.take(180)))
    for (i in 0 until minOf(old.length(), 99)) updated.put(old.getJSONObject(i))
    prefs.edit().putString(PREF_ACTIVITY_LOG, updated.toString()).apply()
}

@Composable
private fun NotificationCenterScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var revision by remember { mutableIntStateOf(0) }
    val notifications = remember(revision) {
        runCatching {
            val data = JSONArray(prefs.getString(PREF_NOTIFICATIONS, "[]"))
            List(data.length()) { i ->
                val item = data.getJSONObject(i)
                JSONObject().put("time", item.optLong("time")).put("title", item.optString("title"))
                    .put("detail", item.optString("detail")).put("read", item.optBoolean("read", false))
            }
        }.getOrDefault(emptyList())
    }
    Column(Modifier.fillMaxSize().background(Night).padding(18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Cyan) }
                Text("NOTIFICATION CENTER", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
            TextButton(onClick = {
                val data = JSONArray(prefs.getString(PREF_NOTIFICATIONS, "[]"))
                for (i in 0 until data.length()) data.getJSONObject(i).put("read", true)
                prefs.edit().putString(PREF_NOTIFICATIONS, data.toString()).apply()
                revision++
            }, enabled = notifications.any { !it.optBoolean("read", false) }) { Text("READ ALL", color = Cyan) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Important VLAS system events", color = Muted, fontSize = 11.sp)
            TextButton(onClick = { prefs.edit().remove(PREF_NOTIFICATIONS).apply(); revision++ }, enabled = notifications.isNotEmpty()) {
                Text("CLEAR ALL", color = Color(0xFFFF8A80), fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (notifications.isEmpty()) Text("You are all caught up. Important system events will appear here.", color = Muted, fontSize = 13.sp)
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items(notifications) { item ->
                val unread = !item.optBoolean("read", false)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(5.dp)).background(Panel)
                    .border(1.dp, if (unread) Cyan.copy(alpha = .35f) else Color(0xFF1B3854), RoundedCornerShape(13.dp)).padding(13.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(item.optString("title"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        if (unread) Text("NEW", color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(item.optString("detail"), color = Muted, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(SimpleDateFormat("MMM d, yyyy HH:mm:ss", Locale.getDefault()).format(Date(item.optLong("time"))), color = Muted, fontSize = 9.sp)
                }
            }
        }
    }
}
@Composable
private fun ActivityLogScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var revision by remember { mutableIntStateOf(0) }
    val entries = remember(revision) {
        runCatching {
            val data = JSONArray(prefs.getString(PREF_ACTIVITY_LOG, "[]"))
            List(data.length()) { i -> data.getJSONObject(i).optLong("time") to data.getJSONObject(i).optString("event") }
        }.getOrDefault(emptyList())
    }
    Column(Modifier.fillMaxSize().background(Night).padding(18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Cyan) }
                Text("SYSTEM ACTIVITY LOG", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
            TextButton(onClick = { prefs.edit().remove(PREF_ACTIVITY_LOG).apply(); revision++ }, enabled = entries.isNotEmpty()) { Text("CLEAR", color = Cyan) }
        }
        Text("Recent events stored locally (up to 100).", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(12.dp))
        if (entries.isEmpty()) Text("No activity recorded yet.", color = Muted, fontSize = 13.sp)
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries) { entry ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Panel).padding(12.dp)) {
                    Text(entry.second, color = Color.White, fontSize = 13.sp)
                    Text(SimpleDateFormat("MMM d, yyyy HH:mm:ss", Locale.getDefault()).format(Date(entry.first)), color = Muted, fontSize = 10.sp)
                }
            }
        }
    }
}

private data class DeviceStatus(val battery: String, val network: String, val device: String)

private fun readDeviceStatus(context: Context): DeviceStatus {
    val batteryIntent = context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, -1) ?: -1
    val battery = if (level >= 0 && scale > 0) "${(level * 100) / scale}%" else "Unavailable"
    val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
    val network = if (capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) "ONLINE" else "OFFLINE"
    val device = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".trim()
    return DeviceStatus(battery, network, device)
}

@Composable
private fun Dashboard(onOpenChat: () -> Unit, onOpenVoice: () -> Unit, onOpenSettings: () -> Unit, onOpenActivity: () -> Unit, onOpenNotifications: () -> Unit, backendConfigured: Boolean, showStatus: Boolean, showDevice: Boolean, showActions: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var deviceStatus by remember { mutableStateOf(readDeviceStatus(context)) }
    LaunchedEffect(context) { while (true) { deviceStatus = readDeviceStatus(context); delay(15000) } }
    val pulse = rememberInfiniteTransition(label = "core-pulse")
    val glow by pulse.animateFloat(0.72f, 1f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "glow")
    val prefs = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var unreadCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(context) {
        while (true) {
            val data = runCatching { JSONArray(prefs.getString(PREF_NOTIFICATIONS, "[]")) }.getOrDefault(JSONArray())
            unreadCount = (0 until data.length()).count { !data.getJSONObject(it).optBoolean("read", false) }
            delay(3000)
        }
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF182E4B), Color(0xFF101A2B), Color(0xFF080D18)))).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().height(58.dp).background(Brush.verticalGradient(listOf(Color(0xFF304C6B), Color(0xFF172A45)))).border(1.dp, Color(0xFF71899D)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painter = painterResource(R.drawable.ic_vlas_logo), contentDescription = "VLAS icon", modifier = Modifier.size(38.dp))
                Spacer(Modifier.width(9.dp))
                Column {
                    Text("VLAS", color = ArcadeCream, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    Text("CLASSIC SYSTEM CONSOLE", color = Color(0xFFA9D9E7), fontSize = 8.sp, letterSpacing = 1.4.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onOpenActivity, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("LOG", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                IconButton(onClick = onOpenNotifications) {
                    Box {
                        Icon(Icons.Default.Notifications, contentDescription = "Notifications", tint = if (unreadCount > 0) Cyan else Muted)
                        if (unreadCount > 0) Box(Modifier.align(Alignment.TopEnd).size(14.dp).clip(CircleShape).background(Color(0xFFE35D6A)), contentAlignment = Alignment.Center) {
                            Text(if (unreadCount > 9) "9+" else unreadCount.toString(), color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Muted) }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ArcadeStat("SYSTEM", "ONLINE", Modifier.weight(1f), true)
                ArcadeStat("BATTERY", deviceStatus.battery, Modifier.weight(1f), deviceStatus.battery != "Unavailable")
                ArcadeStat("NETWORK", deviceStatus.network, Modifier.weight(1f), deviceStatus.network == "ONLINE")
            }
            Spacer(Modifier.height(18.dp))
            Text("◆  VIRTUAL LOGIC ASSISTANT SYSTEM  ◆", color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(12.dp))
            Box(Modifier.size(190.dp).alpha(glow).background(Color(0xFF080817), RoundedCornerShape(4.dp)).border(2.dp, Color(0xFF8298A7), RoundedCornerShape(4.dp)).padding(7.dp).border(1.dp, Color(0xFF9B55FF), RoundedCornerShape(2.dp)), contentAlignment = Alignment.Center) {
                Image(painter = painterResource(R.drawable.ic_vlas_logo), contentDescription = "VLAS neon crown emblem", modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(13.dp))
            Text("YOUR SYSTEM IS READY", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
            Text("NEON COMMAND INTERFACE  •  ANDROID EDITION", color = Muted, fontSize = 8.sp, letterSpacing = 1.sp)
            Spacer(Modifier.height(18.dp))
            if (!backendConfigured) {
                Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF304C6B), Color(0xFF182940)))).border(2.dp, Color(0xFFFFB86B), RoundedCornerShape(4.dp)).padding(13.dp)) {
                    Text("AI CONNECTION NOT SET", color = Color(0xFFFFC078), fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    Spacer(Modifier.height(5.dp))
                    Text("Connect your hosted VLAS backend to activate Groq-powered chat.", color = Color.White, fontSize = 11.sp)
                    Spacer(Modifier.height(9.dp))
                    Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(4.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2878B9))) {
                        Text("SET UP AI CONNECTION", color = Color.White, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            if (showStatus) ArcadePanel("SYSTEM STATUS") {
                StatusLine("Interface", "READY", true)
                StatusLine("AI chat module", if (backendConfigured) "URL CONFIGURED" else "SETUP REQUIRED", backendConfigured)
                StatusLine("Voice input / speech", "READY", true)
                StatusLine("Connectivity", deviceStatus.network, deviceStatus.network == "ONLINE")
            }
            if (showDevice) {
                Spacer(Modifier.height(12.dp))
                ArcadePanel("DEVICE INFORMATION") {
                    Text(deviceStatus.device, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("ANDROID API LEVEL ${Build.VERSION.SDK_INT}", color = Muted, fontSize = 9.sp)
                }
            }
            if (showActions) {
                Spacer(Modifier.height(12.dp))
                ArcadePanel("QUICK ACCESS") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        QuickActionButton("WI-FI", Modifier.weight(1f)) { openSystemSettings(context, Settings.ACTION_WIFI_SETTINGS) }
                        QuickActionButton("BLUETOOTH", Modifier.weight(1f)) { openSystemSettings(context, Settings.ACTION_BLUETOOTH_SETTINGS) }
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        QuickActionButton("BATTERY", Modifier.weight(1f)) { openSystemSettings(context, Settings.ACTION_BATTERY_SAVER_SETTINGS) }
                        QuickActionButton("SETTINGS", Modifier.weight(1f)) { openSystemSettings(context, Settings.ACTION_SETTINGS) }
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        QuickActionButton("CAMERA", Modifier.weight(1f)) { openAppIntent(context, "android.media.action.IMAGE_CAPTURE") }
                        QuickActionButton("CALENDAR", Modifier.weight(1f)) { openAppIntent(context, "android.intent.action.MAIN", "android.intent.category.APP_CALENDAR") }
                        QuickActionButton("CLOCK", Modifier.weight(1f)) { openAppIntent(context, "android.intent.action.SHOW_ALARMS") }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Button(onClick = onOpenChat, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(4.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2878B9))) {
                Icon(Icons.Default.GraphicEq, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("OPEN VLAS CHAT", fontWeight = FontWeight.Black, letterSpacing = 1.4.sp)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenVoice, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(4.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Cyan)) {
                Icon(Icons.Default.Mic, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("VOICE COMMAND CENTER", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
            Spacer(Modifier.height(15.dp))
            Text("VLAS ANDROID  •  CLASSIC ARCADE INTERFACE", color = Muted, fontSize = 8.sp, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun ArcadeStat(label: String, value: String, modifier: Modifier, ready: Boolean) {
    Column(modifier.background(Brush.verticalGradient(listOf(Color(0xFF213752), Color(0xFF101D30)))).border(1.dp, Color(0xFF67829A), RoundedCornerShape(3.dp)).padding(vertical = 7.dp, horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color(0xFFA8C7D7), fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
        Text(value, color = if (ready) Cyan else Color(0xFFFFB86B), fontSize = 11.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun ArcadePanel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF304C6B), Color(0xFF182940)))).border(2.dp, Color(0xFF8298A7), RoundedCornerShape(4.dp)).padding(12.dp)) {
        Text(title, color = ArcadeCream, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun QuickActionButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.heightIn(min = 46.dp), shape = RoundedCornerShape(4.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Cyan)) {
        Text(label, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = .4.sp)
    }
}

private fun openSystemSettings(context: Context, action: String) {
    runCatching { context.startActivity(Intent(action)) }
}

private fun openAppIntent(context: Context, action: String, category: String? = null) {
    runCatching {
        val intent = Intent(action).apply { if (category != null) addCategory(category) }
        if (intent.resolveActivity(context.packageManager) != null) context.startActivity(intent)
    }
}

@Composable
private fun SettingsScreen(
    initialUrl: String,
    initialPersonality: String,
    showStatus: Boolean,
    showDevice: Boolean,
    showActions: Boolean,
    onBack: () -> Unit,
    onSave: (String, String, Boolean, Boolean, Boolean) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    var personality by remember(initialPersonality) { mutableStateOf(initialPersonality) }
    var statusWidget by remember(showStatus) { mutableStateOf(showStatus) }
    var deviceWidget by remember(showDevice) { mutableStateOf(showDevice) }
    var actionsWidget by remember(showActions) { mutableStateOf(showActions) }
    var personalityMenuExpanded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var connectionStatus by remember { mutableStateOf<String?>(null) }
    var checkingConnection by remember { mutableStateOf(false) }
    var lastSuccessfulHealthCheck by remember { mutableLongStateOf(preferences.getLong(PREF_LAST_HEALTH_SUCCESS, 0L)) }
    var networkOnline by remember { mutableStateOf(readDeviceStatus(context).network == "ONLINE") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(context) {
        while (true) {
            networkOnline = readDeviceStatus(context).network == "ONLINE"
            delay(5000)
        }
    }
    Column(Modifier.fillMaxSize().background(Night).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Cyan) }
            Text("VLAS SETTINGS", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        }
        Text("Backend connection", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Text("Connect your hosted VLAS server. The Groq key belongs on the server only — never inside this app.", color = Muted, fontSize = 12.sp)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF304C6B), Color(0xFF182940))))
            .border(1.dp, Color(0xFF8298A7), RoundedCornerShape(6.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("API SETUP GUIDE", color = ArcadeCream, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            Text("STEP 1  •  Open render.com and sign in with GitHub.", color = Color.White, fontSize = 11.sp)
            Text("STEP 2  •  Tap New + → Blueprint. Choose CV3X0-V/vlas-android.", color = Color.White, fontSize = 11.sp)
            Text("STEP 3  •  Render reads render.yaml and prepares the VLAS backend.", color = Color.White, fontSize = 11.sp)
            Text("STEP 4  •  When asked for GROQ_API_KEY, paste your Groq key into Render's secret field only.", color = Color.White, fontSize = 11.sp)
            Text("STEP 5  •  Deploy. Copy the service URL, then add /chat below.", color = Color.White, fontSize = 11.sp)
            Text("Example: https://vlas-backend.onrender.com/chat", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("The Groq key is NOT your backend URL. Never paste the key into VLAS, GitHub files, or this chat.", color = ArcadeOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Text("Assistant personality", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { personalityMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(when (personality) { "concise" -> "Concise"; "detailed" -> "Detailed"; "study" -> "Study mode"; else -> "Balanced" }, color = Cyan)
            }
            DropdownMenu(expanded = personalityMenuExpanded, onDismissRequest = { personalityMenuExpanded = false }) {
                listOf("balanced" to "Balanced", "concise" to "Concise", "detailed" to "Detailed", "study" to "Study mode").forEach { (value, title) ->
                    DropdownMenuItem(text = { Text(title) }, onClick = { personality = value; personalityMenuExpanded = false })
                }
            }
        }
        Text("Balanced is the default. Study mode explains concepts step by step.", color = Muted, fontSize = 11.sp)
        Text("Dashboard widgets", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Panel).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = statusWidget, onCheckedChange = { statusWidget = it }, colors = CheckboxDefaults.colors(checkedColor = Cyan))
                Text("System status panel", color = Color.White, fontSize = 13.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = deviceWidget, onCheckedChange = { deviceWidget = it }, colors = CheckboxDefaults.colors(checkedColor = Cyan))
                Text("Device information panel", color = Color.White, fontSize = 13.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = actionsWidget, onCheckedChange = { actionsWidget = it }, colors = CheckboxDefaults.colors(checkedColor = Cyan))
                Text("Quick actions and app launcher", color = Color.White, fontSize = 13.sp)
            }
        }
        OutlinedTextField(value = url, onValueChange = { url = it.trim(); error = null; connectionStatus = null }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Backend chat URL") }, placeholder = { Text("https://your-service.example/chat") }, singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = Cyan, unfocusedBorderColor = Muted, focusedLabelColor = Cyan, unfocusedLabelColor = Muted))
        OutlinedButton(
            onClick = {
                if (!isValidBackendUrl(url)) {
                    connectionStatus = "Enter a valid HTTPS /chat URL first."
                } else {
                    checkingConnection = true
                    connectionStatus = "Checking backend…"
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { checkBackendHealth(url) }
                        result.onSuccess {
                            appendActivityLog(context, "Backend health check: connected")
                            lastSuccessfulHealthCheck = System.currentTimeMillis()
                            preferences.edit().putLong(PREF_LAST_HEALTH_SUCCESS, lastSuccessfulHealthCheck).apply()
                            connectionStatus = "CONNECTED — $it"
                        }.onFailure {
                            appendActivityLog(context, "Backend health check failed")
                            connectionStatus = "CONNECTION FAILED — ${it.message ?: "Check URL and server."}"
                        }
                        checkingConnection = false
                    }
                }
            },
            enabled = !checkingConnection,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) { Text(if (checkingConnection) "CHECKING…" else "TEST BACKEND CONNECTION", color = Cyan, fontWeight = FontWeight.Bold) }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel)
                .border(1.dp, Color(0xFF1B3854), RoundedCornerShape(14.dp)).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text("CONNECTION DIAGNOSTICS", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            StatusLine("Device network", if (networkOnline) "ONLINE" else "OFFLINE", networkOnline)
            StatusLine(
                "Backend test",
                when {
                    checkingConnection -> "CHECKING"
                    connectionStatus?.startsWith("CONNECTED") == true -> "AVAILABLE"
                    connectionStatus?.startsWith("CONNECTION FAILED") == true -> "UNAVAILABLE"
                    else -> "NOT TESTED"
                },
                connectionStatus?.startsWith("CONNECTED") == true
            )
            Text(
                if (lastSuccessfulHealthCheck > 0L) "Last successful health check: " +
                    SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(lastSuccessfulHealthCheck))
                else "Last successful health check: Not recorded yet",
                color = Muted, fontSize = 11.sp
            )
            connectionStatus?.let { status ->
                Text(status, color = if (status.startsWith("CONNECTED")) Cyan else Color(0xFFFF8A80), fontSize = 11.sp)
            }
        }
        error?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp) }
        Button(onClick = { if (isValidBackendUrl(url)) onSave(url, personality, statusWidget, deviceWidget, actionsWidget) else error = "Enter a valid HTTPS URL ending in /chat." },
            modifier = Modifier.fillMaxWidth().height(54.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087EA4))) {
            Text("SAVE CONNECTION", fontWeight = FontWeight.Bold)
        }
        Text("HTTP addresses are rejected. Never paste an API key here.", color = Muted, fontSize = 11.sp)
    }
}
private fun isValidBackendUrl(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.path.orEmpty().endsWith("/chat")
}.getOrDefault(false)

private fun checkBackendHealth(chatUrl: String): Result<String> = runCatching {
    val chatUri = URI(chatUrl)
    val healthUrl = URI(
        chatUri.scheme, chatUri.userInfo, chatUri.host, chatUri.port,
        chatUri.path.removeSuffix("/chat") + "/health", null, null
    ).toString()
    val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()
    val request = Request.Builder().url(healthUrl).get().build()
    client.newCall(request).execute().use { response ->
        val body = response.body?.string().orEmpty()
        check(response.isSuccessful) { "HTTP ${response.code}" }
        val json = JSONObject(body)
        check(json.optString("status") == "ok" && json.optString("service") == "vlas-backend") {
            "Unexpected health response."
        }
        "VLAS backend is responding."
    }
}

@Composable
private fun StatusLine(label: String, value: String, ready: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFFD5E4F2), fontSize = 12.sp)
        Text(value, color = if (ready) Cyan else Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
    }
}


@Composable
private fun VoiceCommandScreen(backendUrl: String, personality: String, onBack: () -> Unit, onOpenChat: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var transcript by remember { mutableStateOf("") }
    var response by remember { mutableStateOf("Your voice interface is ready. Tap the microphone when you want to speak.") }
    var status by remember { mutableStateOf("STANDBY") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var ttsReady by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val speech = remember(context) {
        TextToSpeech(context) { result ->
            mainHandler.post {
                ttsReady = result == TextToSpeech.SUCCESS
                if (result != TextToSpeech.SUCCESS) {
                    status = "VOICE OUTPUT UNAVAILABLE"
                    error = "Text-to-speech could not initialize. You can still read VLAS replies."
                }
            }
        }
    }
    DisposableEffect(speech) {
        speech.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post { isSpeaking = true; status = "SPEAKING" }
            }
            override fun onDone(utteranceId: String?) {
                mainHandler.post { isSpeaking = false; status = "RESPONSE COMPLETE" }
            }
            @Deprecated("Deprecated in Android API")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    isSpeaking = false
                    status = "SPEECH ERROR"
                    error = "VLAS could not finish speaking this response."
                }
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                onError(utteranceId)
            }
        })
        onDispose {
            speech.stop()
            speech.shutdown()
        }
    }
    LaunchedEffect(ttsReady) { if (ttsReady) speech.language = Locale.getDefault() }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            transcript = spoken
            error = null
            status = "TRANSCRIPT READY"
        } else if (result.resultCode == android.app.Activity.RESULT_OK) {
            error = "No speech was recognized. Please try again."
            status = "STANDBY"
        } else {
            status = "STANDBY"
        }
    }
    val startListening: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to VLAS")
        }
        error = null
        status = "LISTENING"
        try { speechLauncher.launch(intent) }
        catch (_: android.content.ActivityNotFoundException) {
            status = "UNAVAILABLE"
            error = "No speech recognition service is available on this device. You can type in VLAS Chat."
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else {
            status = "PERMISSION REQUIRED"
            error = "Microphone permission was denied. You can still type in VLAS Chat."
        }
    }
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0B1B31), Night))).padding(18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Cyan) }
            Column {
                Text("VOICE COMMAND CENTER", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text("TAP TO SPEAK • ON-DEMAND ONLY", color = Muted, fontSize = 9.sp)
            }
        }
        Spacer(Modifier.height(24.dp))
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(184.dp).border(1.dp, Cyan.copy(alpha = .55f), CircleShape).padding(12.dp)
                    .border(1.dp, Cyan.copy(alpha = .25f), CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(112.dp).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Color(0xFF1D9FC8), Color(0xFF102A48), Night))),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.GraphicEq, contentDescription = "Voice interface", tint = Color.White, modifier = Modifier.size(52.dp))
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text(status, color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    when (status) {
                        "LISTENING" -> "Speak clearly. VLAS is waiting for your words."
                        "PROCESSING" -> "Your command was received. VLAS is preparing a reply."
                        "SPEAKING" -> "VLAS is reading the response aloud."
                        "RESPONSE COMPLETE" -> "The spoken response has finished."
                        else -> "VLAS listens only after you tap the microphone."
                    },
                    color = Muted, fontSize = 11.sp
                )
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel)
            .border(1.dp, Color(0xFF1B3854), RoundedCornerShape(16.dp)).padding(15.dp)) {
            Text("RECOGNIZED SPEECH", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(7.dp))
            Text(transcript.ifBlank { "Your spoken words will appear here." }, color = if (transcript.isBlank()) Muted else Color.White, fontSize = 14.sp)
            Spacer(Modifier.height(14.dp))
            Text("VLAS RESPONSE", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Spacer(Modifier.height(7.dp))
            Text(response, color = Color.White, fontSize = 14.sp)
            error?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)) }
        }
        Spacer(Modifier.height(14.dp))
        Button(onClick = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startListening()
            else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }, modifier = Modifier.fillMaxWidth().height(56.dp), enabled = !loading && !isSpeaking,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087EA4)), shape = RoundedCornerShape(16.dp)) {
            Icon(Icons.Default.Mic, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("TAP TO SPEAK", fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val prompt = transcript.trim()
                if (prompt.isNotBlank() && !loading) {
                    speech.stop()
                    isSpeaking = false
                    loading = true
                    error = null
                    status = "PROCESSING"
                    scope.launch {
                        val localReply = runLocalCommand(context, prompt)
                        if (localReply != null) {
                            response = localReply
                            status = "LOCAL COMMAND COMPLETE"
                            appendActivityLog(context, "Local voice command handled: $prompt")
                        } else {
                            val result = withContext(Dispatchers.IO) {
                                sendToBackend(listOf(ChatMessage(prompt, true)), backendUrl, personality)
                            }
                            result.onSuccess {
                                response = it
                                status = "RESPONSE READY"
                                appendActivityLog(context, "Voice command response received")
                            }.onFailure {
                                error = it.message ?: "Unable to reach VLAS backend."
                                status = "REQUEST FAILED"
                                appendActivityLog(context, "Voice command request failed")
                            }
                        }
                        loading = false
                    }
                }
            }, modifier = Modifier.weight(1f).height(50.dp), enabled = transcript.isNotBlank() && !loading) {
                Text(if (loading) "PROCESSING…" else "SEND TO VLAS")
            }
            OutlinedButton(onClick = {
                if (ttsReady && response.isNotBlank()) {
                    error = null
                    status = "QUEUED TO SPEAK"
                    speech.speak(response, TextToSpeech.QUEUE_FLUSH, null, "vlas-voice-response")
                }
            }, modifier = Modifier.weight(1f).height(50.dp), enabled = ttsReady && response.isNotBlank() && !loading) {
                Icon(Icons.Default.VolumeUp, contentDescription = "Speak response")
                Spacer(Modifier.width(5.dp))
                Text("SPEAK")
            }
        }
        if (isSpeaking) {
            OutlinedButton(onClick = {
                speech.stop()
                isSpeaking = false
                status = "SPEECH STOPPED"
            }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("STOP SPEAKING")
            }
        }
        TextButton(onClick = onOpenChat, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("OPEN FULL CHAT", color = Cyan)
        }
    }
}

private fun runLocalCommand(context: Context, rawCommand: String): String? {
    val command = rawCommand.trim().lowercase(Locale.ROOT)
        .removeSuffix(".").removeSuffix("!")
        .removePrefix("please ").removePrefix("can you ")
    val action = when (command) {
        "open settings", "show settings", "launch settings" -> Settings.ACTION_SETTINGS
        "open wi-fi settings", "open wifi settings", "show wi-fi settings", "show wifi settings" -> Settings.ACTION_WIFI_SETTINGS
        "open bluetooth settings", "show bluetooth settings" -> Settings.ACTION_BLUETOOTH_SETTINGS
        "open battery settings", "show battery settings" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
        "open camera", "launch camera", "show camera" -> android.provider.MediaStore.ACTION_IMAGE_CAPTURE
        "open calendar", "launch calendar", "show calendar" -> Intent.ACTION_MAIN
        "open clock", "launch clock", "show clock", "open alarms" -> android.provider.AlarmClock.ACTION_SHOW_ALARMS
        else -> return null
    }
    val intent = Intent(action)
    if (command.contains("calendar")) intent.addCategory(Intent.CATEGORY_APP_CALENDAR)
    return try {
        context.startActivity(intent)
        "Opening " + when {
            command.contains("wi-fi") || command.contains("wifi") -> "Wi-Fi settings."
            command.contains("bluetooth") -> "Bluetooth settings."
            command.contains("battery") -> "battery settings."
            command.contains("camera") -> "camera."
            command.contains("calendar") -> "calendar."
            command.contains("clock") || command.contains("alarms") -> "clock."
            else -> "settings."
        }
    } catch (_: android.content.ActivityNotFoundException) {
        "That app or settings page is not available on this device."
    } catch (_: SecurityException) {
        "Android blocked that action on this device."
    }
}

private data class ChatMessage(val text: String, val fromUser: Boolean, val timestamp: Long = System.currentTimeMillis())

@Composable
private fun ChatScreen(backendUrl: String, personality: String, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val preferences = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    val messages = remember {
        val restored = runCatching {
            val saved = JSONArray(preferences.getString(PREF_CHAT_HISTORY, "[]"))
            List(saved.length()) { index ->
                val item = saved.getJSONObject(index)
                ChatMessage(item.getString("text"), item.getBoolean("fromUser"), item.optLong("timestamp", System.currentTimeMillis()))
            }
        }.getOrDefault(emptyList())
        mutableStateListOf<ChatMessage>().apply {
            if (restored.isEmpty()) add(ChatMessage("VLAS systems initialized. Your conversation will be saved on this device.", false))
            else addAll(restored.takeLast(100))
        }
    }
    var input by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showClearConfirmation by remember { mutableStateOf(false) }
    var networkOnline by remember { mutableStateOf(readDeviceStatus(context).network == "ONLINE") }
    val chatListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(context) {
        var previousNetworkState = networkOnline
        while (true) {
            networkOnline = readDeviceStatus(context).network == "ONLINE"
            if (networkOnline != previousNetworkState) {
                appendActivityLog(context, if (networkOnline) "Network connection restored" else "Network connection lost")
                previousNetworkState = networkOnline
            }
            delay(5000)
        }
    }
    LaunchedEffect(messages.toList()) {
        val saved = JSONArray()
        messages.takeLast(100).forEach { item ->
            saved.put(JSONObject().put("text", item.text).put("fromUser", item.fromUser).put("timestamp", item.timestamp))
        }
        preferences.edit().putString(PREF_CHAT_HISTORY, saved.toString()).apply()
    }
    LaunchedEffect(messages.size, loading) {
        if (messages.isNotEmpty()) chatListState.animateScrollToItem(messages.lastIndex)
    }
    var ttsReady by remember { mutableStateOf(false) }
    val textToSpeech = remember(context) {
        TextToSpeech(context) { status -> ttsReady = status == TextToSpeech.SUCCESS }
    }
    DisposableEffect(textToSpeech) {
        onDispose {
            textToSpeech.stop()
            textToSpeech.shutdown()
        }
    }
    LaunchedEffect(ttsReady) {
        if (ttsReady) textToSpeech.language = Locale.getDefault()
    }
    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spokenText = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spokenText.isNullOrBlank()) {
            input = listOf(input.trim(), spokenText).filter { it.isNotBlank() }.joinToString(" ")
            error = null
        } else if (result.resultCode == android.app.Activity.RESULT_OK) {
            error = "No speech was recognized. Please try again."
        }
    }
    val launchSpeechInput: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to VLAS")
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            error = "No speech recognition service is available on this device."
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchSpeechInput()
        else error = "Microphone permission was denied. You can still type messages."
    }

    Column(Modifier.fillMaxSize().background(Night).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Cyan) }
            Column {
                Text("VLAS CHAT", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("ON-DEVICE CHAT HISTORY", color = Muted, fontSize = 9.sp)
            }
            IconButton(
                onClick = {
                    val transcript = buildString {
                        appendLine("VLAS — Conversation transcript")
                        appendLine("Exported: " + SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date()))
                        appendLine("=".repeat(36))
                        append(messages.joinToString("\n\n") { message ->
                            (if (message.fromUser) "You" else "VLAS") + " (" +
                                SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(message.timestamp)) +
                                "): " + message.text
                        })
                    }
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "VLAS conversation")
                        putExtra(Intent.EXTRA_TEXT, transcript)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share VLAS conversation"))
                },
                enabled = messages.isNotEmpty()
            ) { Icon(Icons.Default.Share, contentDescription = "Share conversation", tint = Cyan) }
            TextButton(onClick = { showClearConfirmation = true }, enabled = !loading) { Text("CLEAR", color = Cyan) }
        }
        Spacer(Modifier.height(12.dp))
        if (!networkOnline) {
            Text(
                "OFFLINE — Check your internet connection. Your chat history is saved; use RETRY after reconnecting.",
                color = Color(0xFFFFC078),
                fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF332719)).padding(10.dp)
            )
        }
        LazyColumn(state = chatListState, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(messages) { message ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp))
                            .background(if (message.fromUser) Color(0xFF075B7A) else Panel).padding(14.dp)
                    ) {
                        Text(message.text, color = Color.White, fontSize = 14.sp)
                        Text(
                            SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(message.timestamp)),
                            color = Muted,
                            fontSize = 9.sp,
                            modifier = Modifier.align(Alignment.End).padding(top = 5.dp)
                        )
                    }
                    if (!message.fromUser && message.text.isNotBlank()) {
                        Column {
                            IconButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(message.text)) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy response", tint = Cyan)
                            }
                            IconButton(
                                enabled = ttsReady,
                                onClick = { textToSpeech.speak(message.text, TextToSpeech.QUEUE_FLUSH, null, "vlas-${message.hashCode()}") }
                            ) { Icon(Icons.Default.VolumeUp, contentDescription = "Speak response", tint = if (ttsReady) Cyan else Muted) }
                        }
                    }
                }
            }
            if (loading) item { Text("VLAS is thinking…", color = Cyan, fontSize = 12.sp) }
        }
        if (messages.size <= 2) {
            Text("QUICK PROMPTS", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Explain a topic", "Help me make a plan", "Brainstorm ideas", "Summarize this").forEach { suggestion ->
                    TextButton(onClick = {
                        input = when (suggestion) {
                            "Explain a topic" -> "Explain this topic step by step: "
                            "Help me make a plan" -> "Help me make a practical plan for: "
                            "Brainstorm ideas" -> "Brainstorm ideas for: "
                            else -> "Summarize this clearly: "
                        }
                    }) { Text(suggestion, color = Cyan, fontSize = 11.sp) }
                }
            }
        }
        error?.let { message ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(message, color = Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.weight(1f))
                if (!loading && messages.lastOrNull()?.fromUser == true) {
                    TextButton(onClick = {
                        error = null
                        loading = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) { sendToBackend(messages.toList(), backendUrl, personality) }
                            result.onSuccess {
                                appendActivityLog(context, "Chat retry succeeded")
                                messages.add(ChatMessage(it, false))
                            }.onFailure {
                                appendActivityLog(context, "Chat retry failed")
                                error = it.message ?: "Unable to reach VLAS backend."
                            }
                            loading = false
                        }
                    }) { Text("RETRY", color = Cyan, fontWeight = FontWeight.Bold) }
                }
            }
        }
        if (showClearConfirmation) {
            AlertDialog(
                onDismissRequest = { showClearConfirmation = false },
                title = { Text("Clear conversation?") },
                text = { Text("This removes the saved chat history from this device. This cannot be undone.") },
                confirmButton = {
                    TextButton(onClick = {
                        messages.clear()
                        messages.add(ChatMessage("Conversation cleared. What would you like to work on?", false))
                        error = null
                        showClearConfirmation = false
                    }) { Text("CLEAR", color = Color(0xFFFF8A80)) }
                },
                dismissButton = { TextButton(onClick = { showClearConfirmation = false }) { Text("CANCEL") } }
            )
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f).padding(10.dp),
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp),
                cursorBrush = Brush.verticalGradient(listOf(Cyan, Cyan)),
                decorationBox = { inner -> Box { if (input.isEmpty()) Text("Message VLAS…", color = Muted, fontSize = 14.sp); inner() } }
            )
            IconButton(
                enabled = !loading,
                onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        launchSpeechInput()
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            ) { Icon(Icons.Default.Mic, contentDescription = "Speak message", tint = Cyan) }
            IconButton(enabled = input.isNotBlank() && !loading, onClick = {
                val prompt = input.trim()
                input = ""
                error = null
                messages.add(ChatMessage(prompt, true))
                loading = true
                scope.launch {
                    val localReply = runLocalCommand(context, prompt)
                    if (localReply != null) {
                        appendActivityLog(context, "Local command handled: $prompt")
                        messages.add(ChatMessage(localReply, false))
                        loading = false
                    } else {
                        val result = withContext(Dispatchers.IO) { sendToBackend(messages.toList(), backendUrl, personality) }
                        result.onSuccess {
                            appendActivityLog(context, "Chat response received")
                            messages.add(ChatMessage(it, false))
                        }.onFailure {
                            appendActivityLog(context, "Chat request failed")
                            error = it.message ?: "Unable to reach VLAS backend."
                        }
                        loading = false
                    }
                }
            }) { Icon(Icons.Default.Send, contentDescription = "Send", tint = Cyan) }
        }
        Text(
            if (networkOnline) "Connected to a network. Tap the microphone to dictate or the speaker to hear a reply."
            else "No validated internet connection. Reconnect, then use RETRY if a message failed.",
            color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp)
        )
    }
}

private fun sendToBackend(history: List<ChatMessage>, backendUrl: String, personality: String): Result<String> = runCatching {
    require(isValidBackendUrl(backendUrl)) { "Open VLAS Settings and save your HTTPS backend URL ending in /chat." }
    val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    val conversation = JSONArray()
    history.takeLast(20).forEach { item ->
        conversation.put(JSONObject().put("role", if (item.fromUser) "user" else "assistant").put("content", item.text))
    }
    val json = JSONObject().put("messages", conversation).put("personality", personality).toString()
    val body = json.toRequestBody("application/json; charset=utf-8".toMediaType())
    val request = Request.Builder().url(backendUrl).post(body).build()
    client.newCall(request).execute().use { response ->
        val responseText = response.body?.string().orEmpty()
        if (!response.isSuccessful) error("Backend error (${response.code}): ${responseText.take(240)}")
        val parsed = JSONObject(responseText)
        parsed.optString("reply").takeIf { it.isNotBlank() } ?: error("Backend returned an empty reply.")
    }
}
