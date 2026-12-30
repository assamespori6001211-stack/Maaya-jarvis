package com.mayajarvis
import android.Manifest.permission as P
import android.app.*
import android.content.*
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone as CP
import android.telecom.TelecomManager
import android.telephony.SmsManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.*
import java.net.*
import kotlin.concurrent.thread

object Phone {
  private var pending: (() -> String)? = null
  private fun ok(c: Context, p: String) = c.checkSelfPermission(p) == 0
  private fun find(c: Context, name: String): Pair<String, String>? {
    val l = mutableListOf<Pair<String, String>>()
    c.contentResolver.query(CP.CONTENT_URI, arrayOf(CP.DISPLAY_NAME, CP.NUMBER), "${CP.DISPLAY_NAME} LIKE ?", arrayOf("%$name%"), null)
      ?.use { while (it.moveToNext()) l.add(it.getString(0) to it.getString(1)) }
    l.firstOrNull { it.first.equals(name, true) }?.let { return it }
    l.firstOrNull()?.let { return it }
    // Hindi में सुने नाम को English contacts से मिलाना
    val tr = android.icu.text.Transliterator.getInstance("Any-Latin; Latin-ASCII; Lower")
    fun norm(t: String) = tr.transliterate(t).split(" ").joinToString(" ") { it.removeSuffix("a") }
    c.contentResolver.query(CP.CONTENT_URI, arrayOf(CP.DISPLAY_NAME, CP.NUMBER), null, null, null)
      ?.use { while (it.moveToNext()) if (norm(it.getString(0)) == norm(name)) return it.getString(0) to it.getString(1) }
    return null
  }
  /** Bina Accessibility ke app kholo. Na mile to saaf batao */
  fun openApp(c: Context, app: String): String {
    val alias = mapOf("youtube" to "com.google.android.youtube", "whatsapp" to "com.whatsapp",
      "chrome" to "com.android.chrome", "instagram" to "com.instagram.android",
      "play store" to "com.android.vending", "facebook" to "com.facebook.katana",
      "यूट्यूब" to "com.google.android.youtube", "व्हाट्सएप" to "com.whatsapp",
      "क्रोम" to "com.android.chrome", "इंस्टाग्राम" to "com.instagram.android")
    alias[app.lowercase()]?.let { pkg ->
      c.packageManager.getLaunchIntentForPackage(pkg)?.let {
        c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return "Boss, $app khul raha hai" }
    }
    if (app in listOf("camera", "कैमरा")) return try {
      c.startActivity(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "Boss, Camera khul raha hai"
    } catch (e: Exception) { "Boss, Camera nahi khula" }
    if (app in listOf("gallery", "गैलरी")) return try {
      c.startActivity(Intent(Intent.ACTION_VIEW).setType("image/*").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "Boss, Gallery khul rahi hai"
    } catch (e: Exception) { "Boss, Gallery nahi khuli" }
    val found = c.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
      .firstOrNull { it.loadLabel(c.packageManager).toString().equals(app, true) }
      ?: c.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .firstOrNull { it.loadLabel(c.packageManager).toString().contains(app, true) }
    if (found == null) return "Boss, $app naam ka app is phone me nahi mila"
    c.startActivity(c.packageManager.getLaunchIntentForPackage(found.activityInfo.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    return "Boss, ${found.loadLabel(c.packageManager)} khul raha hai"
  }
  fun run(c: Context, q: String): String? = try { handle(c, q) } catch (e: Exception) { "यह काम नहीं हो पाया" }
  private fun handle(c: Context, q: String): String? {
    val act = pending; pending = null
    if (act != null && q in listOf("yes", "confirm", "हाँ", "हां")) return act()
    if (act != null && q in listOf("no", "cancel", "नहीं")) return "रद्द किया"
    val tel = c.getSystemService(TelecomManager::class.java)
    if (q in listOf("answer call", "call uthao", "कॉल उठाओ", "end call", "reject call", "कॉल काटो")) {
      if (!ok(c, P.ANSWER_PHONE_CALLS)) return "Phone permission दें"
      @Suppress("DEPRECATION")
      if (q in listOf("answer call", "call uthao", "कॉल उठाओ")) tel.acceptRingingCall() else tel.endCall()
      return "ठीक है"
    }
    if (q == "speaker") return Ctl.me?.run("click speaker") ?: "Accessibility चालू करें"
    val msg = Regex("^(sms|whatsapp) (.+?) (saying|bolo|बोलो) (.+)$").find(q)
    val name = msg?.groupValues?.get(2)
      ?: Regex("^call (.+)$|^(.+?) को (?:कॉल|call) करो$").find(q)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
      ?: return null
    if (!ok(c, P.READ_CONTACTS)) return "Contacts permission दें"
    val (n, num) = find(c, name) ?: return "$name contacts में नहीं मिला"
    if (!c.getSharedPreferences("s", 0).getBoolean(if (msg == null) "calls" else "msgs", true)) return "यह Settings में बंद है"
    val ui = Ctl.me ?: return "Accessibility चालू करें"
    val text = msg?.groupValues?.get(4)
    pending = {
      when (msg?.groupValues?.get(1)) {
        null -> if (ok(c, P.CALL_PHONE)) { ui.startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", num, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); "Call लगा रहा है" } else "Call permission दें"
        "sms" -> if (ok(c, P.SEND_SMS)) { @Suppress("DEPRECATION") SmsManager.getDefault().sendTextMessage(num, null, text, null, null); "SMS भेजने के लिए दिया" } else "SMS permission दें"
        else -> {
          val d = num.filter { it.isDigit() }.let { if (it.length == 10) c.getSharedPreferences("s", 0).getString("cc", "91") + it else it }
          ui.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$d?text=${Uri.encode(text)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
          "WhatsApp खुल रहा है। भेजने के लिए कहें click send"
        }
      }
    }
    return if (msg == null) "$n, $num को call करूँ?" else "$n, $num को message: $text. हाँ या नहीं?"
  }
}

class Boot : BroadcastReceiver() {
  override fun onReceive(c: Context, i: Intent) {
    if (i.action != Intent.ACTION_BOOT_COMPLETED) return
    val m = c.getSystemService(NotificationManager::class.java)
    m.createNotificationChannel(NotificationChannel("b", "Restart", NotificationManager.IMPORTANCE_DEFAULT))
    val open = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    m.notify(2, Notification.Builder(c, "b").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("MAYA + JARVIS शुरू करने के लिए tap करें").setContentIntent(open).setAutoCancel(true).build())
  }
}

@Composable
fun ThemeNotifSection(s: Store, theme: (String) -> Unit) {
  val ctx = LocalContext.current
  Section("THEME और NOTIFICATIONS") {
  var cur by remember { mutableStateOf(s.p.getString("theme", "dark")!!) }
  Text("Abhi theme: $cur")
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("system" to "System", "dark" to "Dark Neon", "light" to "Light").forEach { (t, label) -> FilterChip(cur == t, { cur = t; s.p.edit().putString("theme", t).apply(); theme(t) }, { Text(label) }) } }
  OutlinedButton({ ctx.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }) { Text("Notification settings") }
  }
}

@Composable
fun VoicePickSection(s: Store) {
  val ctx = LocalContext.current
  LaunchedEffect(Unit) { Speaker.init(ctx) }
  Section("AWAAZ TEST KARO") {
  Text(Speaker.state.value)
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Button({
      Voice.lastReply.value = "Namaste Boss, main MAYA hoon. Ab main bolkar jawab dungi."
      Speaker.speak(ctx, Voice.lastReply.value, "MAYA")
    }, Modifier.weight(1f)) { Text("🔊 MAYA suno") }
    Button({
      Voice.lastReply.value = "Namaste Boss, main JARVIS hoon. Ab main bolkar jawab dunga."
      Speaker.speak(ctx, Voice.lastReply.value, "JARVIS")
    }, Modifier.weight(1f)) { Text("🔊 JARVIS suno") }
  }
  Text("Awaaz na aaye to pehle media volume badhao. Phir bhi na aaye to Google TTS lagao aur usme Hindi awaaz download karo.")
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedButton({ Speaker.installGoogleTts(ctx) }, Modifier.weight(1f)) { Text("Google TTS lagao") }
    OutlinedButton({ Speaker.openTtsSettings(ctx) }, Modifier.weight(1f)) { Text("TTS settings") }
  }
  }
  Section("PHONE KI AWAAZ CHUNO") {
  Text("MAYA unchi (ladki jaisi) pitch me, JARVIS neechi (ladka jaisi) pitch me bolega. Phone par do awaazein hon to dono ko alag awaaz milegi.")
  Text(if (Ctl.me != null) "Accessibility: चालू" else "Accessibility: बंद")
  }
}

@Composable
fun AccountSyncSection(s: Store, reload: () -> Unit) {
  val ctx = LocalContext.current
  var tick by remember { mutableIntStateOf(0) }
  var pass by remember { mutableStateOf("") }
  var status by remember { mutableStateOf("") }
  Section("ACCOUNT और SYNC") {
  listOf("fbKey" to "Firebase Web API key", "fbProject" to "Project ID", "email" to "Email", "backend" to "Backend https URL (optional)", "token" to "Backend token", "cc" to "WhatsApp country code (खाली न छोड़ें, India: 91)").forEach { (k, label) ->
    var v by remember { mutableStateOf(s.p.getString(k, if (k == "cc") "91" else "")!!) }
    OutlinedTextField(v, { v = it; s.p.edit().putString(k, it.trim()).apply() }, label = { Text(label) })
  }
  OutlinedTextField(pass, { pass = it; Cloud.pass = it }, label = { Text("Firebase password") }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
  Row { listOf(false to "Backup", true to "Restore").forEach { (r, label) ->
    TextButton({ status = "रुकें..."; thread { val x = Cloud.sync(s, pass, r); android.os.Handler(ctx.mainLooper).post { status = x; tick++; reload() } } }) { Text(label) }
  } }
  TextButton({ thread { val x = Cloud.signUp(s, pass); android.os.Handler(ctx.mainLooper).post { status = x } } }) { Text("नया account बनाएँ") }
  Text(status)
  }
}

@Composable
fun PrefToggles(s: Store, items: List<Pair<String, String>>) {
  items.forEach { (k, label) ->
    var on by remember(k) { mutableStateOf(s.p.getBoolean(k, k in listOf("card", "save", "calls", "msgs", "aicontrol"))) }
    Row { Text(label, Modifier.weight(1f)); Switch(on, { on = it; s.p.edit().putBoolean(k, it).apply() }) }
  }
}

@Composable
fun PrivacyTogglesSection(s: Store) {
  Section("PRIVACY और BEHAVIOUR") {
  listOf("card" to "Floating status card", "autosync" to "Live sync (password डालने के बाद)", "calls" to "Voice calls की अनुमति", "msgs" to "SMS/WhatsApp की अनुमति", "aicontrol" to "Gemini से phone control", "secure" to "Screenshot रोकें (app दोबारा खोलें)", "autolang" to "Auto language (Android 14+)", "bargein" to "बीच में टोकना (headphone बेहतर)", "save" to "Chat history save करें", "noise" to "Noise reduction (Android 13+)").forEach { (k, label) ->
    var on by remember { mutableStateOf(s.p.getBoolean(k, k in listOf("card", "save", "calls", "msgs", "aicontrol"))) }
    Row { Text(label, Modifier.weight(1f)); Switch(on, { on = it; s.p.edit().putBoolean(k, it).apply() }) }
  }
  }
}

@Composable
fun SpeedArrowSection(s: Store) {
  Section("SPEED और ARROW POSITION") {
  var rate by remember { mutableFloatStateOf(s.p.getFloat("rate", 1f)) }
  Text("बोलने की speed")
  Slider(rate, { rate = it; s.p.edit().putFloat("rate", it).apply() }, valueRange = 0.5f..1.8f)
  var cx by remember { mutableFloatStateOf(0.5f) }
  var cy by remember { mutableFloatStateOf(0.5f) }
  Text("Arrow position (बाएँ-दाएँ, ऊपर-नीचे)")
  Slider(cx, { cx = it; Ctl.me?.place(cx, cy) })
  Slider(cy, { cy = it; Ctl.me?.place(cx, cy) })
  }
}

@Composable
fun ResetSettingsButton(s: Store, theme: (String) -> Unit) {
  val ctx = LocalContext.current
  OutlinedButton({ val e = s.p.edit(); listOf("model", "lang", "theme", "size", "cursor", "pitchMAYA", "pitchJARVIS", "backend", "token", "rate", "autosync", "autolang", "bargein", "save", "noise").forEach { e.remove(it) }; e.apply(); theme("system"); Ctl.me?.show(); (ctx as Activity).recreate() }) { Text("Reset settings") }
}

@Composable
fun Extras(s: Store, theme: (String) -> Unit, reload: () -> Unit) {
  ThemeNotifSection(s, theme)
  VoicePickSection(s)
  AccountSyncSection(s, reload)
  PrivacyTogglesSection(s)
  SpeedArrowSection(s)
  ResetSettingsButton(s, theme)
}

@Composable
fun Indicator() {
  val who = Voice.now.value
  if (who.isNotEmpty()) {
    val a by rememberInfiniteTransition(label = "v").animateFloat(0.7f, 1.2f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(64.dp).scale(a).background(if (who == "MAYA") Color(0xFFE91E63) else Color(0xFF00BCD4), CircleShape))
    Text("$who active")
  }
}

@Composable
fun ChatList(s: Store, reload: () -> Unit) {
  val ctx = LocalContext.current
  var tick by remember { mutableIntStateOf(0) }
  var name by remember { mutableStateOf("") }
  Text("Chats", style = MaterialTheme.typography.titleLarge)
  OutlinedTextField(name, { name = it }, label = { Text("Rename के लिए नया नाम") })
  val ids = remember(tick) { s.readableDatabase.rawQuery("SELECT DISTINCT chat FROM m", null).use { val l = mutableSetOf(s.chat); while (it.moveToNext()) l.add(it.getInt(0)); l.sorted() } }
  TextButton({ s.chat = (ids.maxOrNull() ?: 0) + 1; tick++; reload() }) { Text("+ नई chat") }
  ids.forEach { id -> key(id, tick) { Column { Row {
    TextButton({ s.chat = id; tick++; reload() }) { Text((if (id == s.chat) "● " else "") + s.p.getString("title$id", "Chat $id")) }
    }
    Row {
    TextButton({ s.p.edit().putString("title$id", name).apply(); tick++ }, enabled = name.isNotBlank()) { Text("Rename") }
    TextButton({
      val text = s.readableDatabase.rawQuery("SELECT role,t FROM m WHERE chat=$id ORDER BY id", null).use { val b = StringBuilder(); while (it.moveToNext()) b.appendLine(it.getString(0) + ": " + s.dec(it.getString(1))); b.toString() }
      ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Export"))
    }) { Text("Export") }
    TextButton({ s.writableDatabase.delete("m", "chat=$id", null); s.p.edit().remove("title$id").apply(); tick++; reload() }) { Text("Delete") }
  } } } }
}

@Composable
fun ChatBox(s: Store, reload: () -> Unit) {
  val ctx = LocalContext.current.applicationContext
  var text by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  var last by remember { mutableStateOf("") }
  var bolna by remember { mutableStateOf(s.p.getBoolean("chatvoice", true)) }
  LaunchedEffect(Unit) { Speaker.init(ctx) }
  Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
  OutlinedTextField(text, { text = it }, Modifier.weight(1f), label = { Text("Type a message...") },
    shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
  Button({
    val q = text.trim(); text = ""; busy = true; last = "🤔 Soch rahi hoon Boss..."
    Voice.phase.value = "Thinking"; Voice.status.value = "Suna: $q\n🤔 Soch rahi hoon..."
    if (q.startsWith("maya", true) || q.startsWith("माया")) Voice.persona.value = "MAYA"
    if (q.startsWith("jarvis", true) || q.startsWith("जार्विस")) Voice.persona.value = "JARVIS"
    thread {
      val r = try { Brain.handle(ctx, s, Voice.persona.value, q) }
        catch (e: Exception) { "Boss, reply me error aaya: ${e.message ?: e.javaClass.simpleName}" }
      try { Cloud.auto(s) } catch (e: Exception) {}
      android.os.Handler(ctx.mainLooper).post {
        busy = false; last = r; reload()
        Voice.lastReply.value = r
        // Chat ka reply awaaz me bhi bolo (band karna ho to neeche wala switch)
        if (s.p.getBoolean("chatvoice", true)) Speaker.speak(ctx, r, Voice.persona.value)
      }
    }
    reload()
  }, enabled = !busy && text.isNotBlank(),
    shape = androidx.compose.foundation.shape.CircleShape) { Text(if (busy) "…" else "➤") }
  }
  Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
    Text("🔊 Chat reply awaaz me", Modifier.weight(1f))
    Switch(bolna, { bolna = it; s.p.edit().putBoolean("chatvoice", it).apply(); if (!it) Speaker.stop() })
  }
  if (last.isNotBlank()) {
    Text(last, Modifier.fillMaxWidth().padding(top = 6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton({
        Voice.lastReply.value = last
        Speaker.speak(ctx, last, Voice.persona.value)
      }) { Text("🔊 Phir suno") }
      OutlinedButton({ Speaker.stop() }) { Text("⏹️ Ruko") }
    }
    Text(Speaker.state.value)
  }
}
