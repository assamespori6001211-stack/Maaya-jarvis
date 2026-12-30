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

class Store(c: Context) : SQLiteOpenHelper(c, "chat.db", null, 2) {
  val p: SharedPreferences = c.getSharedPreferences("s", 0)
  override fun onCreate(d: SQLiteDatabase) = d.execSQL("CREATE TABLE m(id INTEGER PRIMARY KEY, role TEXT, t TEXT, chat INTEGER DEFAULT 1)")
  override fun onUpgrade(d: SQLiteDatabase, a: Int, b: Int) { d.execSQL("ALTER TABLE m ADD COLUMN chat INTEGER DEFAULT 1") }
  var chat: Int
    get() = p.getInt("chat", 1)
    set(v) { p.edit().putInt("chat", v).apply() }
  fun add(role: String, t: String) { if (!p.getBoolean("save", true)) return; writableDatabase.insert("m", null, ContentValues().apply { put("role", role); put("t", enc(t)); put("chat", chat) }) }
  fun list(q: String = "", n: Int = 200): List<Pair<String, String>> =
    readableDatabase.rawQuery("SELECT role,t FROM m ${if (q.isEmpty()) "WHERE chat=$chat" else ""} ORDER BY id", null).use {
      val l = mutableListOf<Pair<String, String>>(); while (it.moveToNext()) l.add(it.getString(0) to dec(it.getString(1)))
      l.filter { m -> m.second.contains(q, true) }.takeLast(n)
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
    val sys = (if (who == "MAYA") "You are MAYA, a friendly, natural female assistant." else "You are JARVIS, a smart, professional male assistant.") +
      " Reply briefly in the user's language or mix (Hindi, English, Hinglish, Bhojpuri, Thethi, Maithili, Assamese). Plain text. If the user asks for a phone action, reply with only up to 3 lines, each CMD: <command>, where command is one of: open <app>, click <label>, search <text>, type <text>, back, home, scroll up, scroll down, call <name>, sms <name> bolo <text>, whatsapp <name> bolo <text>. Otherwise never claim you did anything on the phone. Related past chat:\n$old"
    fun part(t: String) = JSONArray().put(JSONObject().put("text", t))
    val turns = JSONArray()
    s.list(n = 12).forEach { turns.put(JSONObject().put("role", if (it.first == "user") "user" else "model").put("parts", part(it.second))) }
    turns.put(JSONObject().put("role", "user").put("parts", part(q)))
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
        return out.ifBlank { "Boss, Gemini ne khaali reply diya. Phir se bolo." }
      }
      val detail = try { JSONObject(r).optJSONObject("error")?.optString("message")?.take(160) ?: "" } catch (e: Exception) { "" }
      err = when (code) {
        429 -> "Boss, Gemini ki free limit abhi poori ho gayi hai. Thodi der baad phir bolo."
        400, 401, 403 -> "Boss, API key galat ya band lagti hai (error $code). Settings > GEMINI API KEYS me sahi key dalo. $detail"
        404 -> "Boss, ye model nahi mila (error 404). Settings > MODEL me list laakar dusra model chuno. $detail"
        else -> "Boss, Gemini error $code aaya. $detail"
      }
    } catch (e: Exception) { err = "Boss, network error aaya (${e.javaClass.simpleName}). Internet check karke phir bolo." }
    return err
  }
}

object Brain {
  /** blocking: call from a background thread */
  fun handle(ctx: Context, s: Store, who: String, c: String): String {
    fun local(x: String): String? {
      var r: String? = null; val done = java.util.concurrent.CountDownLatch(1)
      android.os.Handler(ctx.mainLooper).post { try { r = Phone.run(ctx, x) ?: Ctl.me?.run(x) } finally { done.countDown() } }
      done.await(10, java.util.concurrent.TimeUnit.SECONDS); return r
    }
    var a = try { local(c.lowercase().trim()) ?: Gemini.ask(s, who, c) }
      catch (e: Exception) { "Boss, reply me error aaya: ${e.message ?: e.javaClass.simpleName}" }
    if (a.trim().startsWith("CMD:")) a = if (!s.p.getBoolean("aicontrol", true)) "Gemini phone control Settings में बंद है" else {
      val ok = Regex("^(back|home|scroll up|scroll down|(open|click|search|type|call|sms|whatsapp) .+)$")
      var result = "यह काम नहीं हो पाया। Accessibility जाँचें"
      for ((i, line) in a.trim().lines().filter { it.trim().startsWith("CMD:") }.take(3).withIndex()) {
        val cmd = line.trim().removePrefix("CMD:").trim().lowercase()
        if (!ok.matches(cmd)) break
        if (i > 0) Thread.sleep(2000)
        result = local(cmd) ?: break
        if (result.endsWith("?") || result.endsWith("हाँ या नहीं")) break
      }
      result
    }
    s.add("user", c); s.add(who, a); return a
  }
}
