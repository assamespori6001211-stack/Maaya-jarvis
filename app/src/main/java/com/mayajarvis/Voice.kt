package com.mayajarvis
import android.app.*
import android.content.Intent
import android.os.*
import android.speech.*
import android.speech.tts.*
import java.util.Locale
import kotlin.concurrent.thread

class Voice : Service() {
  companion object { val now = androidx.compose.runtime.mutableStateOf("")
    val persona = androidx.compose.runtime.mutableStateOf("JARVIS")
    val status = androidx.compose.runtime.mutableStateOf("Mic dabakar bolo, ya \"Maya\" / \"Jarvis\" bolo")
    val lastReply = androidx.compose.runtime.mutableStateOf("") }
  private val h = Handler(Looper.getMainLooper())
  private lateinit var s: Store
  private lateinit var tts: TextToSpeech
  private var sr: SpeechRecognizer? = null
  private var who = "JARVIS"; private var until = System.currentTimeMillis() + 60000; private var ttsReady = false; private var paused = false; private var alive = true
  private val again = Runnable { listen() }
  private var wake: PowerManager.WakeLock? = null
  override fun onBind(i: Intent?) = null
  override fun onCreate() {
    s = Store(this); wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mj:listen").apply { acquire() }; who = s.p.getString("persona", "JARVIS")!!
    getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("v", "Listening", NotificationManager.IMPORTANCE_LOW))
    val stop = PendingIntent.getService(this, 0, Intent(this, Voice::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
    startForeground(1, Notification.Builder(this, "v").setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("MAYA + JARVIS सुन रहे हैं")
      .addAction(Notification.Action.Builder(null, "बंद करें", stop).build()).addAction(Notification.Action.Builder(null, "चुप", PendingIntent.getService(this, 3, Intent(this, Voice::class.java).setAction("hush"), PendingIntent.FLAG_IMMUTABLE)).build()).build())
    tts = TextToSpeech(this) { st ->
      ttsReady = st == TextToSpeech.SUCCESS
      status.value = if (ttsReady) "Sun rahi hoon... bolo Boss" else "Awaaz engine nahi mila, reply screen par dikhega"
      h.post(again)
    }
    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
      override fun onStart(id: String?) {}
      override fun onDone(id: String?) { until = System.currentTimeMillis() + 20000; h.post(again) }
      @Deprecated("") override fun onError(id: String?) { h.post(again) }
    })
  }
  override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
    if (i?.action == "stop") stopSelf()
    if (i?.action == "hush") { tts.stop(); retry() }
    if (i?.getBooleanExtra("talk", false) == true) {
      // Mic tap = bina naam bole bhi agle 60 second ki baat suno
      who = persona.value; until = System.currentTimeMillis() + 60000; paused = false
      status.value = "Sun rahi hoon... bolo Boss"; retry()
    }
    return START_NOT_STICKY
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
  private fun retry() { stopMic(); h.removeCallbacks(again); h.postDelayed(again, 700) }
  private fun listen() {
    if (!alive) return
    if (!SpeechRecognizer.isRecognitionAvailable(this)) {
      status.value = "Is phone me voice sunne wala system nahi mila. Chat me likh kar bhejo."
      return
    }
    if (!tts.isSpeaking) Ctl.me?.card("Listening... बोलिए")
    sr?.destroy()
    sr = SpeechRecognizer.createSpeechRecognizer(this).apply {
      setRecognitionListener(object : RecognitionListener {
        override fun onResults(b: Bundle) { heard(b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: "") }
        override fun onError(e: Int) {
          status.value = when (e) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic permission nahi mili. App settings me Microphone allow karo."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network nahi hai, voice nahi suni gayi. Internet check karo."
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Sun rahi hoon... bolo Boss"
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Ek pal ruko, phir bolo"
            else -> "Voice error $e, phir bolo ya Chat me likho"
          }
          retry()
        }
        override fun onReadyForSpeech(b: Bundle?) {}; override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(v: Float) {}; override fun onBufferReceived(b: ByteArray?) {}
        override fun onEndOfSpeech() {}; override fun onPartialResults(b: Bundle?) {}
        override fun onEvent(t: Int, b: Bundle?) {}
      })
      val req = (Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, s.p.getString("lang", "hi-IN")))
      if (Build.VERSION.SDK_INT >= 34 && s.p.getBoolean("autolang", false)) {
        val langs = arrayListOf("hi-IN", "en-IN", "as-IN")
        req.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
          .putExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, langs)
          .putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED)
          .putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, langs)
      }
      stopMic(); addNoiseFilter(req); startListening(req)
    }
  }
  private fun heard(raw: String) {
    stopMic()
    var c = raw.lowercase().trim()
    if (tts.isSpeaking) {
      if (!Regex("maya|माया|jarvis|जार्विस|stop|रुको").containsMatchIn(c)) return retry()
      tts.stop(); if (c == "stop" || c == "रुको") return retry()
    }
    // नाम सिर्फ़ शुरू में माना जाए, ताकि "call Maya" से persona न बदले
    val m = Regex("^(?:(?:hey|ok|okay|हे|ओके) )?(maya|माया|मया|jarvis|jarvi's|जार्विस|जारविस|जार्विश|जारवीस|जर्विस)(?=$|[ ,])").find(c)
    if (m != null) {
      who = if (m.groupValues[1] in listOf("maya", "माया", "मया")) "MAYA" else "JARVIS"
      persona.value = who
      c = c.substring(m.range.last + 1).trim(' ', ',')
    }
    else if (System.currentTimeMillis() > until) {
      status.value = "Suna: \"$raw\" — reply ke liye pehle \"Maya\" ya \"Jarvis\" bolo, ya mic dabakar bolo"
      return retry()
    }
    if (c == "resume listening") { paused = false; return say("सुन रहा है") }
    if (paused) return retry()
    if (c in listOf("stop listening", "be quiet", "चुप रहो")) { paused = true; return say("ठीक है") }
    if (c.isEmpty()) return say(if (who == "MAYA") "हाँ जान" else "Yes boss")
    now.value = who; status.value = "Suna: $c\nSoch rahi hoon..."
    if (c == "screen on") { @Suppress("DEPRECATION") getSystemService(PowerManager::class.java).newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "mj:on").acquire(5000); return say("ठीक है") }
    val w = who
    thread {
      val r = try { Brain.handle(this, s, w, c) } catch (e: Exception) { "Boss, reply me error aaya: ${e.message ?: e.javaClass.simpleName}. Chat me likh kar try karo." }
      h.post { if (alive) say(r) }
      try { Cloud.auto(s) } catch (e: Exception) {}
    }
  }
  private fun say(t: String) {
    lastReply.value = t; status.value = t
    Ctl.me?.card(t.take(80))
    if (!ttsReady) { retry(); return }
    tts.language = Locale.forLanguageTag(if (t.any { it in '\u0980'..'\u09FF' }) "as-IN" else if (t.any { it in '\u0900'..'\u097F' }) "hi-IN" else "en-IN")
    tts.voices?.firstOrNull { it.name == s.p.getString("voice$who", "") && it.locale.language == tts.voice?.locale?.language }?.let { tts.voice = it }
    tts.setSpeechRate(s.p.getFloat("rate", 1f))
    tts.setPitch(s.p.getFloat("pitch$who", if (who == "MAYA") 1.25f else 0.75f))
    if (tts.speak(t, TextToSpeech.QUEUE_FLUSH, null, "a") != TextToSpeech.SUCCESS) {
      status.value = "$t\n(Awaaz nahi nikli, reply upar likha hai)"; retry()
    }
    else if (s.p.getBoolean("bargein", false)) retry()
  }
  override fun onDestroy() { Ctl.me?.card(null); wake?.let { if (it.isHeld) it.release() }; stopMic(); now.value = ""; alive = false; h.removeCallbacks(again); sr?.destroy(); tts.shutdown() }
}
