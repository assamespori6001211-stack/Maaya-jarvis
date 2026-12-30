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
    if (it[Manifest.permission.RECORD_AUDIO] == true) startForegroundService(Intent(this, Voice::class.java))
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
          while (true) {
            kotlinx.coroutines.delay(30000)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Cloud.auto(s) }
            chat = s.list(q)
          }
        }
        Column(Modifier.safeDrawingPadding()) {
        Column(Modifier.weight(1f).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          val start = { ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)) }
          val stop = { stopService(Intent(this@MainActivity, Voice::class.java)); Unit }
          val enter = { t: String -> s.p.edit().putBoolean("welcomed", true).apply(); tab = t; chat = s.list() }
          if (tab == "Welcome") Welcome({ enter("Settings") }) { enter("Home") }
          if (tab == "Home") Home(chat, enter, { prompt ->
            tab = "Chat"
            thread { Brain.handle(applicationContext, s, Voice.persona.value, prompt); runOnUiThread { chat = s.list() } }
          }, start)
          if (tab == "Voice") Talk(chat, start, stop)
          if (tab == "Chat" || tab == "Voice") Row { listOf("MAYA", "JARVIS").forEach { n -> FilterChip(Voice.persona.value == n, { Voice.persona.value = n; s.p.edit().putString("persona", n).apply() }, { Text(n) }) } }
          if (tab == "Chat") {
          Text("👑 " + Voice.persona.value, style = MaterialTheme.typography.headlineMedium, color = Color.White)
          Text("● Online", color = Color(0xFF00E676))
          Indicator(); ChatBox(s) { chat = s.list() }
          Button({ ask.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)) }) { Text("सुनना शुरू करें") }
          OutlinedButton({ stopService(Intent(this@MainActivity, Voice::class.java)) }) { Text("बंद करें") }
          TextButton({ chat = s.list() }) { Text("Refresh") }
          Messages(chat)
          }
          if (tab == "Settings") {
          Title("⚙️ Settings")
          AppControl()
          PhoneControl()
          OutlinedButton({ startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:$packageName"))) }) { Text("Battery optimization से छूट दें") }
          OutlinedButton({ startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Accessibility चालू करें (screen पढ़ने और control के लिए)") }
  Section("GEMINI API KEYS") {
          Text("Gemini API Keys (${keys.size}/4)")
          keys.forEachIndexed { i, k -> Row {
            Text("••••${k.takeLast(4)}", Modifier.weight(1f))
            TextButton({ key = k; keys = keys.filterIndexed { j, _ -> j != i }; s.keys = keys }) { Text("Edit") }
            TextButton({ keys = keys.filterIndexed { j, _ -> j != i }; s.keys = keys }) { Text("Delete") }
          } }
          OutlinedTextField(key, { key = it }, label = { Text("API key") }, visualTransformation = PasswordVisualTransformation())
          Button({ keys = keys + key.trim(); s.keys = keys; key = "" }, enabled = key.isNotBlank() && keys.size < 4) { Text("Add key") }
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
          ChatList(s) { chat = s.list() }
          Text("🕘 Chat History", style = MaterialTheme.typography.titleLarge, color = Color.White)
          OutlinedTextField(q, { q = it; chat = s.list(it) }, label = { Text("Search") })
          Row {
            TextButton({ chat = s.list(q) }) { Text("Refresh") }
            TextButton({ startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
              .putExtra(Intent.EXTRA_TEXT, s.list().joinToString("\n") { "${it.first}: ${it.second}" }), "Export")) }) { Text("Export") }
            TextButton({ s.clear(); chat = emptyList() }) { Text("Clear all") }
          }
          chat.forEach { Text("${it.first}: ${it.second}") }
          }
        }
        if (tab != "Welcome") NavigationBar(containerColor = Color(0xFF0D0820)) {
          listOf("Home" to "🏠", "Chat" to "💬", "History" to "🕘", "Settings" to "⚙️").forEach { (t, i) ->
            NavigationBarItem(tab == t, { tab = t; chat = s.list() }, { Text(i) }, label = { Text(t) })
          }
        }
        }
      } }
    }
  }
}
