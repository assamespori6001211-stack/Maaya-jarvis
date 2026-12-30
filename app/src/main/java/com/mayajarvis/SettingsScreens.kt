package com.mayajarvis
import android.Manifest.permission as P
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlin.concurrent.thread

@Composable
fun BackTitle(icon: String, label: String, sub: String = "", back: () -> Unit) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    TextButton(back) { Text("←", color = Color.White, style = MaterialTheme.typography.headlineSmall) }
    Column(Modifier.weight(1f)) {
      Text("$icon $label", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
      if (sub.isNotEmpty()) Text(sub, color = Color(0xFF00E5FF))
    }
  }
}

@Composable
fun SavedNote(text: String) {
  if (text.isNotEmpty()) Text("✅ $text", color = Color(0xFF00E676))
}

@Composable
fun ApiKeysScreen(s: Store, onKeys: (List<String>) -> Unit) {
  val ctx = LocalContext.current
  var keys by remember { mutableStateOf(s.keys) }
  var key by remember { mutableStateOf("") }
  var status by remember { mutableStateOf("") }
  fun save(list: List<String>, msg: String) { keys = list; s.keys = list; onKeys(list); status = msg }
  Section("GEMINI API KEYS (${keys.size}/4)") {
    Text("Reply ke liye yahi key chahiye. Key yahan paste karke Add key dabao, key sirf is phone me save hogi.")
    Button({ ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }) {
      Text("🌐 Free key lene ke liye AI Studio kholo")
    }
    Text("Wahan Create API key dabao, key copy karke yahan paste karo.")
    if (keys.isEmpty()) Text("⚠️ Abhi koi key nahi hai, isliye Maya AI reply nahi degi. Basic command (app kholo, back, home) bina key ke chalenge.", color = Color(0xFFFFD54F))
    keys.forEachIndexed { i, k -> Row(verticalAlignment = Alignment.CenterVertically) {
      Text((if (i == 0) "⭐ Default ••••" else "••••") + k.takeLast(4), Modifier.weight(1f))
      if (i > 0) TextButton({ save(listOf(k) + keys.filterIndexed { j, _ -> j != i }, "Default key badal gayi") }) { Text("Default") }
      TextButton({ key = k; save(keys.filterIndexed { j, _ -> j != i }, "Key edit ke liye neeche aa gayi, badal kar Add key dabao") }) { Text("Edit") }
      TextButton({ save(keys.filterIndexed { j, _ -> j != i }, "Key delete ho gayi") }) { Text("Delete") }
    } }
    OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), label = { Text("API key paste karo") },
      visualTransformation = PasswordVisualTransformation(), singleLine = true)
    Button({
      val k = key.filter { !it.isWhitespace() }
      if (k.length < 20) status = "Ye key bahut chhoti lagti hai, poori key paste karo"
      else if (k in keys) status = "Ye key pehle se save hai"
      else { save(keys + k, "API key save ho gayi. Ab Key test karo dabao."); key = "" }
    }, enabled = key.isNotBlank() && keys.size < 4) { Text("Add key") }
    OutlinedButton({
      status = "Key test ho rahi hai..."
      thread { val r = Gemini.ask(s, "MAYA", "Sirf itna bolo: key chal rahi hai")
        android.os.Handler(ctx.mainLooper).post { status = r } }
    }, enabled = keys.isNotEmpty()) { Text("Key test karo") }
    s.p.getString("lastGemini", "")?.takeIf { it.isNotEmpty() }?.let { Text("Aakhri Gemini haal: $it") }
    Text("Pehli key default hai. Ek key ki limit khatm ho to dusri key apne aap chalegi (4 key tak).")
    SavedNote(status)
  }
}

