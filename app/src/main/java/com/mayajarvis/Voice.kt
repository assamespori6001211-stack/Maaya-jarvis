package com.mayajarvis
import android.app.*
import android.content.Intent
import android.os.*
import android.speech.*
import android.content.ComponentName
import android.content.pm.PackageManager
import kotlin.concurrent.thread

/**
 * Live voice chat: ek baar mic dabao, phir lagatar
 * Listening -> Thinking -> Speaking -> Listening chalta rahe.
 * Baar-baar mic dabana nahi padta. Bolte time Boss beech me bole
 * (barge-in) to Maya/Jarvis ruk kar nayi baat sunta hai.
 * Band karne ke liye app me "Band karo", notification me "बंद करें",
 * ya bolkar "live band karo".
 */
class Voice : Service() {
  companion object {
    val now = androidx.compose.runtime.mutableStateOf("")
    val persona = androidx.compose.runtime.mutableStateOf("JARVIS")
    val status = androidx.compose.runtime.mutableStateOf("Mic dabakar bolo, ya \"Maya\" / \"Jarvis\" bolo")
    val lastReply = androidx.compose.runtime.mutableStateOf("")
    /** Live voice chat chal raha hai ya nahi (UI + notification ke liye) */
    val live = androidx.compose.runtime.mutableStateOf(false)
    /** Listening / Thinking / Speaking / Paused / Error / Band hai */
    val phase = androidx.compose.runtime.mutableStateOf("Band hai")
    val heardText = androidx.compose.runtime.mutableStateOf("")
    val level = androidx.compose.runtime.mutableStateOf(0f)
  }
  private val h = Handler(Looper.getMainLooper())
  private lateinit var s: Store
  private var sr: SpeechRecognizer? = null
  private var who = "JARVIS"
  private var until = System.currentTimeMillis() + 60000
  private var paused = false
  private var alive = true
  private var liveMode = false
  private var speaking = false
  private var thinking = false
  private var errorStopped = false
  private var errorStreak = 0
  private var utterance = 0
  private var currentUtterance = ""
  private var lastSpoken = ""
  private var afterSpeak: (() -> Unit)? = null
  private var fgStarted = false
  private var recIndex = 0
  private var recTried = 0
  private var langIndex = 0
  private val again = Runnable { listen() }
  private var wake: PowerManager.WakeLock? = null

  override fun onBind(i: Intent?) = null

