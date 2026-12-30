package com.mayajarvis

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice as TtsVoice
import java.util.Locale

/**
 * Ek hi bolne wala (TTS) system poori app ke liye — live voice, chat reply
 * aur Settings test, teeno yahi use karte hain.
 *
 * Pehle chat reply bolta hi nahi tha, aur live me bolte time mic phir chalu
 * hokar awaaz daba deta tha (vivo par khaas). Ab:
 * - Google TTS engine ho to wahi, warna phone ka default engine.
 * - Engine taiyaar hone se pehle bola gaya jawab queue me rukta hai, gayab nahi hota.
 * - Media stream + poora volume, media volume band ho to khud badha deta hai.
 * - Hindi / Hinglish / English ke hisaab se bhasha, na mile to dusri bhasha try.
 * - MAYA unchi (female jaisi) pitch, JARVIS neechi (male jaisi) pitch,
 *   phone par do awaazein hon to dono ko alag awaaz bhi milti hai.
 * - Engine hi na ho to saaf message + Google TTS lagane ka rasta.
 */
object Speaker {
  /** UI ke liye haal: taiyaar hai, bol raha hai, ya dikkat kya hai */
  val state = androidx.compose.runtime.mutableStateOf("Awaaz engine chalu ho raha hai...")
  val ready = androidx.compose.runtime.mutableStateOf(false)

  private val h = Handler(Looper.getMainLooper())
  private var app: Context? = null
  private var tts: TextToSpeech? = null
  private var triedGoogle = false
  private var pending: Triple<String, String, (() -> Unit)?>? = null
  private var counter = 0
  private var lastId = ""
  private var onDone: (() -> Unit)? = null
  private var retried = false
  private var focus: AudioFocusRequest? = null

  fun init(c: Context) {
    app = c.applicationContext
    if (tts != null) return
    val google = try {
      c.packageManager.getPackageInfo("com.google.android.tts", 0); true
    } catch (e: Exception) { false }
    triedGoogle = google
    tts = if (google) TextToSpeech(app, { st -> onInit(st) }, "com.google.android.tts")
          else TextToSpeech(app) { st -> onInit(st) }
  }

