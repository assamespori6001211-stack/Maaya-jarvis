package com.mayajarvis
import android.content.ContentValues
import org.json.*
import java.net.*

/** Firebase REST sync: सिर्फ़ एक तरफ़ बदलाव हो तो वही लागू, दोनों तरफ़ हो तो chats merge */
object Cloud {
  var pass = ""
  private val flags = listOf("cursor", "autosync", "autolang", "bargein", "save", "noise", "calls", "msgs", "aicontrol", "secure")
  private val floats = listOf("size", "rate", "pitchMAYA", "pitchJARVIS")
  private val texts = listOf("model", "lang", "theme", "persona", "cc")
  private fun http(url: String, body: String?, token: String? = null, patch: Boolean = false): JSONObject? {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 15000; c.readTimeout = 30000
    if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
    if (patch) c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
    if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
    if (c.responseCode == 404 && body == null) return null
    return JSONObject(c.inputStream.bufferedReader().readText())
  }
  private fun auth(s: Store, pw: String, action: String) = http("https://identitytoolkit.googleapis.com/v1/accounts:$action?key=${s.p.getString("fbKey", "")}",
    JSONObject().put("email", s.p.getString("email", "")).put("password", pw).put("returnSecureToken", true).toString())!!
  fun signUp(s: Store, pw: String): String = try { auth(s, pw, "signUp"); "Account बन गया" } catch (e: Exception) { "Account नहीं बना: settings जाँचें" }
  private fun rows(s: Store): List<String> = s.readableDatabase.rawQuery("SELECT chat,role,t FROM m ORDER BY id", null).use {
    val l = mutableListOf<String>(); while (it.moveToNext()) l.add(JSONArray().put(it.getInt(0)).put(it.getString(1)).put(s.dec(it.getString(2))).toString()); l
  }
  private fun settings(s: Store): Map<String, String> = s.p.all.filterKeys { it in flags || it in floats || it in texts || it.startsWith("title") }
    .mapValues { it.value.toString() }.toSortedMap()
  private fun apply(s: Store, rows: List<String>, set: Map<String, String>) {
    val db = s.writableDatabase
    db.beginTransaction()
    try {
      db.delete("m", null, null)
      rows.forEach { val r = JSONArray(it); db.insert("m", null, ContentValues().apply { put("chat", r.getInt(0)); put("role", r.getString(1)); put("t", s.enc(r.getString(2))) }) }
      db.setTransactionSuccessful()
    } finally { db.endTransaction() }
    val e = s.p.edit()
    set.forEach { (k, v) -> if (k in floats) e.putFloat(k, v.toFloat()) else if (k in flags) e.putBoolean(k, v.toBoolean()) else e.putString(k, v) }
    e.apply()
  }
  private fun merge(a: List<String>, b: List<String>): List<String> {
    val have = a.groupingBy { it }.eachCount().toMutableMap()
    return a + b.filter { val n = have[it] ?: 0; if (n > 0) have[it] = n - 1; n == 0 }
  }
  private fun hash(rows: List<String>, set: Map<String, String>) = (rows.joinToString() + set.toString()).hashCode().toString()

  /** mode: "live", "backup", "restore" */
  @Synchronized fun run(s: Store, pw: String, mode: String): String = try {
    val a = auth(s, pw, "signInWithPassword")
    val uid = a.getString("localId")
    val url = "https://firestore.googleapis.com/v1/projects/${s.p.getString("fbProject", "")}/databases/(default)/documents/users/$uid"
    val token = a.getString("idToken")
    val remote = http(url, null, token)?.getJSONObject("fields")?.getJSONObject("data")?.let { JSONObject(it.getString("stringValue")) }
    val rRows = remote?.getJSONArray("rows")?.let { j -> (0 until j.length()).map { j.getJSONArray(it).toString() } }
    val rSet = remote?.getJSONObject("set")?.let { j -> j.keys().asSequence().associateWith { j.getString(it) }.toSortedMap() }
    val lRows = rows(s); val lSet = settings(s)
    val last = s.p.getString("hash$uid", null)
    var up = false
    var outRows = lRows; var outSet = lSet
    if (mode == "restore") { if (rRows != null) { outRows = rRows; outSet = rSet!! } }
    else if (mode == "backup" || rRows == null) up = true
    else if (hash(rRows, rSet!!) != last) {
      if (last != null && hash(lRows, lSet) == last) { outRows = rRows; outSet = rSet }
      else { outRows = merge(lRows, rRows); outSet = (rSet + lSet).toSortedMap(); up = true }
    } else up = hash(lRows, lSet) != last
    if (outRows != lRows || outSet != lSet) apply(s, outRows, outSet)
    if (up) {
      val data = JSONObject().put("rows", JSONArray(outRows.map { JSONArray(it) })).put("set", JSONObject(outSet)).toString()
      require(data.toByteArray().size < 900000)
      http(url, JSONObject().put("fields", JSONObject().put("data", JSONObject().put("stringValue", data))).toString(), token, true)
    }
    s.p.edit().putString("hash$uid", hash(outRows, outSet)).apply()
    "Sync हो गया"
  } catch (e: Exception) { "Firebase error: settings, login, rules या history size जाँचें" }
  fun sync(s: Store, pw: String, restore: Boolean) = run(s, pw, if (restore) "restore" else "backup")
  fun auto(s: Store) { if (s.p.getBoolean("autosync", false) && pass.isNotEmpty()) run(s, pass, "live") }
}
