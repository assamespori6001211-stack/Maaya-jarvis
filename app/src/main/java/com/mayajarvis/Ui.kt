package com.mayajarvis
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

fun scheme(who: String, dark: Boolean): ColorScheme {
  val p = if (who == "MAYA") Color(0xFFD96BFF) else Color(0xFF8B7CFF)
  return if (dark) darkColorScheme(primary = p, onPrimary = Color.White, background = Color(0xFF05030D), surface = Color(0xFF0A0618),
    onSurface = Color(0xFFEDE7F6), primaryContainer = Color(0xFF24104A), secondaryContainer = Color(0xFF140A2E), secondary = Color(0xFF00E5FF), tertiary = Color(0xFFFF2D9B))
  else lightColorScheme(primary = Color(0xFF6A1B9A), onPrimary = Color.White, background = Color(0xFFF3EFFF),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1B1030), primaryContainer = Color(0xFFE7DBFF),
    secondaryContainer = Color(0xFFDFF6FF), secondary = Color(0xFF007B8F), tertiary = Color(0xFFC2187A))
}

@Composable
fun Orb(size: Dp, active: Boolean) {
  val t = rememberInfiniteTransition(label = "orb")
  val turn by t.animateFloat(0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "turn")
  val beat by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(if (active) 450 else 1400), RepeatMode.Reverse), label = "beat")
  val p = MaterialTheme.colorScheme.primary
  Canvas(Modifier.size(size)) {
    val r = this.size.minDimension / 2
    drawCircle(Brush.radialGradient(listOf(p.copy(alpha = .55f), Color.Transparent), center, r), r)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF12082E), Color(0xFF3A1280)), center, r * .72f), r * .72f)
    rotate(turn) {
      drawCircle(Brush.sweepGradient(listOf(Color(0xFF2B4BFF), p, Color(0xFFFF2D9B), Color(0xFF2B4BFF)), center), r * .72f, style = Stroke(r * .07f))
      for (i in 0..3) drawArc(p.copy(alpha = .5f), i * 90f, 60f, false, Offset(center.x - r * (.62f - i * .05f), center.y - r * (.62f - i * .05f)),
        Size(r * (1.24f - i * .1f), r * (1.24f - i * .1f)), style = Stroke(r * .02f, cap = StrokeCap.Round))
    }
    listOf(.25f, .5f, .8f, 1f, .7f, .45f, .2f).forEachIndexed { i, h ->
      val x = center.x + (i - 3) * r * .11f
      val half = r * .3f * h * (if (i % 2 == 0) beat else 1.3f - beat)
      drawLine(Color.White, Offset(x, center.y - half), Offset(x, center.y + half), r * .045f, StrokeCap.Round)
    }
  }
}

@Composable
fun Title(t: String) = Text(t, fontFamily = FontFamily.Serif, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)

@Composable
fun Welcome(account: () -> Unit, start: () -> Unit) {
  Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Orb(300.dp, false)
    Title("आपकी आवाज़,\nMAYA + JARVIS")
    Text("बोलिए या लिखिए, आपका assistant साथ है।", textAlign = TextAlign.Center)
    Button(account, Modifier.fillMaxWidth().height(56.dp)) { Text("Account बनाएँ") }
    FilledTonalButton(start, Modifier.fillMaxWidth().height(56.dp)) { Text("शुरू करें") }
  }
}

@Composable
private fun Tile(icon: String, label: String, m: Modifier, click: () -> Unit) {
  Card(click, m, shape = RoundedCornerShape(24.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .4f)),
    colors = CardDefaults.cardColors(MaterialTheme.colorScheme.primaryContainer)) {
    Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text(icon, style = MaterialTheme.typography.displaySmall); Text(label, fontFamily = FontFamily.Serif, textAlign = TextAlign.Center)
    }
  }
}

@Composable
fun NeonTitle(go: (String) -> Unit) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
      Row {
        Text("MAYA", color = Color(0xFFFF2D9B), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineLarge)
        Text(" + ", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineLarge)
        Text("JARVIS", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineLarge)
      }
      Text("Your Smart AI Assistant", color = Color(0xFFCFC4FF))
    }
    TextButton({ go("Settings") }) { Text("⚙️", style = MaterialTheme.typography.headlineMedium) }
  }
}

@Composable
fun DuoPhoto(height: Dp) {
  Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(28.dp))
    .border(2.dp, Brush.horizontalGradient(listOf(Color(0xFFFF2D9B), Color(0xFF7C4DFF), Color(0xFF00E5FF))), RoundedCornerShape(28.dp))) {
    Image(androidx.compose.ui.res.painterResource(R.drawable.duo), "MAYA aur JARVIS",
      Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
  }
}

fun phaseColor(): Color = when (Voice.phase.value) {
  "Listening" -> Color(0xFF00E676)
  "Thinking" -> Color(0xFFFFD54F)
  "Speaking" -> Color(0xFF00E5FF)
  "Error" -> Color(0xFFFF5252)
  "Paused" -> Color(0xFFFFAB40)
  else -> Color(0xFF9E9E9E)
}