@Composable
fun ModelScreen(s: Store, onModel: (String) -> Unit) {
  val ctx = LocalContext.current
  var model by remember { mutableStateOf(s.model) }
  var models by remember { mutableStateOf(listOf<String>()) }
  var manual by remember { mutableStateOf("") }
  var status by remember { mutableStateOf("") }
  fun pick(m: String) { model = m; s.model = m; onModel(m); status = "Model save ho gaya: $m" }
  Section("AI MODEL CHUNO") {
    Text("Abhi wala model: $model", fontWeight = FontWeight.Bold)
    Text("Neeche wale model me se ek dabao, turant save ho jayega.")
    listOf("gemini-flash-latest", "gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.5-pro").forEach { m ->
      Card({ pick(m) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(if (model == m) Color(0xFF3A1280) else Color(0xFF0D0820))) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(if (model == m) "●" else "○", color = Color(0xFF00E5FF)); Spacer(Modifier.width(10.dp))
          Text(m, color = Color.White)
        }
      }
    }
    OutlinedButton({
      if (s.keys.isEmpty()) status = "Pehle Gemini API Manager me key dalo, tabhi model list aayegi"
      else { status = "Model list aa rahi hai..."
        thread { val m = Gemini.models(s); android.os.Handler(ctx.mainLooper).post {
          models = m; status = if (m.isEmpty()) "Model list nahi aayi. Key galat ho sakti hai ya net band hai." else "${m.size} model mile, ek chuno" } } }
    }) { Text("🔄 Meri key se model list lao") }
    models.forEach { m ->
      Card({ pick(m) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(if (model == m) Color(0xFF3A1280) else Color(0xFF0D0820))) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(if (model == m) "●" else "○", color = Color(0xFF00E5FF)); Spacer(Modifier.width(10.dp))
          Text(m, color = Color.White)
        }
      }
    }
    OutlinedTextField(manual, { manual = it }, Modifier.fillMaxWidth(), label = { Text("Ya model ka naam khud likho") }, singleLine = true)
    Button({ if (manual.isNotBlank()) pick(manual.trim().removePrefix("models/")) }, enabled = manual.isNotBlank()) { Text("Ye model save karo") }
    OutlinedButton({
      status = "Model test ho raha hai..."
      thread { val r = Gemini.ask(s, "MAYA", "Sirf itna bolo: model chal raha hai")
        android.os.Handler(ctx.mainLooper).post { status = r } }
    }) { Text("Model test karo") }
    SavedNote(status)
  }
}

@Composable
fun VoicesScreen(s: Store) {
  var persona by remember { mutableStateOf(Voice.persona.value) }
  var rate by remember { mutableFloatStateOf(s.p.getFloat("rate", 1f)) }
  Section("KAUN BOLEGA") {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf("MAYA", "JARVIS").forEach { n ->
        FilterChip(persona == n, { persona = n; Voice.persona.value = n; s.p.edit().putString("persona", n).apply() }, { Text(n) })
      }
    }
    Text("Abhi $persona bolega. Naam bolkar bhi badal sakte ho: \"Maya\" ya \"Jarvis\".")
  }
  Section("AWAAZ KI PITCH") {
    listOf("MAYA" to 1.25f, "JARVIS" to 0.75f).forEach { (n, d) ->
      var v by remember(n) { mutableFloatStateOf(s.p.getFloat("pitch$n", d)) }
      Text("$n pitch: ${"%.2f".format(v)}")
      Slider(v, { v = it; s.p.edit().putFloat("pitch$n", it).apply() }, valueRange = 0.5f..1.5f)
    }
    Text("Bolne ki speed: ${"%.2f".format(rate)}")
    Slider(rate, { rate = it; s.p.edit().putFloat("rate", it).apply() }, valueRange = 0.5f..1.8f)
  }
  VoicePickSection(s)
}