  private fun onInit(st: Int) {
    if (st == TextToSpeech.SUCCESS) {
      val t = tts ?: return
      t.setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
          .build())
      t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
        override fun onStart(id: String?) { state.value = "🔊 Bol raha hai..." }
        override fun onDone(id: String?) { if (id == lastId) finish() }
        @Deprecated("") override fun onError(id: String?) { if (id == lastId) failed() }
        override fun onError(id: String?, code: Int) { if (id == lastId) failed() }
      })
      ready.value = true
      state.value = "Awaaz taiyaar hai" + if (triedGoogle) " (Google TTS)" else ""
      val p = pending; pending = null
      if (p != null) speakNow(p.first, p.second, p.third)
    } else if (triedGoogle) {
      // Google engine mana kare to phone ka default engine try karo
      triedGoogle = false
      try { tts?.shutdown() } catch (e: Exception) {}
      tts = TextToSpeech(app) { s2 -> onInit(s2) }
    } else {
      ready.value = false
      state.value = "Awaaz engine nahi mila. Settings > Voices me Google TTS lagao, tab tak reply screen par dikhega."
      val p = pending; pending = null
      p?.third?.let { h.post(it) }
    }
  }

  /** Bolna band karo (barge-in / hush / live band) */
  fun stop() {
    pending = null; onDone = null; lastId = ""
    try { tts?.stop() } catch (e: Exception) {}
    abandonFocus()
  }

  fun isSpeaking() = try { tts?.isSpeaking == true } catch (e: Exception) { false }

  /**
   * Jawab awaaz me bolo. Engine taiyaar na ho to queue me rakho.
   * [after] bolna khatm (ya fail) hone par chalega, taaki live sunna phir chalu ho.
   */
  fun speak(c: Context, text: String, who: String, after: (() -> Unit)? = null) {
    init(c)
    val clean = cleanForSpeech(text)
    if (clean.isBlank()) { after?.let { h.post(it) }; return }
    if (!ready.value) {
      if (tts == null) { state.value = "Awaaz engine nahi mila. Settings > Voices me Google TTS lagao."; after?.let { h.post(it) }; return }
      pending = Triple(clean, who, after)
      state.value = "Awaaz engine taiyaar ho raha hai, jawab bolungi..."
      // Engine atak jaye to live na ruke
      h.postDelayed({
        if (pending != null && !ready.value) {
          val p = pending; pending = null
          state.value = "Awaaz engine chalu nahi hua. Settings > Voices me Google TTS check karo, reply screen par hai."
          p?.third?.let { it() }
        }
      }, 8000)
      return
    }
    speakNow(clean, who, after)
  }

  private fun speakNow(text: String, who: String, after: (() -> Unit)?) {
    val t = tts ?: run { after?.let { h.post(it) }; return }
    val c = app ?: return
    onDone = after
    retried = false
    ensureAudible(c)
    pickLanguageAndVoice(t, text, who)
    val s = Store(c)
    t.setSpeechRate(s.p.getFloat("rate", 1f).coerceIn(0.5f, 1.8f))
    t.setPitch(s.p.getFloat("pitch$who", if (who == "MAYA") 1.25f else 0.75f).coerceIn(0.5f, 1.6f))
    // Lambe jawab ko tukdon me bolo, taaki beech me na ruke
    val parts = text.split(Regex("(?<=[.!?।])\\s+")).filter { it.isNotBlank() }
      .ifEmpty { listOf(text) }
    var ok = true
    parts.forEachIndexed { i, part ->
      val id = "mj${++counter}"
      if (i == parts.lastIndex) lastId = id
      val params = Bundle().apply {
        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
      }
      val r = t.speak(part, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, params, id)
      if (r != TextToSpeech.SUCCESS) ok = false
    }
    if (!ok) failed()
    else state.value = "🔊 ${if (who == "MAYA") "MAYA" else "JARVIS"} bol raha hai..."
  }

  private fun finish() {
    state.value = "Awaaz taiyaar hai"
    abandonFocus()
    val a = onDone; onDone = null
    a?.let { h.post(it) }
  }

  private fun failed() {
    if (!retried) {
      // Ek baar default bhasha/awaaz se phir try karo
      retried = true
      val t = tts
      if (t != null) {
        try { t.language = Locale.forLanguageTag("hi-IN") } catch (e: Exception) {
          try { t.language = Locale.US } catch (e2: Exception) {}
        }
        val id = "mj${++counter}"; lastId = id
        val params = Bundle().apply {
          putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
          putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }
        // Asli text lastReply me hai, wahi dobara bolo
        val text = cleanForSpeech(Voice.lastReply.value)
        if (text.isNotBlank() &&
            t.speak(text, TextToSpeech.QUEUE_FLUSH, params, id) == TextToSpeech.SUCCESS) return
      }
    }
    state.value = "Awaaz nahi nikli. Media volume badhao, ya Settings > Voices me Google TTS lagao. Reply screen par hai."
    abandonFocus()
    val a = onDone; onDone = null
    a?.let { h.post(it) }
  }

  /** Media volume band ho to sunai nahi dega — khud aadha kar do */
  private fun ensureAudible(c: Context) {
    try {
      val am = c.getSystemService(AudioManager::class.java)
      if (am.mode != AudioManager.MODE_NORMAL && am.mode != AudioManager.MODE_IN_COMMUNICATION)
        am.mode = AudioManager.MODE_NORMAL
      val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
      if (am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 && max > 0)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, maxOf(1, max / 2), 0)
      if (Build.VERSION.SDK_INT >= 26) {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
          .setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
          .build()
        focus = req
        am.requestAudioFocus(req)
      }
    } catch (e: Exception) {}
  }

  private fun abandonFocus() {
    try {
      if (Build.VERSION.SDK_INT >= 26) focus?.let {
        app?.getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(it)
      }
    } catch (e: Exception) {}
    focus = null
  }

  private val hinglishWords = setOf("boss", "hai", "hain", "nahi", "karo", "kar", "raha", "rahi",
    "hoon", "aap", "tum", "mein", "mera", "meri", "kya", "theek", "chalo", "bolo", "sun",
    "abhi", "phir", "bhi", "aur", "ye", "wo", "kuch", "hoga", "milega", "chahiye",
    "haan", "suno", "batao", "sunao", "samajh", "gaya", "gayi", "hua", "hui", "diya",
    "liya", "karna", "hona", "wala", "wali", "liye", "se", "ko", "ka", "ki", "ke",
    "par", "mat", "ruk", "ruko", "dekho", "kholo", "band", "chalu", "aaj", "kal")

  private fun pickLanguageAndVoice(t: TextToSpeech, text: String, who: String) {
    val devanagari = text.any { it in 'ऀ'..'ॿ' }
    val assamese = text.any { it in 'ঀ'..'৿' }
    val words = text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
    val hinglish = words.count { it in hinglishWords } >= 1
    // Settings > Language me reply bhasha chuni ho to wahi awaaz pehle try karo;
    // Roman Hinglish/Bhojpuri/Thethi/Maithili Hindi awaaz me sabse saaf bolti hai
    val replyLang = app?.let {
      val p = Store(it).p
      val r = p.getString("replylang", "auto") ?: "auto"
      if (r == "auto") p.getString("detectedlang", "auto") ?: "auto" else r
    } ?: "auto"
    // Sabhi bhasha voice me: us bhasha ki awaaz pehle, na mile to sabse paas wali
    val tries = when {
      assamese || replyLang == "assamese" -> listOf("as-IN", "bn-IN", "hi-IN", "en-IN", "en-US")
      replyLang == "bhojpuri" -> listOf("bho-IN", "hi-IN", "hi", "en-IN", "en-US")
      replyLang == "maithili" -> listOf("mai-IN", "hi-IN", "hi", "en-IN", "en-US")
      devanagari || hinglish || replyLang in listOf("hinglish", "hindi", "thethi") ->
        listOf("hi-IN", "hi", "en-IN", "en-US")
      else -> listOf("en-IN", "en-US", "hi-IN")
    }
    var chosen: Locale? = null
    for (tag in tries) {
      val loc = Locale.forLanguageTag(tag)
      val r = try { t.isLanguageAvailable(loc) } catch (e: Exception) { TextToSpeech.LANG_NOT_SUPPORTED }
      if (r >= TextToSpeech.LANG_AVAILABLE) { chosen = loc; break }
    }
    if (chosen == null) {
      state.value = "Is phone me Hindi/English awaaz nahi hai. Settings > Voices me Google TTS lagao."
      return
    }
    try { t.language = chosen } catch (e: Exception) {}
    // Awaaz chuno: Boss ki chuni hui pehle, warna MAYA/JARVIS ko alag awaaz
    val c = app ?: return
    val saved = Store(c).p.getString("voice$who", "") ?: ""
    val voices = try {
      t.voices?.filter { it.locale.language == chosen.language }?.sortedBy { it.name } ?: emptyList()
    } catch (e: Exception) { emptyList() }
    if (voices.isEmpty()) return
    val pick: TtsVoice? = voices.firstOrNull { it.name == saved }
      ?: voices.firstOrNull {
        val n = it.name.lowercase()
        if (who == "MAYA") "female" in n || "woman" in n else "male" in n && "female" !in n
      }
      ?: if (voices.size > 1) (if (who == "MAYA") voices.first() else voices.last()) else voices.first()
    try { if (pick != null) t.voice = pick } catch (e: Exception) {}
  }

  /** Emoji/markdown bolne me atak sakte hain — saaf karke bolo, screen par asli reply rahega */
  fun cleanForSpeech(text: String): String = text
    .replace(Regex("https?://\\S+"), "link")
    .replace(Regex("[*_#`>|]"), " ")
    .replace(Regex("[\\p{So}\\p{Cs}\\uFE0F\\u200D]"), " ")
    .replace(Regex("\\s+"), " ")
    .trim()

  /** Google TTS lagane ka Play Store rasta */
  fun installGoogleTts(c: Context) {
    try {
      c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.tts"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
      try {
        c.startActivity(Intent(Intent.ACTION_VIEW,
          Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.tts"))
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      } catch (e2: Exception) { state.value = "Play Store nahi khula. Play Store me \"Google Text-to-Speech\" search karo." }
    }
  }

  /** Phone ki TTS settings kholo (engine + bhasha download) */
  fun openTtsSettings(c: Context) {
    try {
      c.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
      try {
        c.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      } catch (e2: Exception) { state.value = "Settings nahi khuli. Phone Settings me \"Text-to-speech\" search karo." }
    }
  }
}