fun phaseLabel(): String = when (Voice.phase.value) {
  "Listening" -> "🔴 Live — Listening... sun rahi hoon"
  "Thinking" -> "🤔 Thinking... soch rahi hoon"
  "Speaking" -> "🔊 Speaking... bol rahi hoon"
  "Paused" -> "⏸️ Paused — \"resume\" bolo"
  "Error" -> "⚠️ Error — neeche dekho"
  else -> "⚪ Live band hai"
}

@Composable
fun MicButton(start: () -> Unit) {
  Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Box(Modifier.size(92.dp).clip(CircleShape)
      .background(Brush.radialGradient(listOf(Color(0xFF3A1280), Color(0xFF0A0618))))
      .border(3.dp, Brush.sweepGradient(listOf(Color(0xFFFF2D9B), Color(0xFF00E5FF), Color(0xFFFF2D9B))), CircleShape)
      .clickable { start() }, contentAlignment = Alignment.Center) {
      Text(if (Voice.live.value) "🔴" else "🎙️", style = MaterialTheme.typography.displaySmall)
    }
    OutlinedButton(start, shape = RoundedCornerShape(50)) {
      Text(if (Voice.live.value) "🔴 Live chal raha hai" else "🔴 Live Voice Chalu Karo")
    }
    Text("Ek baar dabao, phir bina dabaye baat hoti rahegi", color = Color(0xFFCFC4FF), textAlign = TextAlign.Center)
  }
}

@Composable
fun Home(chat: List<Pair<String, String>>, go: (String) -> Unit, ask: (String) -> Unit, start: () -> Unit) {
  NeonTitle(go)
  Box {
    DuoPhoto(430.dp)
    Card(Modifier.padding(12.dp).fillMaxWidth(0.78f), shape = RoundedCornerShape(20.dp),
      border = BorderStroke(1.dp, Color(0xFF00E5FF)),
      colors = CardDefaults.cardColors(Color(0xCC0D0820))) {
      Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("🎙️"); Spacer(Modifier.width(10.dp))
        Column {
          Row { Text("MAYA", color = Color(0xFFFF2D9B), fontWeight = FontWeight.Bold)
            Text(" + ", color = Color.White); Text("JARVIS", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold) }
          Text(phaseLabel(), color = phaseColor(), fontWeight = FontWeight.Bold)
          Text(Voice.status.value.take(120), color = Color.White, maxLines = 3)
        }
      }
    }
  }
  Waveform()
  Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { MicButton(start) }
  Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Tile("💬", "Chat", Modifier.weight(1f)) { go("Chat") }
    Tile("🕘", "History", Modifier.weight(1f)) { go("History") }
    Tile("⚙️", "Settings", Modifier.weight(1f)) { go("Settings") }
  }
  Text("Recent Activity", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, color = Color.White)
  chat.filter { it.first == "user" }.takeLast(3).reversed().forEach { m ->
    OutlinedCard({ go("Chat") }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) { Text(m.second, Modifier.padding(16.dp), maxLines = 2) }
  }
  if (chat.isEmpty()) Text("Abhi koi chat nahi hai. Mic dabakar bolo.", color = Color(0xFFCFC4FF))
}

@Composable
fun AppControl() {
  val ctx = LocalContext.current
  var status by remember { mutableStateOf("") }
  Section("APP CONTROL") {
    listOf("▶️ YouTube" to "com.google.android.youtube", "💬 WhatsApp" to "com.whatsapp",
      "🌐 Chrome" to "com.android.chrome", "📸 Instagram" to "com.instagram.android",
      "🛍️ Play Store" to "com.android.vending", "👥 Facebook" to "com.facebook.katana").forEach { (label, pkg) ->
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = Color.White)
        Button({
          val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
          if (i != null) { ctx.startActivity(i); status = "$label khul raha hai" } else status = "$label is phone me nahi mila"
        }, shape = RoundedCornerShape(50)) { Text("Open") }
      }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("📷 Camera", Modifier.weight(1f), color = Color.White)
      Button({ try { ctx.startActivity(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)); status = "Camera khul raha hai" } catch (e: Exception) { status = "Camera nahi khula" } }, shape = RoundedCornerShape(50)) { Text("Open") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("🖼️ Gallery", Modifier.weight(1f), color = Color.White)
      Button({ try { ctx.startActivity(Intent(Intent.ACTION_VIEW).setType("image/*")); status = "Gallery khul rahi hai" } catch (e: Exception) { status = "Gallery nahi khuli" } }, shape = RoundedCornerShape(50)) { Text("Open") }
    }
    if (status.isNotEmpty()) Text(status, color = Color(0xFF00E676))
  }
}