@Composable
fun LanguageScreen(s: Store, onLang: (String) -> Unit) {
  var lang by remember { mutableStateOf(s.p.getString("lang", "hi-IN")!!) }
  var reply by remember { mutableStateOf(s.p.getString("replylang", "auto")!!) }
  Section("SUNNE KI BHASHA") {
    listOf("hi-IN" to "Hindi", "en-IN" to "English", "hinglish" to "Hinglish",
      "bhojpuri" to "Bhojpuri", "thethi" to "Thethi", "maithili" to "Maithili",
      "assamese" to "Assamese").forEach { (code, label) ->
      Card({ lang = code; s.p.edit().putString("lang", code).apply(); onLang(code) }, Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(if (lang == code) Color(0xFF3A1280) else Color(0xFF0D0820))) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(if (lang == code) "●" else "○", color = Color(0xFF00E5FF)); Spacer(Modifier.width(10.dp))
          Text("$label ($code)", color = Color.White)
        }
      }
    }
    SavedNote("Sunne ki bhasha: $lang")
    Text("Chuni bhasha phone par na chale to Hindi, phir English apne aap try hogi — kuch aur karna nahi padega.")
  }
  Section("REPLY KI BHASHA") {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      listOf("auto" to "Auto", "hinglish" to "Hinglish", "hindi" to "Hindi", "english" to "English", "bhojpuri" to "Bhojpuri", "thethi" to "Thethi", "maithili" to "Maithili", "assamese" to "Assamese").forEach { (code, label) ->
        FilterChip(reply == code, { reply = code; s.p.edit().putString("replylang", code).apply() }, { Text(label) })
      }
    }
    Text("Auto matlab jis bhasha me bologe, usi me reply milega.")
  }
  Section("AUR BHASHA SETTING") {
    PrefToggles(s, listOf("autolang" to "Auto language pehchano (Android 14+)", "noise" to "Noise reduction (Android 13+)"))
  }
}

@Composable
fun VirtualMouseScreen(s: Store) {
  val ctx = LocalContext.current
  var cursor by remember { mutableStateOf(s.p.getBoolean("cursor", true)) }
  var size by remember { mutableFloatStateOf(s.p.getFloat("size", 32f)) }
  var cx by remember { mutableFloatStateOf(0.5f) }
  var cy by remember { mutableFloatStateOf(0.5f) }
  var interval by remember { mutableFloatStateOf(s.p.getInt("automs", 1000).toFloat()) }
  var status by remember { mutableStateOf("") }
  Section("ARROW CURSOR") {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("Arrow cursor dikhao", Modifier.weight(1f))
      Switch(cursor, { cursor = it; s.p.edit().putBoolean("cursor", it).apply(); Ctl.me?.show()
        status = if (Ctl.me == null) "Save ho gaya. Cursor ke liye Accessibility chaloo karo" else "Cursor setting save ho gayi" })
    }
    Text("Cursor size: ${size.toInt()}")
    Slider(size, { size = it; s.p.edit().putFloat("size", it).apply() }, valueRange = 20f..64f,
      onValueChangeFinished = { Ctl.me?.show() })
    Text("Arrow position (bayein-dayein, upar-neeche)")
    Slider(cx, { cx = it; Ctl.me?.place(cx, cy) })
    Slider(cy, { cy = it; Ctl.me?.place(cx, cy) })
    OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Accessibility chaloo karo") }
    OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }) { Text("Overlay permission do") }
    SavedNote(status)
  }
  Section("AUTOCLICKER") {
    Text("Har tap ke beech ka time: ${interval.toInt()} ms")
    Slider(interval, { interval = it; s.p.edit().putInt("automs", it.toInt()).apply() }, valueRange = 200f..5000f)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Button({ status = Ctl.me?.autoclick(true) ?: "Pehle Accessibility chaloo karo" }, Modifier.weight(1f)) { Text("👆 Chalu karo") }
      OutlinedButton({ status = Ctl.me?.autoclick(false) ?: "Pehle Accessibility chaloo karo" }, Modifier.weight(1f)) { Text("✋ Band karo") }
    }
    Text("Password/OTP/PIN/payment wali screen par autoclick khud band ho jayega.")
  }
}

@Composable
fun BackgroundScreen(s: Store, start: () -> Unit, stop: () -> Unit) {
  val ctx = LocalContext.current
  Section("BACKGROUND LISTENING") {
    Text(Voice.status.value, color = Color.White)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Button(start, Modifier.weight(1f)) { Text("🔴 Live Voice Chalu Karo") }
      OutlinedButton(stop, Modifier.weight(1f)) { Text("Band karo") }
    }
    Text("Ek baar chalu karo, phir lagatar sunna-jawab-sunna chalega. Bolte time beech me bologe to ruk kar sunegi. Band karne ke liye Band karo dabao ya bolo \"live band karo\".")
    PrefToggles(s, listOf(
      "bargein" to "Beech me tokna (headphone behtar)",
      "noise" to "Noise reduction (Android 13+)",
      "autolang" to "Auto language pehchano (Android 14+)",
      "card" to "Upar Listening card dikhao"))
  }
  Section("BAND NA HO, ISKE LIYE") {
    OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))) }) {
      Text("Battery optimization se chhoot do") }
    OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }) {
      Text("Notification settings") }
  }
}

