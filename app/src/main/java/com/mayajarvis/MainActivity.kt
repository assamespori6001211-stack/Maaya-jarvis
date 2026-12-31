package com.mayajarvis
import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
  private val ask = registerForActivityResult(RequestMultiplePermissions()) {
    // Kuch phone (vivo) par result map me key aati hi nahi, isliye asal permission dobara check karo
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED)
      startForegroundService(Intent(this, Voice::class.java).putExtra("live", true))
    else { Voice.phase.value = "Error"; Voice.status.value = "Mic permission nahi mili. Settings > Apps > MAYA + JARVIS > Permissions me Microphone allow karo." }
  }
  private fun startVoice() {
    // Permission pehle se Allowed hai to dobara mat mango, seedha live chalu karo
    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
      if (android.os.Build.VERSION.SDK_INT >= 33 &&
          checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
        ask.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
      startForegroundService(Intent(this, Voice::class.java).putExtra("live", true))
    } else ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS))
  }
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val s = Store(this)
    Voice.persona.value = s.p.getString("persona", "JARVIS")!!
    if (s.p.getBoolean("secure", false)) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
    setContent {
      var theme by remember { mutableStateOf(s.p.getString("theme", "dark")!!) }
      MaterialTheme(scheme(Voice.persona.value, theme == "dark" || theme == "system" && isSystemInDarkTheme())) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        var keys by remember { mutableStateOf(s.keys) }
        var key by remember { mutableStateOf("") }
        var model by remember { mutableStateOf(s.model) }
        var models by remember { mutableStateOf(listOf<String>()) }
        var q by remember { mutableStateOf("") }
        var chat by remember { mutableStateOf(s.list()) }
        var size by remember { mutableFloatStateOf(s.p.getFloat("size", 32f)) }
        var cursor by remember { mutableStateOf(s.p.getBoolean("cursor", true)) }
        var lang by remember { mutableStateOf(s.p.getString("lang", "hi-IN")!!) }
        var tab by remember { mutableStateOf(if (s.p.getBoolean("welcomed", false)) "Home" else "Welcome") }
        // Live chal raha ho to screen band na ho — kuch bhi karo, screen pe chalta rahe.
        // Live band karte hi screen apne aap normal timeout par aa jayegi.
        LaunchedEffect(Voice.live.value) {
          if (Voice.live.value)
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
          else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        LaunchedEffect(Unit) {
          var n = 0
          while (true) {
            kotlinx.coroutines.delay(2000)
            chat = s.list(q); keys = s.keys
            if (++n % 15 == 0) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Cloud.auto(s) }
          }
        }
        val subScreens = listOf("ApiKeys","Model","Voices","Language","VirtualMouse","Background","AppControl","PhoneControl","CallMessage","HistoryMemory","Theme","Privacy")
        Column(Modifier.safeDrawingPadding()) {
        Column(Modifier.weight(1f).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          val start = { startVoice() }
          val startLive = { tab = "Voice"; startVoice() }
          // Band karna service ko bolo, taaki wo yaad rakhe Boss ne band kiya hai
          // aur apne aap dobara chalu na ho jaye
          val stop = { Voice.live.value = false; Voice.phase.value = "Band hai"; Voice.status.value = "Live voice band ho gaya. Mic dabakar phir chalu karo."; startService(Intent(this@MainActivity, Voice::class.java).setAction("stop")); Unit }
          val enter = { t: String -> s.p.edit().putBoolean("welcomed", true).apply(); tab = t; chat = s.list() }
          BackHandler(tab in subScreens) { tab = "Settings" }
          BackHandler(tab == "Voice") { tab = "Home" }
          if (tab == "Welcome") Welcome({ enter("Settings") }) { enter("Home") }
          // Live status har screen par dikhta rahe, Boss kuch bhi kare
          if (tab != "Welcome" && tab != "Voice") {
            Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(Color(0xFF140A2E))) {
              Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(phaseLabel(), color = phaseColor(), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text(Voice.status.value, color = Color.White)
                if (Voice.live.value) OutlinedButton(stop) { Text("✕ Live Band Karo") }
                if (keys.isEmpty()) {
                  Text("⚠️ API key nahi dali hai, isliye Maya reply nahi degi.", color = Color(0xFFFFD54F))
                  Button({ tab = "ApiKeys" }) { Text("Settings me API key dalo") }
                }
              }
            }
          }
          if (tab == "Home") Home(chat, enter, { prompt ->
            tab = "Chat"
            thread { Brain.handle(applicationContext, s, Voice.persona.value, prompt); runOnUiThread { chat = s.list() } }
          }, startLive)
          if (tab == "Voice") Talk(chat, startLive, stop)
          if (tab == "Chat" || tab == "Voice") Row { listOf("MAYA", "JARVIS").forEach { n -> FilterChip(Voice.persona.value == n, { Voice.persona.value = n; s.p.edit().putString("persona", n).apply() }, { Text(n) }) } }
          if (tab == "Chat") {
          ChatHeader(Voice.persona.value) { tab = "Home" }
          Indicator(); Messages(chat)
          Waveform()
          ChatBox(s) { chat = s.list() }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(startLive) { Text("🔴 Live Voice") }
            OutlinedButton(stop) { Text("Band karo") }
            TextButton({ chat = s.list() }) { Text("Refresh") }
          }
          }
          if (tab == "AppControl") { BackTitle("▦", "App Control", "App kholo") { tab = "Settings" }; AppControl() }
          if (tab == "PhoneControl") { BackTitle("⚡", "Phone Control", "Voice Command Ready") { tab = "Settings" }; PhoneControl(); Waveform() }
          if (tab == "ApiKeys") { BackTitle("🔑", "Gemini API Manager", "${keys.size}/4 keys") { tab = "Settings" }; ApiKeysScreen(s) { keys = it } }
          if (tab == "Model") { BackTitle("🤖", "AI Model Selection", model) { tab = "Settings" }; ModelScreen(s) { model = it } }
          if (tab == "Voices") { BackTitle("🎙️", "MAYA & JARVIS Voices") { tab = "Settings" }; VoicesScreen(s) }
          if (tab == "Language") { BackTitle("🌐", "Language Settings", lang) { tab = "Settings" }; LanguageScreen(s) { lang = it } }
          if (tab == "VirtualMouse") { BackTitle("➤", "Virtual Mouse Settings", "Arrow Cursor") { tab = "Settings" }; VirtualMouseScreen(s) }
          if (tab == "Background") { BackTitle("🎧", "Background Listening") { tab = "Settings" }; BackgroundScreen(s, start, stop) }
          if (tab == "CallMessage") { BackTitle("📞", "Call & Message Settings") { tab = "Settings" }; CallMessageScreen(s) }
          if (tab == "HistoryMemory") { BackTitle("🕘", "Chat History & Memory") { tab = "Settings" }; HistoryMemoryScreen(s, { tab = "History" }) { chat = s.list() } }
          if (tab == "Theme") { BackTitle("🎨", "Theme & Notifications") { tab = "Settings" }; ThemeScreen(s) { theme = it } }
          if (tab == "Privacy") { BackTitle("🛡️", "Privacy & Security") { tab = "Settings" }; PrivacyScreen(s, { theme = it }) { chat = s.list() } }
          if (tab == "Settings") {
          ScreenTitle("⚙️", "Settings", "Kisi bhi item ko dabao, uski screen khulegi")
          Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(Color(0xFF140A2E))) {
            Row(Modifier.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
              Avatar(52.dp); Spacer(Modifier.width(14.dp))
              Column { Text("Bittu Kumar", color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text("Boss", color = Color(0xFFCFC4FF)) }
            }
          }
          MenuRow("🔑", "Gemini API Manager", "${keys.size}/4 keys") { tab = "ApiKeys" }
          MenuRow("🤖", "AI Model Selection", model) { tab = "Model" }
          MenuRow("🎙️", "MAYA & JARVIS Voices", Voice.persona.value) { tab = "Voices" }
          MenuRow("🌐", "Language Settings", lang) { tab = "Language" }
          MenuRow("➤", "Virtual Mouse Settings", "Arrow Cursor") { tab = "VirtualMouse" }
          MenuRow("🎧", "Background Listening", "Mic dabakar ya Maya/Jarvis bolkar") { tab = "Background" }
          MenuRow("▦", "App Control", "YouTube, WhatsApp, Chrome...") { tab = "AppControl" }
          MenuRow("⚡", "Phone Control", "Screen, Back, Home, Power") { tab = "PhoneControl" }
          MenuRow("📞", "Call & Message Settings") { tab = "CallMessage" }
          MenuRow("🕘", "Chat History & Memory") { tab = "HistoryMemory" }
          MenuRow("🎨", "Theme & Notifications", theme) { tab = "Theme" }
          MenuRow("🛡️", "Privacy & Security", "Password/OTP screen par auto tap band") { tab = "Privacy" }
          }
          if (tab == "History") {
          ScreenTitle("🕘", "Chat History")
          OutlinedTextField(q, { q = it; chat = s.list(it) }, Modifier.fillMaxWidth(),
            label = { Text("🔍 Search chats...") },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
          ChatList(s) { chat = s.list() }
          s.timed(q).forEach { (role, text, ts) ->
            Card({ tab = "Chat" }, Modifier.fillMaxWidth(),
              shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
              colors = CardDefaults.cardColors(Color(0xFF0D0820))) {
              Row(Modifier.padding(14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(if (role == "user") "👤" else "💬"); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                  Text(text.take(60), color = Color.White, maxLines = 1)
                  Text(if (ts > 0) java.text.SimpleDateFormat("dd MMM, hh:mm a").format(java.util.Date(ts)) else role,
                    color = Color(0xFFCFC4FF), style = MaterialTheme.typography.bodySmall)
                }
                Text("›", color = Color(0xFFCFC4FF))
              }
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton({ s.clear(); chat = emptyList() }, Modifier.weight(1f)) { Text("🗑️ Clear All") }
            Button({ startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
              .putExtra(Intent.EXTRA_TEXT, s.list().joinToString("\n") { "${it.first}: ${it.second}" }), "Export")) },
              Modifier.weight(1f)) { Text("⬇ Export") }
          }
          }
        }
        if (tab != "Welcome") NavigationBar(containerColor = Color(0xFF0D0820)) {
          listOf("Home" to "🏠", "Chat" to "💬", "History" to "🕘", "Settings" to "⚙️").forEach { (t, i) ->
            NavigationBarItem(tab == t || (t == "Settings" && tab in subScreens), { tab = t; chat = s.list() }, { Text(i) }, label = { Text(t) })
          }
        }
        }
      } }
    }
  }
}