  private fun notification(): Notification {
    val stop = PendingIntent.getService(this, 0, Intent(this, Voice::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
    val hush = PendingIntent.getService(this, 3, Intent(this, Voice::class.java).setAction("hush"), PendingIntent.FLAG_IMMUTABLE)
    val open = PendingIntent.getActivity(this, 4, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val title = when (phase.value) {
      "Listening" -> "🔴 Live — MAYA + JARVIS sun rahe hain"
      "Thinking" -> "🤔 Live — soch rahi hoon..."
      "Speaking" -> "🔊 Live — bol rahi hoon"
      "Paused" -> "⏸️ Live — chup hai, \"resume\" bolo"
      "Error" -> "⚠️ Live voice me error"
      else -> "MAYA + JARVIS"
    }
    return Notification.Builder(this, "v")
      .setSmallIcon(android.R.drawable.ic_btn_speak_now)
      .setContentTitle(title)
      .setContentText(status.value.take(90))
      .setContentIntent(open)
      .setOngoing(true)
      .addAction(Notification.Action.Builder(null, "चुप", hush).build())
      .addAction(Notification.Action.Builder(null, "बंद करें", stop).build())
      .build()
  }

  private fun show(p: String, msg: String) {
    phase.value = p
    status.value = msg
    if (p != "Speaking") Ctl.me?.card("$p — ${msg.take(60)}")
    if (fgStarted) try {
      getSystemService(NotificationManager::class.java).notify(1, notification())
    } catch (e: Exception) {}
  }

  override fun onCreate() {
    s = Store(this)
    wake = getSystemService(PowerManager::class.java)
      .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mj:listen").apply { acquire() }
    who = s.p.getString("persona", "JARVIS")!!
    getSystemService(NotificationManager::class.java)
      .createNotificationChannel(NotificationChannel("v", "Live Voice", NotificationManager.IMPORTANCE_LOW))
    if (Build.VERSION.SDK_INT >= 29)
      startForeground(1, notification(), android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
    else startForeground(1, notification())
    fgStarted = true
    Speaker.init(this)
    h.post(again)
  }

  /** Jawab bolna khatm — live me apne aap dobara sunna shuru */
  private fun spokeDone() {
    speaking = false
    val after = afterSpeak
    afterSpeak = null
    if (!alive) return
    if (after != null) { after(); return }
    if (paused) { show("Paused", "⏸️ Chup hoon. \"Resume listening\" bolo to phir sunungi."); retry(600); return }
    if (liveMode) until = Long.MAX_VALUE
    else until = System.currentTimeMillis() + 20000
    show("Listening", if (liveMode) "🔴 Live — sun rahi hoon, bolo Boss" else "Sun rahi hoon... bolo Boss")
    retry(350)
  }

  override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
    when (i?.action) {
      "stop" -> { stopLive(); return START_NOT_STICKY }
      "hush" -> {
        Speaker.stop()
        speaking = false; afterSpeak = null; currentUtterance = ""
        if (liveMode) { show("Listening", "🔴 Live — sun rahi hoon, bolo Boss"); retry(400) }
        return if (liveMode) START_STICKY else START_NOT_STICKY
      }
    }
    // Boss ne live chalu kiya tha aur system ne service band kar di, to
    // dobara start par (intent khaali aata hai) live apne aap phir chalu ho.
    // Sirf Boss ke "band karo" par hi rukega, kuch bhi kare screen pe chalta rahe.
    val resume = i == null && s.p.getBoolean("liveon", false)
    if (resume || i?.getBooleanExtra("live", false) == true || i?.getBooleanExtra("talk", false) == true) {
      // Mic ek baar dabao = live voice chat chalta rahe, naam bolna jaruri nahi
      liveMode = true
      live.value = true
      s.p.edit().putBoolean("liveon", true).apply()
      paused = false
      errorStopped = false
      errorStreak = 0
      recIndex = 0; recTried = 0; langIndex = 0
      who = persona.value
      until = Long.MAX_VALUE
      Speaker.stop()
      speaking = false; currentUtterance = ""
      show("Listening", "🔴 Live — sun rahi hoon, bolo Boss")
      retry(300)
    }
    // START_STICKY: system service band kare to Android use phir chalu karega
    return if (liveMode) START_STICKY else START_NOT_STICKY
  }

  /** App recents se hataya jaye tab bhi live band na ho — 1 second me phir chalu */
  override fun onTaskRemoved(rootIntent: Intent?) {
    if (liveMode && s.p.getBoolean("liveon", false)) restartSoon()
    super.onTaskRemoved(rootIntent)
  }

  private fun restartSoon() {
    try {
      val pi = PendingIntent.getForegroundService(
        this, 9, Intent(this, Voice::class.java).putExtra("live", true),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
      val am = getSystemService(AlarmManager::class.java)
      val at = SystemClock.elapsedRealtime() + 1000
      if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
        am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
      else am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
    } catch (e: Exception) {}
  }

  private fun stopLive() {
    liveMode = false
    live.value = false
    s.p.edit().putBoolean("liveon", false).apply()
    phase.value = "Band hai"
    status.value = "Live voice band ho gaya. Mic dabakar phir chalu karo."
    Speaker.stop()
    stopSelf()
  }

  private var mic: android.media.AudioRecord? = null
  private var micIn: ParcelFileDescriptor? = null
  private fun stopMic() {
    try { mic?.stop() } catch (e: Exception) {}
    try { micIn?.close() } catch (e: Exception) {}
    mic = null; micIn = null
  }
  /** Android 13+: अपना mic audio, NoiseSuppressor के साथ, recognizer को देता है */
  private fun addNoiseFilter(req: Intent) {
    if (Build.VERSION.SDK_INT < 33 || !s.p.getBoolean("noise", false)) return
    try {
      val pcm = android.media.AudioFormat.ENCODING_PCM_16BIT
      val min = android.media.AudioRecord.getMinBufferSize(16000, android.media.AudioFormat.CHANNEL_IN_MONO, pcm)
      val rec = android.media.AudioRecord(android.media.MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000, android.media.AudioFormat.CHANNEL_IN_MONO, pcm, maxOf(min * 2, 8192))
      val ns = if (android.media.audiofx.NoiseSuppressor.isAvailable()) android.media.audiofx.NoiseSuppressor.create(rec.audioSessionId) else null
      ns?.setEnabled(true)
      val pipe = ParcelFileDescriptor.createPipe()
      rec.startRecording(); mic = rec; micIn = pipe[0]
      kotlin.concurrent.thread {
        try {
          ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]).use { out ->
            val buf = ByteArray(3200)
            while (true) { val n = rec.read(buf, 0, buf.size); if (n <= 0) break; out.write(buf, 0, n) }
          }
        } catch (e: Exception) {
        } finally { ns?.release(); rec.release() }
      }
      req.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, pcm)
        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16000)
    } catch (e: Exception) { stopMic() }
  }