@Composable
fun CallMessageScreen(s: Store) {
  var cc by remember { mutableStateOf(s.p.getString("cc", "91")!!) }
  var status by remember { mutableStateOf("") }
  val perms = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
    status = "Permission ka jawab mil gaya. Ab bolo: \"Mummy ko call karo\""
  }
  Section("CALL AUR MESSAGE") {
    Button({ perms.launch(arrayOf(P.READ_CONTACTS, P.CALL_PHONE, P.SEND_SMS, P.ANSWER_PHONE_CALLS)) }) {
      Text("Call, SMS aur Contacts permission do") }
    PrefToggles(s, listOf("calls" to "Voice se call ki anumati", "msgs" to "Voice se SMS/WhatsApp ki anumati"))
    OutlinedTextField(cc, { cc = it.filter { ch -> ch.isDigit() }; s.p.edit().putString("cc", cc).apply() },
      Modifier.fillMaxWidth(), label = { Text("WhatsApp country code (India: 91)") }, singleLine = true)
    Text("Call ya message se pehle Maya hamesha puchegi: haan ya nahi. Bina haan ke kuch nahi bhejegi.")
    SavedNote(status)
  }
}

@Composable
fun HistoryMemoryScreen(s: Store, openHistory: () -> Unit, reload: () -> Unit) {
  val ctx = LocalContext.current
  var status by remember { mutableStateOf("") }
  Section("CHAT HISTORY AUR MEMORY") {
    PrefToggles(s, listOf("save" to "Chat history save karo", "autosync" to "Live sync (Firebase password dalne ke baad)"))
    Button(openHistory, Modifier.fillMaxWidth()) { Text("🕘 Poori history kholo") }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      OutlinedButton({ s.clear(); reload(); status = "Saari history delete ho gayi" }, Modifier.weight(1f)) { Text("🗑️ Clear All") }
      Button({ ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, s.list().joinToString("\n") { "${it.first}: ${it.second}" }), "Export")) },
        Modifier.weight(1f)) { Text("⬇ Export") }
    }
    SavedNote(status)
  }
  ChatList(s, reload)
}

@Composable
fun ThemeScreen(s: Store, onTheme: (String) -> Unit) {
  ThemeNotifSection(s, onTheme)
  Section("CARD AUR NOTIFICATION") {
    PrefToggles(s, listOf("card" to "Upar Listening card dikhao"))
    Text("Theme badalte hi turant lag jayega aur save bhi ho jayega.")
  }
}

@Composable
fun PrivacyScreen(s: Store, onTheme: (String) -> Unit, reload: () -> Unit) {
  val ctx = LocalContext.current
  Section("SURAKSHA") {
    Text("🛡️ Password/OTP/PIN/UPI/payment wali screen par auto tap, type, autoclick aur screenshot band rehta hai. Wahan aap khud karoge.")
    PrefToggles(s, listOf(
      "secure" to "App ka screenshot roko (app dobara kholo)",
      "aicontrol" to "Gemini se phone control ki anumati",
      "save" to "Chat history save karo",
      "card" to "Upar Listening card dikhao"))
  }
  Section("PERMISSION") {
    OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
      Text(if (Ctl.me != null) "Accessibility: chaloo hai" else "Accessibility chaloo karo (screen padhne aur control ke liye)") }
    OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }) {
      Text("Overlay permission (arrow cursor ke liye)") }
    OutlinedButton({ ctx.startActivity(DeviceCtl.enableIntent(ctx)) }) {
      Text(if (DeviceCtl.active(ctx)) "Device Admin: chaloo hai (screen off)" else "Device Admin chaloo karo (screen off ke liye)") }
    OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))) }) {
      Text("Battery optimization se chhoot do") }
  }
  AccountSyncSection(s, reload)
  ResetSettingsButton(s, onTheme)
}
