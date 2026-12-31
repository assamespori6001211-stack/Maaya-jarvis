package com.mayajarvis
import android.content.*
import android.database.sqlite.*
import android.security.keystore.*
import android.util.Base64
import org.json.*
import java.net.*
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

private val cache = java.util.concurrent.ConcurrentHashMap<String, String>()

class Store(c: Context) : SQLiteOpenHelper(c, "chat.db", null, 3) {
  val p: SharedPreferences = c.getSharedPreferences("s", 0)
  override fun onCreate(d: SQLiteDatabase) = d.execSQL("CREATE TABLE m(id INTEGER PRIMARY KEY, role TEXT, t TEXT, chat INTEGER DEFAULT 1, ts INTEGER DEFAULT 0)")
  override fun onUpgrade(d: SQLiteDatabase, a: Int, b: Int) {
    if (a < 2) d.execSQL("ALTER TABLE m ADD COLUMN chat INTEGER DEFAULT 1")
    if (a < 3) d.execSQL("ALTER TABLE m ADD COLUMN ts INTEGER DEFAULT 0")
  }
  var chat: Int
    get() = p.getInt("chat", 1)
    set(v) { p.edit().putInt("chat", v).apply() }
  fun add(role: String, t: String) { writableDatabase.insert("m", null, ContentValues().apply { put("role", role); put("t", enc(t)); put("chat", chat); put("ts", System.currentTimeMillis()) }) }
  fun list(q: String = "", n: Int = 200): List<Pair<String, String>> =
    readableDatabase.rawQuery("SELECT role,t FROM m ${if (q.isEmpty()) "WHERE chat=$chat" else ""} ORDER BY id", null).use {
      val l = mutableListOf<Pair<String, String>>(); while (it.moveToNext()) l.add(it.getString(0) to dec(it.getString(1)))
      l.filter { m -> m.second.contains(q, true) }.takeLast(n)
    }
  fun timed(q: String = ""): List<Triple<String, String, Long>> =
    readableDatabase.rawQuery("SELECT role,t,ts FROM m ORDER BY id DESC", null).use {
      val l = mutableListOf<Triple<String, String, Long>>()
      while (it.moveToNext()) l.add(Triple(it.getString(0), dec(it.getString(1)), it.getLong(2)))
      l.filter { m -> m.second.contains(q, true) }.take(200)
    }
  fun clear() { writableDatabase.delete("m", null, null) }
  private fun key(): SecretKey {
    val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (ks.getKey("k", null) as SecretKey?)?.let { return it }
    return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
      init(KeyGenParameterSpec.Builder("k", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
    }.generateKey()
  }
  fun enc(t: String): String {
    val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(1, key()) }
    return Base64.encodeToString(c.iv + c.doFinal(t.toByteArray()), Base64.NO_WRAP)
  }
  fun dec(x: String): String = cache.getOrPut(x) {
    try {
      val b = Base64.decode(x, 0)
      val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(2, key(), GCMParameterSpec(128, b, 0, 12)) }
      String(c.doFinal(b, 12, b.size - 12))
    } catch (e: Exception) { x }
  }
  var keys: List<String>
    get() = try {
      p.getString("keys", null)?.let { s ->
        val b = Base64.decode(s, 0)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(2, key(), GCMParameterSpec(128, b, 0, 12)) }
        String(c.doFinal(b, 12, b.size - 12)).split("\n").filter { it.isNotBlank() }
      } ?: emptyList()
    } catch (e: Exception) { emptyList() }
    set(v) {
      val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(1, key()) }
      p.edit().putString("keys", Base64.encodeToString(c.iv + c.doFinal(v.joinToString("\n").toByteArray()), 0)).apply()
    }
  var model: String
    get() = p.getString("model", "gemini-flash-latest")!!
    set(v) { p.edit().putString("model", v).apply() }
}