  private fun retry(delay: Long = 700) {
    if (!alive || errorStopped) return
    stopMic(); h.removeCallbacks(again); h.postDelayed(again, delay)
  }

  private fun words(t: String) =
    Regex("[^\\p{L}\\p{N} ]").replace(t.lowercase(), " ").split(" ").filter { it.length > 1 }

  /** Apni hi awaaz mic me wapas aayi hai kya (echo) — use Boss ki baat mat samjho */
  private fun isEcho(c: String): Boolean {
    val cw = words(c); val sw = words(lastSpoken).toSet()
    if (cw.isEmpty() || sw.isEmpty()) return true
    val overlap = cw.count { it in sw }
    return overlap * 10 >= cw.size * 6
  }

  private fun interruptSpeaking() {
    Speaker.stop()
    speaking = false
    afterSpeak = null
    currentUtterance = ""
    show("Listening", "🔴 Live — haan Boss, bolo")
  }

  /** Phone par maujood voice sunne wale system, Google wala pehle */
  private fun recComponents(): List<ComponentName> = try {
    packageManager.queryIntentServices(Intent("android.speech.RecognitionService"), 0)
      .map { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }
      .sortedBy { if ("google" in it.packageName) 0 else 1 }
  } catch (e: Exception) { emptyList() }

  /**
   * Sunne ki bhasha ka kram: sabhi bhasha voice me chalengi. Phone me wo
   * bhasha na ho to sabse paas wali apne aap try hogi, error 13 par rukegi nahi.
   * Hinglish/Thethi ka alag code nahi hota, unke liye Hindi sabse paas hai.
   */
  private fun langChain(): List<String> {
    val saved = s.p.getString("lang", "hi-IN") ?: "hi-IN"
    val first = when (saved) {
      "hinglish", "thethi" -> listOf("hi-IN", "en-IN")
      "bhojpuri" -> listOf("bho-IN", "hi-IN")
      "maithili" -> listOf("mai-IN", "hi-IN")
      "assamese" -> listOf("as-IN", "bn-IN", "hi-IN")
      "hindi" -> listOf("hi-IN")
      "english" -> listOf("en-IN")
      else -> listOf(saved)
    }
    return (first + listOf("hi-IN", "en-IN", "")).distinct()
  }

  private fun langName(code: String) = when (code) {
    "hi-IN" -> "Hindi"; "en-IN" -> "English"; "as-IN" -> "Assamese"
    "bho-IN" -> "Bhojpuri"; "mai-IN" -> "Maithili"; "bn-IN" -> "Bangla"
    "" -> "phone ki bhasha"; else -> code
  }

  private fun micGranted() =
    checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

