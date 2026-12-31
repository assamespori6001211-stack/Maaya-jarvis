package com.mayajarvis
import android.accessibilityservice.*
import android.content.Intent
import android.graphics.*
import android.os.Bundle
import android.view.*
import android.view.accessibility.*
import android.widget.TextView

class Ctl : AccessibilityService() {
  companion object { var me: Ctl? = null }
  private var arrow: View? = null
  private var panel: TextView? = null
  private var x = 500f; private var y = 1000f
  private var risky: String? = null
  private val ah = android.os.Handler(android.os.Looper.getMainLooper())
  private var autoOn = false
  private val autoRun = object : Runnable {
    override fun run() {
      if (!autoOn) return
      if (sensitiveScreen()) { autoOn = false; card("Password/OTP/payment screen hai, autoclick band kar diya"); return }
      gesture(stroke(60))
      ah.postDelayed(this, getSharedPreferences("s", 0).getInt("automs", 1000).toLong().coerceIn(200, 10000))
    }
  }
  fun autoclick(on: Boolean): String {
    if (on && sensitiveScreen()) return "Ye password/OTP/PIN/payment wali screen hai, autoclick nahi chalega."
    autoOn = on; ah.removeCallbacks(autoRun)
    if (on) ah.post(autoRun)
    return if (on) "Autoclick chalu, arrow wali jagah tap hoga. Band karne ko bolo: autoclick band" else "Autoclick band"
  }
  private val wm get() = getSystemService(WINDOW_SERVICE) as WindowManager
  override fun onServiceConnected() {
    me = this
    // Boss ne floating "MAYA + JARVIS" dabba pakka band karne ko bola hai:
    // purana saved ON har baar band kar do, ek baar wala flag nahi.
    getSharedPreferences("s", 0).edit().putBoolean("card", false).apply()
    panel?.let { wm.removeView(it) }; panel = null
    show()
  }
  override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
  override fun onInterrupt() {}
  override fun onDestroy() {
    arrow?.let { wm.removeView(it) }
    panel?.let { wm.removeView(it) }; panel = null
    me = null; super.onDestroy()
  }
  fun show() {
    arrow?.let { wm.removeView(it) }; arrow = null
    val p = getSharedPreferences("s", 0)
    if (!p.getBoolean("cursor", true)) return
    val s = (p.getFloat("size", 32f) * resources.displayMetrics.density).toInt()
    arrow = object : View(this) {
      override fun onDraw(c: Canvas) {
        val u = width / 100f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0x335599FF; c.drawCircle(50 * u, 50 * u, 48 * u, paint)
        // pointer: नोक (32,28) पर, वहीं tap होता है
        val path = Path().apply { moveTo(32 * u, 28 * u); lineTo(78 * u, 56 * u); lineTo(55 * u, 59 * u); lineTo(45 * u, 80 * u); close() }
        paint.color = Color.WHITE; c.drawPath(path, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 4 * u; paint.strokeJoin = Paint.Join.ROUND; paint.color = Color.BLACK; c.drawPath(path, paint)
      }
    }
    wm.addView(arrow, lp(s))
  }
  private fun lp(s: Int) = WindowManager.LayoutParams(s, s, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
    // Cursor Maya/Jarvis AI ke control me hai: ungli ke liye band, AI ka tap neeche app tak jaye.
    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
    PixelFormat.TRANSLUCENT).also { it.gravity = Gravity.TOP or Gravity.LEFT; it.x = (x - s * .32f).toInt(); it.y = (y - s * .28f).toInt() }
  private fun move(dx: Float, dy: Float) {
    val d = resources.displayMetrics
    x = (x + dx).coerceIn(1f, d.widthPixels - 1f); y = (y + dy).coerceIn(1f, d.heightPixels - 1f)
    arrow?.let { wm.updateViewLayout(it, lp(it.layoutParams.width)) }
  }
  private fun stroke(ms: Long, dx: Float = 0f, dy: Float = 0f, delay: Long = 0) = GestureDescription.StrokeDescription(
    Path().apply { moveTo(x, y); if (dx != 0f || dy != 0f) lineTo((x + dx).coerceAtLeast(0f), (y + dy).coerceAtLeast(0f)) }, delay, ms)
  private fun gesture(vararg s: GestureDescription.StrokeDescription) {
    dispatchGesture(GestureDescription.Builder().apply { s.forEach { addStroke(it) } }.build(), null, null)
  }
  private fun focused() = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
  // AI cursor ko screen par ghumate hue le jaye, Boss ko dikhe cursor kahan ja raha hai.
  private fun glideTo(tx: Float, ty: Float, then: () -> Unit) {
    val sx = x; val sy = y; val steps = 12
    for (i in 1..steps) ah.postDelayed({
      move(sx + (tx - sx) * i / steps - x, sy + (ty - sy) * i / steps - y)
      if (i == steps) ah.postDelayed(then, 250)
    }, i * 35L)
  }
  private fun tapAt(tx: Float, ty: Float, then: (() -> Unit)? = null) =
    glideTo(tx, ty) { gesture(stroke(60)); then?.let { ah.postDelayed(it, 600) } }
  private var marks: List<Rect> = emptyList()
  private fun click(label: String): String {
    // AI screen list ke #number se tap kare to wahi jagah pakki milti hai.
    if (label.startsWith("#")) {
      val r = label.removePrefix("#").trim().toIntOrNull()?.let { marks.getOrNull(it - 1) } ?: return "$label नहीं मिला"
      tapAt(r.exactCenterX(), r.exactCenterY()); return "ठीक है"
    }
    val found = rootInActiveWindow?.findAccessibilityNodeInfosByText(label)?.filter { it.isVisibleToUser } ?: return "$label नहीं मिला"
    val n = found.firstOrNull { it.isClickable } ?: found.firstOrNull() ?: return "$label नहीं मिला"
    val r = Rect(); n.getBoundsInScreen(r); tapAt(r.exactCenterX(), r.exactCenterY()); return "ठीक है"
  }
  // App me type: AI pehle text box par cursor le jaakar tap kare, phir likhe.
  private fun typeIn(t: String, enter: Boolean): String {
    var box = focused()
    if (box == null) {
      val stack = ArrayDeque<AccessibilityNodeInfo>(); rootInActiveWindow?.let { stack.add(it) }
      var seen = 0
      while (stack.isNotEmpty() && seen < 400 && box == null) {
        val n = stack.removeLast(); seen++
        if (n.isEditable && n.isVisibleToUser) box = n
        else for (i in 0 until n.childCount) n.getChild(i)?.let { stack.add(it) }
      }
    }
    val n = box ?: return "Screen par likhne wala box nahi mila"
    fun write() {
      val target = focused() ?: n
      target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, t) })
      if (enter && android.os.Build.VERSION.SDK_INT >= 30)
        target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
    }
    val r = Rect(); n.getBoundsInScreen(r)
    if (focused() == null) tapAt(r.exactCenterX(), r.exactCenterY()) { write() } else glideTo(r.exactCenterX(), r.exactCenterY()) { write() }
    return if (enter) "खोज रहा हूँ" else "लिख दिया"
  }
  private fun drag(dx: Float, dy: Float) {
    val a = GestureDescription.StrokeDescription(Path().apply { moveTo(x, y) }, 0, 700, true)
    dispatchGesture(GestureDescription.Builder().addStroke(a).build(), object : GestureResultCallback() {
      override fun onCompleted(g: GestureDescription?) {
        val to = Path().apply { moveTo(x, y); lineTo((x + dx).coerceAtLeast(0f), (y + dy).coerceAtLeast(0f)) }
        gesture(a.continueStroke(to, 0, 600, false)); move(dx, dy)
      }
    }, null)
  }
  fun lockScreen(): String { performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN); return "Screen off ho gayi" }
  fun place(fx: Float, fy: Float) { val d = resources.displayMetrics; move(fx * d.widthPixels - x, fy * d.heightPixels - y) }
  // AI screen padhe: dikhai dene wala text/button naam. Password/OTP/payment screen par khaali.
  fun screenText(): String {
    if (sensitiveScreen()) { marks = emptyList(); return "" }
    // Screen upar-se-neeche order me padho. Tap/type wali cheez ko #number do,
    // taaki AI naam guess na kare, number se sahi jagah tap kare.
    val out = mutableListOf<String>(); val found = mutableListOf<Rect>()
    val queue = ArrayDeque<AccessibilityNodeInfo>(); rootInActiveWindow?.let { queue.add(it) }
    var seen = 0
    while (queue.isNotEmpty() && seen < 600 && out.size < 90) {
      val n = queue.removeFirst(); seen++
      if (n.isVisibleToUser && !n.isPassword) {
        val t = (n.text?.toString() ?: n.contentDescription?.toString() ?: "").trim()
        if (t.length in 1..80) {
          if (n.isEditable || n.isClickable) {
            val r = Rect(); n.getBoundsInScreen(r)
            if (r.width() > 0 && r.height() > 0) { found.add(r); out.add("#${found.size} ${if (n.isEditable) "[likhne ka box]" else "[button]"} $t") }
          } else if (t !in out) out.add(t)
        }
      }
      for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
    }
    marks = found
    return out.joinToString(" | ").take(3000)
  }
  fun card(t: String?) {
    // Floating dabba pakka band hai (Boss): kabhi banao hi mat.
    // Purana dabba dikh raha ho to hatao, purana saved ON bhi band kar do —
    // service reconnect ho ya na ho, agle status update par dabba gayab ho jayega.
    panel?.let { try { wm.removeView(it) } catch (e: Exception) {} }; panel = null
    val p = getSharedPreferences("s", 0)
    if (p.getBoolean("card", false)) p.edit().putBoolean("card", false).apply()
  }

  private fun sensitiveScreen(): Boolean {
    val root = rootInActiveWindow ?: return false
    val words = listOf("password","otp","one time password","upi","pin","cvv","payment","pay now","bank","पासवर्ड","ओटीपी","पिन","भुगतान")
    val stack = ArrayDeque<AccessibilityNodeInfo>(); stack.add(root)
    var seen = 0
    while (stack.isNotEmpty() && seen < 400) {
      val n = stack.removeLast(); seen++
      if (n.isPassword) return true
      val txt = ((n.text?.toString() ?: "") + " " + (n.contentDescription?.toString() ?: "")).lowercase()
      if (words.any { it in txt }) return true
      for (i in 0 until n.childCount) n.getChild(i)?.let { stack.add(it) }
    }
    return false
  }
  private fun shot(): String {
    if (android.os.Build.VERSION.SDK_INT < 30) return "Screenshot Android 11+ par hoga"
    if (sensitiveScreen()) return "Ye password/OTP/PIN/payment wali screen hai, screenshot nahi lunga."
    takeScreenshot(android.view.Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
      override fun onSuccess(r: ScreenshotResult) {
        try {
          val bmp = android.graphics.Bitmap.wrapHardwareBuffer(r.hardwareBuffer, r.colorSpace)
          val name = "maya-" + System.currentTimeMillis() + ".png"
          val v = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MAYA-JARVIS")
          }
          contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)?.let { uri ->
            contentResolver.openOutputStream(uri)?.use { bmp?.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
          }
          card("Screenshot Gallery me save ho gaya")
        } catch (e: Exception) { card("Screenshot nahi ho paya") }
      }
      override fun onFailure(code: Int) { card("Screenshot nahi ho paya") }
    })
    return "Screenshot le raha hu, Gallery me milega"
  }
  /** null means: not a phone command, ask Gemini */
  fun run(c: String): String? {
    fun has(vararg w: String) = c in w
    fun after(vararg w: String) = w.firstOrNull { c.startsWith("$it ") }?.let { c.removePrefix("$it ").trim() }
    val pending = risky; risky = null
    if (pending != null && has("yes", "confirm", "हाँ", "हां")) return click(pending)
    if (pending != null && has("no", "cancel", "नहीं")) return "रद्द किया"
    if (!has("back", "पीछे", "home", "होम", "recent", "recents", "autoclick band", "autoclick stop") && sensitiveScreen()) return "Ye password/OTP/PIN/payment wali screen hai, yahan main auto tap/type nahi karunga. Aap khud karo."
    val w = resources.displayMetrics.widthPixels / 3f
    when {
      has("autoclick start", "autoclick chalu", "auto click start") -> return autoclick(true)
      has("autoclick band", "autoclick stop", "auto click band") -> return autoclick(false)
      has("recent", "recents", "recent apps") -> performGlobalAction(GLOBAL_ACTION_RECENTS)
      has("notifications", "notification kholo") -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
      has("quick settings") -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
      has("back", "पीछे") -> performGlobalAction(GLOBAL_ACTION_BACK)
      has("home", "होम") -> performGlobalAction(GLOBAL_ACTION_HOME)
      has("power menu", "power off", "restart") -> performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
      has("screen off", "lock screen") -> return DeviceCtl.lock(this)
      has("screenshot") -> return shot()
      has("up", "ऊपर") -> move(0f, -w / 2)
      has("down", "नीचे") -> move(0f, w / 2)
      has("left", "बाएं") -> move(-w / 2, 0f)
      has("right", "दाएं") -> move(w / 2, 0f)
      has("tap", "टैप") -> gesture(stroke(60))
      has("double tap") -> gesture(stroke(60), stroke(60, delay = 150))
      has("long press") -> gesture(stroke(800))
      has("scroll down") -> gesture(stroke(300, dy = -w * 1.5f))
      has("scroll up") -> gesture(stroke(300, dy = w * 1.5f))
      has("swipe left") -> gesture(stroke(250, dx = -w * 2))
      has("swipe right") -> gesture(stroke(250, dx = w * 2))
      has("drag left") -> drag(-w, 0f)
      has("drag right") -> drag(w, 0f)
      has("drag up") -> drag(0f, -w)
      has("drag down") -> drag(0f, w)
      has("enter", "search करो") -> { if (android.os.Build.VERSION.SDK_INT >= 30) focused()?.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) ?: return "पहले text box चुनें" else return "Android 10 पर search button पर click बोलें" }
      has("copy") -> focused()?.performAction(AccessibilityNodeInfo.ACTION_COPY) ?: return "पहले text box चुनें"
      has("paste") -> focused()?.performAction(AccessibilityNodeInfo.ACTION_PASTE) ?: return "पहले text box चुनें"
      else -> {
        after("type", "लिखो")?.let { t -> return typeIn(t, false) }
        after("search", "खोजो")?.let { t ->
          if (android.os.Build.VERSION.SDK_INT < 30) return "Android 10 par search nahi hoga"
          return typeIn(t, true)
        }
        after("click", "press")?.let { t ->
          if (listOf("send", "pay", "delete", "भेज", "uninstall", "remove").any { it in t }) { risky = t; return "Screen पर preview देखें। $t दबाऊँ? हाँ या नहीं" }
          return click(t)
        }
        val app = after("open") ?: if (c.endsWith(" खोलो")) c.removeSuffix(" खोलो") else return null
        val alias = mapOf("यूट्यूब" to "YouTube", "व्हाट्सएप" to "WhatsApp", "वॉट्सऐप" to "WhatsApp", "क्रोम" to "Chrome", "इंस्टाग्राम" to "Instagram", "कैमरा" to "Camera", "सेटिंग" to "Settings")[app] ?: app
        val root = rootInActiveWindow
        val icon = if (root?.packageName?.toString()?.contains("launcher") == true)
          root.findAccessibilityNodeInfosByText(alias)?.firstOrNull { it.isVisibleToUser } else null
        if (icon != null) {
          val r = Rect(); icon.getBoundsInScreen(r); tapAt(r.exactCenterX(), r.exactCenterY())
          return "Boss, $alias khul raha hai"
        }
        val found = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
          .firstOrNull { it.loadLabel(packageManager).toString().equals(alias, true) } ?: return "$app नहीं मिला"
        startActivity(packageManager.getLaunchIntentForPackage(found.activityInfo.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Boss, $alias khul raha hai"
      }
    }
    return "ठीक है"
  }
}