object Gemini {
  private const val BASE = "https://generativelanguage.googleapis.com/v1beta/"
  private fun http(path: String, key: String, body: String? = null): Pair<Int, String> {
    val c = URL(BASE + path).openConnection() as HttpURLConnection
    c.setRequestProperty("x-goog-api-key", key); c.connectTimeout = 15000; c.readTimeout = 30000
    if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
    val code = c.responseCode
    return code to ((if (code < 300) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: "")
  }
  fun models(s: Store): List<String> = try {
    val a = JSONObject(http("models?pageSize=100", s.keys.first()).second).getJSONArray("models")
    (0 until a.length()).map { a.getJSONObject(it) }.filter { it.toString().contains("generateContent") }
      .map { it.getString("name").removePrefix("models/") }
  } catch (e: Exception) { emptyList() }
  fun ask(s: Store, who: String, q: String): String {
    val old = q.split(" ").filter { it.length > 3 }.flatMap { s.list(it, 30).distinct() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(15).map { it.key }.joinToString("\n") { "${it.first}: ${it.second}" }.take(3000)
    val sys = (if (who == "MAYA") "Tum MAYA ho, Boss ki dost jaisi smart assistant." else "Tum JARVIS ho, Boss ka dost jaisa smart assistant.") +
      (when (val rl = s.p.getString("replylang", "auto").let { if (it == "auto") s.p.getString("detectedlang", "auto") else it }) { "hinglish" -> " Reply hamesha Roman Hinglish me do."; "hindi" -> " Reply hamesha Hindi me do."; "english" -> " Reply hamesha English me do."; "bhojpuri" -> " Reply hamesha Bhojpuri me do."; "thethi" -> " Reply hamesha Thethi me do."; "maithili" -> " Reply hamesha Maithili me do."; "assamese" -> " Reply hamesha Assamese me do."; else -> "" }) +
      " Boss se waise hi baat karo jaise Sunny karta hai: short Roman Hindi/Hinglish, Boss bolkar, dost jaisa, seedha kaam ki baat, lamba lecture bilkul nahi. Pehle asli baat, phir jarurat ho to ek chhota next step. Zyada tar jawab 1-3 chhoti line. List tabhi jab kai cheezein batani hon. Boss jis bhasha me bole usi me jawab do (Hindi, Hinglish, English, Bhojpuri, Maithili, Assamese). Paisa kharch, delete ya bahar message jaisi baat ho to pehle saaf batao. Galti ho to seedha maan lo. Plain text, emoji kam. If the user asks for a phone action, reply with only up to 3 lines, each CMD: <command>, where command is one of: open <app>, click <#number or label>, search <text>, type <text>, back, home, recents, notifications, scroll up, scroll down, swipe left, swipe right, long press, enter, call <name>, sms <name> bolo <text>, whatsapp <name> bolo <text>. Screen list me #number wale button/box hain; tap ke liye click #number hi use karo taaki sahi jagah tap ho. Ek baar me sirf agla pakka step do, screen badalne ke baad tumse phir pucha jayega. Otherwise never claim you did anything on the phone. Related past chat:\n$old"
    fun part(t: String) = JSONArray().put(JSONObject().put("text", t))
    val turns = JSONArray()
    val hist = s.list(n = 12).toMutableList()
    // Brain.handle user ki baat pehle save karta hai, dobara mat jodo
    if (hist.lastOrNull()?.let { it.first == "user" && it.second == q } != true) hist.add("user" to q)
    var lastRole = ""
    for ((role, text) in hist) {
      val r = if (role == "user") "user" else "model"
      if (text.isBlank()) continue
      if (turns.length() == 0 && r == "model") continue // pehli baat user ki honi chahiye, warna Gemini 400 deta hai
      if (r == lastRole) { // lagatar ek hi role = Gemini 400, pichhli me jod do
        val prev = turns.getJSONObject(turns.length() - 1).getJSONArray("parts").getJSONObject(0)
        prev.put("text", prev.getString("text") + "\n" + text)
      } else {
        turns.put(JSONObject().put("role", r).put("parts", part(text))); lastRole = r
      }
    }
    val body = JSONObject().put("systemInstruction", JSONObject().put("parts", part(sys))).put("contents", turns).toString()
    if (s.keys.isEmpty() && !s.p.getString("backend", "")!!.startsWith("https://"))
      return "Boss, reply ke liye Gemini API key chahiye. Neeche Settings tab kholo, GEMINI API KEYS me apni key paste karke Add key dabao, phir phir se bolo. Key phone me hi save hogi."
    var err = "Settings me API key jodo"
    val back = s.p.getString("backend", "")!!
    if (back.startsWith("https://")) return try {
      val c = URL("$back/ask").openConnection() as HttpURLConnection
      c.doOutput = true; c.setRequestProperty("x-app-token", s.p.getString("token", "")); c.setRequestProperty("Content-Type", "application/json")
      c.outputStream.use { it.write(JSONObject().put("model", s.model).put("body", JSONObject(body)).toString().toByteArray()) }
      JSONObject(c.inputStream.bufferedReader().readText()).getString("text")
    } catch (e: Exception) { "Backend error" }
    for (k in s.keys) try {
      val (code, r) = http("models/${s.model}:generateContent", k, body)
      if (code == 200) {
        val cand = JSONObject(r).optJSONArray("candidates")
        if (cand == null || cand.length() == 0) return "Boss, Gemini ne khaali reply diya. Dusre shabdon me phir bolo."
        val a = cand.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
          ?: return "Boss, Gemini reply adhoora aaya. Phir se bolo."
        val out = (0 until a.length()).joinToString("") { a.getJSONObject(it).optString("text") }
        s.p.edit().putString("lastGemini", "OK " + java.text.SimpleDateFormat("dd MMM hh:mm a").format(java.util.Date())).apply()
        return out.ifBlank { "Boss, Gemini ne khaali reply diya. Phir se bolo." }
      }
      val detail = try { JSONObject(r).optJSONObject("error")?.optString("message")?.take(160) ?: "" } catch (e: Exception) { "" }
      err = when {
        code == 429 -> "Boss, Gemini ki free limit abhi poori ho gayi hai. Thodi der baad phir bolo, ya dusri key dalo."
        code == 401 || code == 403 || (code == 400 && ("API key" in detail || "API_KEY" in r)) ->
          "Boss, API key galat hai (error $code), isliye reply nahi aaya. aistudio.google.com/apikey par nayi free key banao, Settings > GEMINI API KEYS me purani Delete karke nayi paste karo. $detail"
        code == 404 -> "Boss, ye model nahi mila (error 404). Settings > AI Model Selection me dusra model chuno. $detail"
        code == 400 -> "Boss, Gemini ne baat samjhi nahi (error 400). Dusre shabdon me phir bolo. $detail"
        else -> "Boss, Gemini error $code aaya, reply nahi mila. $detail"
      }
    } catch (e: Exception) { err = "Boss, network error aaya (${e.javaClass.simpleName}). Internet check karke phir bolo." }
    s.p.edit().putString("lastGemini", err.take(160)).apply()
    return err
  }
}

object Brain {
  /** Roman Hindi voice command ko Ctl/Phone ke command me badlo */
  fun normalize(raw: String): String {
    var c = raw.lowercase().trim().trim('.', '!', '?')
    c = c.replace(Regex("^(maya|jarvis)[ ,]+"), "")
    val map = listOf(
      Regex("^(.+?) (kholo|khol do|open karo|chalao)$") to "open $1",
      Regex("^(.+?) search karo$") to "search $1",
      Regex("^search karo (.+)$") to "search $1",
      Regex("^(neeche|niche) scroll karo$") to "scroll down",
      Regex("^(upar|oopar) scroll karo$") to "scroll up",
      Regex("^back (jao|karo)$") to "back",
      Regex("^home (jao|karo)$") to "home",
      Regex("^recent (apps )?(kholo|dikhao)$") to "recents",
      Regex("^(.+?) (par )?tap karo$") to "click $1",
      Regex("^(.+?) click karo$") to "click $1",
      Regex("^likho (.+)$") to "type $1",
      Regex("^(.+?) likho$") to "type $1",
      Regex("^screen (band|off) karo$") to "screen off",
      Regex("^screenshot (lo|le lo)$") to "screenshot",
      Regex("^autoclick (chalu|start) karo$") to "autoclick start",
      Regex("^autoclick (band|stop) karo$") to "autoclick band"
    )
    for ((r, rep) in map) if (r.matches(c)) return r.replace(c, rep)
    return c
  }
  /** Bina AI aur bina Accessibility ke chalne wale basic command. null = ye basic command nahi hai */
  fun basic(ctx: Context, cmd: String): String? {
    val app = when {
      cmd.startsWith("open ") -> cmd.removePrefix("open ").trim()
      cmd.endsWith(" kholo") -> cmd.removeSuffix(" kholo").trim()
      else -> null
    }
    if (app != null) return Phone.openApp(ctx, app)
    val phoneCmds = listOf("back", "home", "recents", "scroll up", "scroll down", "screenshot", "screen off", "power menu", "autoclick start", "autoclick band", "tap", "long press", "double tap")
    if (cmd in phoneCmds || cmd.startsWith("click ") || cmd.startsWith("search ") || cmd.startsWith("type "))
      return "Boss, iske liye Accessibility chaloo karna hoga: Settings > Privacy & Security > Accessibility. Bina uske main dusre app me tap nahi kar sakti."
    return null
  }
  /** blocking: call from a background thread */
  fun handle(ctx: Context, s: Store, who: String, c: String): String {
    s.add("user", c) // pehle dikhe, jawab aane tak Boss ko lage baat gayi hai
    fun local(x: String): String? {
      var r: String? = null; val done = java.util.concurrent.CountDownLatch(1)
      android.os.Handler(ctx.mainLooper).post { try { r = Phone.run(ctx, x) ?: Ctl.me?.run(x) } finally { done.countDown() } }
      done.await(10, java.util.concurrent.TimeUnit.SECONDS); return r
    }
    fun screen(): String {
      var t = ""; val done = java.util.concurrent.CountDownLatch(1)
      android.os.Handler(ctx.mainLooper).post { try { t = Ctl.me?.screenText() ?: "" } finally { done.countDown() } }
      done.await(5, java.util.concurrent.TimeUnit.SECONDS); return t
    }
    // Tap ke baad screen rukne do: do baar same screen dikhe tabhi agla step socho.
    fun settledScreen(): String {
      var prev = screen()
      repeat(3) { Thread.sleep(800); val now = screen(); if (now == prev) return now; prev = now }
      return prev
    }
    val cmd = normalize(c)
    // Reel jaisa: AI pehle screen padhe, phir khud tap/type kare.
    val scr = screen()
    val askQ = if (scr.isBlank()) c else "$c\n[Abhi screen par dikh raha hai: $scr]\nPhone ka kaam ho to screen dekh kar sahi button/box chun kar CMD do."
    var a = try { local(cmd) ?: basic(ctx, cmd) ?: Gemini.ask(s, who, askQ) }
      catch (e: Exception) { "Boss, reply me error aaya: ${e.message ?: e.javaClass.simpleName}" }
    if (a.trim().startsWith("CMD:")) a = if (!s.p.getBoolean("aicontrol", true)) "Gemini phone control Settings में बंद है" else {
      val ok = Regex("^(back|home|recents|notifications|scroll up|scroll down|swipe left|swipe right|long press|enter|(open|click|search|type|call|sms|whatsapp) .+)$")
      var result = "यह काम नहीं हो पाया। Accessibility जाँचें"
      var plan = a
      val log = mutableListOf<String>()
      // Agent loop: step karo, screen rukne do, nayi screen padho, result yaad rakh kar agla step khud socho.
      for (round in 0..5) {
        var stop = false
        for ((i, line) in plan.trim().lines().filter { it.trim().startsWith("CMD:") }.take(2).withIndex()) {
          val rawStep = line.trim().removePrefix("CMD:").trim()
          // Sirf command word chhota karo; type/search ka text jaisa hai waisa rahe.
          val step = rawStep.substringBefore(" ").lowercase() + rawStep.substringAfter(" ", "").let { if (it.isEmpty()) "" else " $it" }
          if (!ok.matches(step.lowercase())) { stop = true; break }
          if (i > 0 || round > 0) Thread.sleep(1500)
          result = local(step) ?: run { stop = true; result }
          log.add("$step -> $result")
          if (stop || result.endsWith("?") || result.endsWith("हाँ या नहीं")) { stop = true; break }
        }
        if (stop || round == 5) break
        val now = settledScreen()
        if (now.isBlank()) break
        plan = try { Gemini.ask(s, who, "Boss ka kaam: $c\nAb tak ke step aur result:\n${log.joinToString("\n")}\nAbhi screen par dikh raha hai: $now\nKaam pura ho gaya ho to sirf DONE likho. Bacha ho to agla ek step sirf CMD: line me do, #number se tap karo. Jo step fail hua use waisa hi dobara mat do; dusra button, scroll ya back try karo. Password/OTP/payment par ruk jao.") }
          catch (e: Exception) { "DONE" }
        if (!plan.trim().startsWith("CMD:")) break
      }
      result
    }
    s.add(who, a); Voice.lastReply.value = a; Voice.status.value = a; return a
  }
}