  private fun listen() {
    if (!alive || errorStopped || thinking) return
    if (!micGranted()) {
      show("Error", "Mic permission nahi mili. Settings > Apps > MAYA + JARVIS > Permissions me Microphone allow karo, phir mic dabao.")
      errorStopped = true
      return
    }
    val comps = recComponents()
    if (comps.isEmpty() && !SpeechRecognizer.isRecognitionAvailable(this)) {
      show("Error", "Is phone me voice sunne wala system nahi mila. Google app update karke Voice Typing on karo, ya Chat me likh kar bhejo — chat reply chalega.")
      errorStopped = true
      return
    }
    if (!speaking && !paused && phase.value != "Listening") {
      phase.value = "Listening"
      if (liveMode && !status.value.startsWith("Suna:")) status.value = "🔴 Live — sun rahi hoon, bolo Boss"
      Ctl.me?.card("Listening... बोलिए")
      if (fgStarted) try { getSystemService(NotificationManager::class.java).notify(1, notification()) } catch (e: Exception) {}
    }
    try { sr?.destroy() } catch (e: Exception) {}
    val comp = comps.getOrNull(recIndex % maxOf(1, comps.size))
    sr = (if (comp != null) SpeechRecognizer.createSpeechRecognizer(this, comp)
          else SpeechRecognizer.createSpeechRecognizer(this)).apply {
      setRecognitionListener(object : RecognitionListener {
        override fun onResults(b: Bundle) {
          errorStreak = 0
          heard(b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: "")
        }
        override fun onError(e: Int) {
          if (!alive) return
          when (e) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
              if (!micGranted()) {
                errorStopped = true
                show("Error", "Mic permission nahi mili. Settings > Apps > MAYA + JARVIS > Permissions me Microphone allow karo, phir mic dabao.")
              } else {
                // Permission Allowed hai, phir bhi recognizer mana kar raha hai
                // (vivo par aksar hota hai) — dusra voice system try karo
                recTried++
                val total = maxOf(1, recComponents().size)
                if (recTried < total) {
                  recIndex++
                  show("Listening", "Ek voice system ne mana kiya, dusra try kar rahi hoon...")
                  retry(600)
                } else {
                  recTried = 0; recIndex = 0
                  show("Error", "Mic permission Allowed hai, par phone ka voice sunne wala system mic nahi de raha (error 9). Google app update karo aur Settings me Google Voice Typing on karo. Tab tak Chat me likho, reply milega. Live phir try kar rahi hoon...")
                  retry(10000)
                }
              }
            }
            SpeechRecognizer.ERROR_CLIENT -> { errorStreak++; retry(1800) }
            SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> {
              errorStreak++
              show("Listening", "🔴 Live — server slow hai, sun rahi hoon...")
              retry(5000)
            }
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
              // Bhasha na chale to Boss ko Settings nahi bhejna — apne aap
              // Hindi, phir English, phir phone ki default bhasha try karo
              langIndex++
              if (langIndex < langChain().size) {
                show("Listening", "Ye bhasha nahi chali, ${langName(langChain()[langIndex])} me sun rahi hoon...")
                retry(500)
              } else {
                langIndex = 0
                show("Error", "Voice bhasha nahi chali (error $e). Google app me Voice Typing check karo, live apne aap phir try karega. Chat reply chalega.")
                retry(8000)
              }
            }
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
              errorStreak++
              val msg = "Network nahi hai, isliye awaaz nahi suni gayi. Internet check karo, live apne aap phir chalega."
              if (errorStreak == 1 && !speaking) say(msg) { retry(5000) }
              else { show("Listening", "🔴 Live — network slow hai, sun rahi hoon..."); retry(minOf(15000L, 3000L * errorStreak)) }
            }
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
              // Chuppi hai, error nahi — live me sunte raho
              retry(900)
            }
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> retry(1800)
            SpeechRecognizer.ERROR_AUDIO -> { show("Listening", "🔴 Live — mic phir try kar rahi hoon..."); retry(3000) }
            else -> {
              errorStreak++
              if (errorStreak >= 5) {
                show("Listening", "🔴 Live — sun rahi hoon, bolo Boss")
                retry(8000); errorStreak = 0
              } else retry(1200)
            }
          }
        }
        override fun onReadyForSpeech(b: Bundle?) {}
        override fun onBeginningOfSpeech() { errorStreak = 0 }
        override fun onRmsChanged(v: Float) {
          val n = ((v + 2f) / 12f).coerceIn(0f, 1f)
          if (kotlin.math.abs(n - level.value) > 0.12f) level.value = n
        }
        override fun onBufferReceived(b: ByteArray?) {}
        override fun onEndOfSpeech() { level.value = 0f }
        override fun onPartialResults(b: Bundle?) {
          // Barge-in: bolte time Boss beech me bole to turant ruko
          if (!speaking || !liveMode) return
          val p = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.lowercase()?.trim() ?: return
          if (p.isEmpty() || isEcho(p)) return
          val wakeOrStop = Regex("maya|माया|jarvis|जार्विस|stop|रुको|band karo|chup").containsMatchIn(p)
          if (wakeOrStop || words(p).size >= 3) interruptSpeaking()
        }
        override fun onEvent(t: Int, b: Bundle?) {}
      })
      val lang = langChain()[langIndex.coerceIn(0, langChain().lastIndex)]
      val req = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      if (lang.isNotEmpty()) req.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
      req
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000L)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3000L)
      if (Build.VERSION.SDK_INT >= 34 && s.p.getBoolean("autolang", true)) {
        val langs = arrayListOf("hi-IN", "en-IN", "as-IN", "bho-IN", "mai-IN")
        req.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
          .putExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, langs)
          .putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
          .putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, langs)
      }
      stopMic(); addNoiseFilter(req)
      try { startListening(req) } catch (e: Exception) {
        show("Error", "Mic chalu nahi hua: ${e.message ?: "error"}. Mic dabakar phir try karo.")
        retry(2000)
      }
    }
  }

  /** Boss kis bhasha me bol raha hai, apne aap pehchano — jawab usi bhasha me milega */
  private fun detectLang(t: String): String {
    val x = t.lowercase()
    if (x.any { it in 'ঀ'..'৿' }) return "assamese"
    val words = x.split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }.toSet()
    fun has(vararg w: String) = w.count { it in words }
    val bho = has("बा", "बानी", "रउआ", "कइसे", "होई", "करब", "हमरा", "तोहरा", "काहे", "नइखे",
      "ba", "bani", "raua", "kaise", "hoi", "karab", "hamra", "tohra", "kaahe", "naikhe", "bhojpuri")
    val mai = has("अहाँ", "छी", "अछि", "हमर", "केहन", "कतेक", "एखन", "ओकर",
      "ahaan", "chhi", "achhi", "hamar", "kehan", "katek", "ekhan", "maithili")
    val thethi = has("thethi", "ठेठी")
    val assam = has("moi", "tumi", "kene", "asomiya", "assamese", "মই", "তুমি")
    val hing = has("hai", "nahi", "karo", "raha", "rahi", "mera", "kya", "theek", "chalo",
      "bolo", "abhi", "phir", "chahiye", "haan", "batao", "kholo", "band")
    val eng = has("the", "is", "are", "please", "open", "what", "how", "tell", "me", "my",
      "you", "can", "do", "this", "that", "good", "morning", "hello", "thanks")
    return when {
      assam >= 2 -> "assamese"
      bho >= 2 -> "bhojpuri"
      mai >= 2 -> "maithili"
      thethi >= 1 -> "thethi"
      x.any { it in 'ऀ'..'ॿ' } -> "hindi"
      hing >= 1 && hing >= eng -> "hinglish"
      eng >= 2 -> "english"
      hing >= 1 -> "hinglish"
      else -> s.p.getString("detectedlang", "hinglish") ?: "hinglish"
    }
  }

  private fun heard(raw: String) {
    stopMic()
    try { sr?.destroy() } catch (e: Exception) {}; sr = null
    level.value = 0f
    var c = raw.lowercase().trim()
    if (c.isEmpty()) { retry(350); return }
    if (speaking) {
      if (isEcho(c)) { retry(400); return }
      val wakeOrStop = Regex("maya|माया|jarvis|जार्विस|stop|रुको|chup").containsMatchIn(c)
      if (!wakeOrStop && words(c).size < 2) { retry(400); return }
      interruptSpeaking()
      if (c in listOf("stop", "रुको", "chup", "चुप")) { retry(350); return }
    }
    if (c in listOf("live band karo", "live band kar do", "stop listening", "band karo live")) {
      say("Theek hai Boss, live voice band kar rahi hoon.") { stopLive() }
      return
    }
    // नाम सिर्फ़ शुरू में माना जाए, ताकि "call Maya" से persona न बदले
    val m = Regex("^(?:(?:hey|ok|okay|हे|ओके) )?(maya|माया|मया|jarvis|jarvi's|जार्विस|जारविस|जार्विश|जारवीस|जर्विस)(?=$|[ ,])").find(c)
    if (m != null) {
      who = if (m.groupValues[1] in listOf("maya", "माया", "मया")) "MAYA" else "JARVIS"
      persona.value = who
      c = c.substring(m.range.last + 1).trim(' ', ',')
    } else if (!liveMode && System.currentTimeMillis() > until) {
      show("Listening", "Suna: \"$raw\" — reply ke liye pehle \"Maya\" ya \"Jarvis\" bolo, ya mic dabakar live chalu karo")
      return retry(600)
    }
    if (c == "resume listening" || c == "resume" || c == "phir suno") {
      paused = false
      return say("Haan Boss, sun rahi hoon. Bolo.")
    }
    if (paused) { retry(600); return }
    if (c in listOf("be quiet", "चुप रहो", "chup raho")) {
      paused = true
      return say("Theek hai Boss, chup hoon. \"Resume\" bologe to phir sunungi.")
    }
    if (c.isEmpty()) return say(if (who == "MAYA") "Haan Boss, bolo" else "Yes Boss, bolo")
    now.value = who
    heardText.value = c
    s.p.edit().putString("detectedlang", detectLang(c)).apply()
    show("Thinking", "Suna: $c\n🤔 Soch rahi hoon...")
    if (c == "screen on") {
      @Suppress("DEPRECATION") getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "mj:on").acquire(5000)
      return say("Theek hai Boss, screen on kar di.")
    }
    val w = who
    thinking = true
    thread {
      val r = try { Brain.handle(this, s, w, c) }
        catch (e: Exception) { "Boss, reply me error aaya: ${e.message ?: e.javaClass.simpleName}. Phir bolo ya Chat me likho." }
      h.post { thinking = false; if (alive) say(r) }
      try { Cloud.auto(s) } catch (e: Exception) {}
    }
  }

  private fun say(t: String, after: (() -> Unit)? = null) {
    lastReply.value = t
    lastSpoken = t
    afterSpeak = after
    show("Speaking", t)
    Ctl.me?.card(t.take(80))
    speaking = true
    val id = ++utterance
    currentUtterance = "u$id"
    // Bolna Speaker karega: engine taiyaar na ho to queue, bhasha/awaaz/volume wahi sambhalega.
    // Khatm hone par spokeDone chalega aur live apne aap phir sunega.
    Speaker.speak(this, t, who) { if (currentUtterance == "u$id") spokeDone() }
    // Watchdog: kuch phone par bolna khatm ka signal aata hi nahi, tab bhi live na ruke
    val waitMs = (6000L + t.length * 140L).coerceAtMost(120000L)
    h.postDelayed({
      if (alive && speaking && currentUtterance == "u$id" && !Speaker.isSpeaking()) spokeDone()
    }, waitMs)
    // Bolte time mic phir chalu karne se vivo par awaaz dab jati hai,
    // isliye barge-in sirf tab jab Boss ne Settings me on kiya ho.
    if (s.p.getBoolean("bargein", false)) retry(700)
  }

  override fun onDestroy() {
    // Boss ne band nahi kiya, system ne band kiya hai — live phir chalu karo.
    // Boss "band karo" bole to liveon false ho jata hai, tab dobara nahi chalega.
    if (liveMode && !errorStopped && s.p.getBoolean("liveon", false)) restartSoon()
    else Ctl.me?.card(null)
    wake?.let { if (it.isHeld) it.release() }
    stopMic()
    now.value = ""
    live.value = false
    liveMode = false
    phase.value = "Band hai"
    level.value = 0f
    alive = false
    h.removeCallbacks(again)
    try { sr?.destroy() } catch (e: Exception) {}
    Speaker.stop()
  }
}
