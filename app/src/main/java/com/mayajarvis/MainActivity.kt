package com.mayajarvis
import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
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
    if (it[Manifest.permission.RECORD_AUDIO] == true)
      startForegroundService(Intent(this, Voice::class.java).putExtra("talk", true))
    else Voice.status.value = "Mic permission nahi mili. Settings > Apps > MAYA + JARVIS > Permissions me Microphone allow karo."
  }
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val s = Store(this)
    Voice.persona.value = s.p.getString("persona", "JARVIS")!!
    if (s.p.getBoolean("secure", false)) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
    setContent {
      var theme by remember { mutableStateOf(s.p.getString("theme", "dark")!!) }
      MaterialTheme(scheme(Voice.persona.value, theme == "dark" || theme == "system" && isSystemInDarkTheme())) { Surface(Modifier.fillMaxSize(), color = Color(0xFF05030D)) {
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
        LaunchedEffect(Unit) {
          var n = 0
          while (true) {
            kotlinx.coroutines.delay(2000)
            chat = s.list(q); keys = s.keys
            if (++n % 15 == 0) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Cloud.auto(s) }
          }
        }
        Column(Modifier.safeDrawingPadding()) {
        Column(Modifier.weight(1f).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          val start = { ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)) }
          val stop = { stopService(Intent(this@MainActivity, Voice::class.java)); Unit }
          val enter = { t: String -> s.p.edit().putBoolean("welcomed", true).apply(); tab = t; chat = s.list() }
          if (tab == "Welcome") Welcome({ enter("Settings") }) { enter("Home") }
          if (tab == "Home" || tab == "Chat") {
            Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
              colors = CardDefaults.cardColors(Color(0xFF140A2E))) {
              Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(Voice.status.value, color = Color.White)
                if (keys.isEmpty()) {
                  Text("⚠️ API key nahi dali hai, isliye Maya reply nahi degi.", color = Color(0xFFFFD54F))
                  Button({ tab = "Settings" }) { Text("Settings me API key dalo") }
                }
              }
            }
          }
          if (tab == "Home") Home(chat, enter, { prompt ->
            tab = "Chat"
            thread { Brain.handle(applicationContext, s, Voice.persona.value, prompt); runOnUiThread { chat = s.list() } }
          }, start)
          if (tab == "Voice") Talk(chat, start, stop)
          if (tab == "Chat" || tab == "Voice") Row { listOf("MAYA", "JARVIS").forEach { n -> FilterChip(Voice.persona.value == n, { Voice.persona.value = n; s.p.edit().putString("persona", n).apply() }, { Text(n) }) } }
          if (tab == "Chat") {
          ChatHeader(Voice.persona.value) { tab = "Home" }
          Indicator(); Messages(chat)
          Waveform()
          ChatBox(s) { chat = s.list() }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)) }) { Text("🎙️ Bolo") }
            OutlinedButton({ stopService(Intent(this@MainActivity, Voice::class.java)) }) { Text("Band karo") }
            TextButton({ chat = s.list() }) { Text("Refresh") }
          }
          }
          if (tab == "AppControl") { ScreenTitle("▦", "App Control"); AppControl() }
          if (tab == "PhoneControl") { ScreenTitle("⚡", "Phone Control", "Voice Command Ready"); PhoneControl(); Waveform() }
          if (tab == "Settings") {
          ScreenTitle("⚙️", "Settings")
          Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(Color(0xFF140A2E))) {
            Row(Modifier.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
              Avatar(52.dp); Spacer(Modifier.width(14.dp))
              Column { Text("Bittu Kumar", color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text("Boss", color = Color(0xFFCFC4FF)) }
            }
          }
          MenuRow("🔑", "Gemini API Manager", "${keys.size}/4 keys") { tab = "Settings" }
          MenuRow("🤖", "AI Model Selection", model) { tab = "Settings" }
          MenuRow("🎙️", "MAYA & JARVIS Voices") { tab = "Settings" }
          MenuRow("🌐", "Language Settings", "Hindi, English, Hinglish...") { tab = "Settings" }
          MenuRow("➤", "Virtual Mouse Settings", "Arrow Cursor") { tab = "Settings" }
          MenuRow("🎧", "Background Listening", "Mic dabakar ya Maya/Jarvis bolkar") { start() }
          MenuRow("▦", "App Control", "YouTube, WhatsApp, Chrome...") { tab = "AppControl" }
          MenuRow("⚡", "Phone Control", "Screen, Back, Home, Power") { tab = "PhoneControl" }
          MenuRow("📞", "Call & Message Settings") { tab = "Settings" }
          MenuRow("🕘", "Chat History & Memory") { tab = "History" }
          MenuRow("🎨", "Theme & Notifications") { tab = "Settings" }
          MenuRow("🛡️", "Privacy & Security", "Password/OTP screen par auto tap band") { tab = "Settings" }
          OutlinedButton({ startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:$packageName"))) }) { Text("Battery optimization से छूट दें") }
          OutlinedButton({ startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Accessibility चालू करें (screen पढ़ने और control के लिए)") }
          OutlinedButton({ startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:$packageName"))) }) { Text("Overlay permission (arrow cursor ke liye)") }
          OutlinedButton({ startActivity(DeviceCtl.enableIntent(this@MainActivity)) }) { Text(if (DeviceCtl.active(this@MainActivity)) "Device Admin: chaloo hai (screen off)" else "Device Admin chaloo karo (screen off ke liye)") }
  Section("GEMINI API KEYS") {
          Text("Reply ke liye yahi key chahiye. Key yahan paste karke Add key dabao, key sirf is phone me save hogi.")
          Text("Free key lene ke liye browser me aistudio.google.com/apikey kholo, Create API key dabao, key copy karke yahan paste karo.")
          Text("Gemini API Keys (${keys.size}/4)")
          keys.forEachIndexed { i, k -> Row {
            Text("••••${k.takeLast(4)}", Modifier.weight(1f))
            TextButton({ key = k; keys = keys.filterIndexed { j, _ -> j != i }; s.keys = keys }) { Text("Edit") }
            TextButton({ keys = keys.filterIndexed { j, _ -> j != i }; s.keys = keys }) { Text("Delete") }
          } }
          OutlinedTextField(key, { key = it }, label = { Text("API key") }, visualTransformation = PasswordVisualTransformation())
          Button({ keys = keys + key.trim(); s.keys = keys; key = ""; Voice.status.value = "API key save ho gayi. Ab mic dabakar bolo." }, enabled = key.isNotBlank() && keys.size < 4) { Text("Add key") }
          var keyTest by remember { mutableStateOf("") }
          OutlinedButton({
            keyTest = "Key test ho rahi hai..."
            thread { val r = Gemini.ask(s, "MAYA", "Sirf itna bolo: key chal rahi hai"); runOnUiThread { keyTest = r } }
          }, enabled = keys.isNotEmpty()) { Text("Key test karo") }
          if (keyTest.isNotEmpty()) Text(keyTest)
  }
  Section("MODEL") {
          Text("Model: $model")
          TextButton({ thread { val m = Gemini.models(s); runOnUiThread { models = m } } }) { Text("Models की list लाएँ") }
          models.forEach { m -> TextButton({ model = m; s.model = m; models = emptyList() }) { Text(m) } }
  }
  Section("VOICE और LANGUAGE") {
          Text("Voice language: $lang")
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("hi-IN", "en-IN", "as-IN").forEach { l -> FilterChip(lang == l, { lang = l; s.p.edit().putString("lang", l).apply() }, { Text(l) }) } }
          listOf("MAYA" to 1.25f, "JARVIS" to 0.75f).forEach { (n, d) ->
            var v by remember { mutableFloatStateOf(s.p.getFloat("pitch$n", d)) }
            Text("$n voice pitch")
            Slider(v, { v = it; s.p.edit().putFloat("pitch$n", it).apply() }, valueRange = 0.5f..1.5f)
          }
  }
  Section("ARROW CURSOR") {
          Row { Text("Arrow cursor", Modifier.weight(1f)); Switch(cursor, { cursor = it; s.p.edit().putBoolean("cursor", it).apply(); Ctl.me?.show() }) }
          Slider(size, { size = it; s.p.edit().putFloat("size", it).apply() }, valueRange = 20f..64f, onValueChangeFinished = { Ctl.me?.show() })
  }
          Extras(s, { theme = it }) { chat = s.list() }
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
            NavigationBarItem(tab == t || (t == "Settings" && tab in listOf("AppControl", "PhoneControl")), { tab = t; chat = s.list() }, { Text(i) }, label = { Text(t) })
          }
        }
        }
      } }
    }
  }
}