@Composable
fun PhoneControl() {
  val ctx = LocalContext.current
  var status by remember { mutableStateOf("") }
  Section("PHONE CONTROL — Voice Command Ready") {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Tile("🌙", "Screen Off", Modifier.weight(1f)) { status = Ctl.me?.run("screen off") ?: "Pehle Accessibility chaloo karo" }
      Tile("☀️", "Screen On", Modifier.weight(1f)) { status = try {
        @Suppress("DEPRECATION") ctx.getSystemService(android.os.PowerManager::class.java)
          .newWakeLock(android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK or android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP, "mj:on").acquire(5000)
        "Screen on karne ki koshish ki. Lock PIN app nahi khol sakta."
      } catch (e: Exception) { "Screen on ke liye power button dabao" } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Tile("🔄", "Restart", Modifier.weight(1f)) { status = Ctl.me?.run("power menu") ?: "Pehle Accessibility chaloo karo" }
      Tile("⏻", "Power Off", Modifier.weight(1f)) { status = Ctl.me?.run("power menu") ?: "Pehle Accessibility chaloo karo" }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Tile("⬅️", "Back", Modifier.weight(1f)) { status = Ctl.me?.run("back") ?: "Pehle Accessibility chaloo karo" }
      Tile("🏠", "Home", Modifier.weight(1f)) { status = Ctl.me?.run("home") ?: "Pehle Accessibility chaloo karo" }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Tile("👆", "Autoclick Chalu", Modifier.weight(1f)) { status = Ctl.me?.autoclick(true) ?: "Pehle Accessibility chaloo karo" }
      Tile("✋", "Autoclick Band", Modifier.weight(1f)) { status = Ctl.me?.autoclick(false) ?: "Pehle Accessibility chaloo karo" }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Tile("🗂️", "Recent Apps", Modifier.weight(1f)) { status = Ctl.me?.run("recents") ?: "Pehle Accessibility chaloo karo" }
      Tile("📸", "Screenshot", Modifier.weight(1f)) { status = Ctl.me?.run("screenshot") ?: "Pehle Accessibility chaloo karo" }
    }
    Text("Restart/Power Off direct nahi hota, power menu khulega, wahan aap khud chuno.", color = Color(0xFFCFC4FF))
    if (status.isNotEmpty()) Text(status, color = Color(0xFF00E676))
  }
}


@Composable
fun Talk(chat: List<Pair<String, String>>, start: () -> Unit, stop: () -> Unit) {
  Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
    NeonTitle {}
    DuoPhoto(320.dp)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
      border = BorderStroke(2.dp, phaseColor()),
      colors = CardDefaults.cardColors(Color(0xFF0D0820))) {
      Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(phaseLabel(), color = phaseColor(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Waveform()
        if (Voice.heardText.value.isNotEmpty())
          Text("Boss: ${Voice.heardText.value}", color = Color(0xFFCFC4FF), textAlign = TextAlign.Center)
        Text(Voice.status.value.take(300), textAlign = TextAlign.Center, color = Color.White)
        Text("Bolte time beech me bologe to ruk kar sunegi. Headphone me aur saaf chalega.",
          color = Color(0xFFCFC4FF), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
      }
    }
    if (Voice.live.value) {
      Button(stop, Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C))) {
        Text("✕ Live Band Karo", fontWeight = FontWeight.Bold)
      }
      Text("Back dabane par bhi live background me chalta rahega. Band karne ke liye upar wala button ya notification me \"बंद करें\" dabao, ya bolo \"live band karo\".",
        color = Color(0xFFCFC4FF), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    } else {
      MicButton(start)
    }
  }
}

@Composable
fun Section(label: String, content: @Composable ColumnScope.() -> Unit) {
  Text(label, Modifier.padding(start = 4.dp, top = 12.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = .6f))
  Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.secondaryContainer)) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
  }
}

@Composable
fun Waveform() {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
    listOf(8, 18, 30, 14, 38, 22, 44, 18, 34, 12, 28, 40, 16, 26, 10).forEachIndexed { i, h ->
      Box(Modifier.width(4.dp).height(h.dp).clip(RoundedCornerShape(50))
        .background(if (i % 2 == 0) Color(0xFFFF2D9B) else Color(0xFF00E5FF)))
      Spacer(Modifier.width(5.dp))
    }
  }
}

@Composable
fun MenuRow(icon: String, label: String, sub: String = "", click: () -> Unit) {
  Card(click, Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
    border = BorderStroke(1.dp, Color(0xFF3A1280)),
    colors = CardDefaults.cardColors(Color(0xFF0D0820))) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(icon); Spacer(Modifier.width(14.dp))
      Column(Modifier.weight(1f)) {
        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold)
        if (sub.isNotEmpty()) Text(sub, color = Color(0xFFCFC4FF), style = MaterialTheme.typography.bodySmall)
      }
      Text("›", color = Color(0xFFCFC4FF), style = MaterialTheme.typography.titleLarge)
    }
  }
}

@Composable
fun ScreenTitle(icon: String, label: String, sub: String = "") {
  Column {
    Text("$icon $label", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
    if (sub.isNotEmpty()) Text(sub, color = Color(0xFF00E5FF))
  }
}
