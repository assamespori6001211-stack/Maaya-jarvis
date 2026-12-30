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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

fun scheme(who: String, dark: Boolean): ColorScheme {
  val p = if (who == "MAYA") Color(0xFFD96BFF) else Color(0xFF8B7CFF)
  return if (dark) darkColorScheme(primary = p, onPrimary = Color.White, background = Color(0xFF0B0612), surface = Color(0xFF0B0612),
    onSurface = Color(0xFFEDE7F6), primaryContainer = Color(0xFF2A1248), secondaryContainer = Color(0xFF1C1030))
  else lightColorScheme(primary = Color(0xFF6A1B9A))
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
fun Home(chat: List<Pair<String, String>>, go: (String) -> Unit, ask: (String) -> Unit) {
  Title("नमस्ते 👋")
  Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Tile("💬", "Chat करें", Modifier.weight(1f)) { go("Chat") }
    Tile("🎙️", "बात करें", Modifier.weight(1f)) { go("Voice") }
  }
  Text("Categories", fontFamily = FontFamily.Serif, style = MaterialTheme.typography.titleLarge)
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    listOf("📈" to "Market", "💜" to "Wellness", "💻" to "Coding", "💼" to "Business").forEach { (i, n) ->
      Tile(i, n, Modifier.weight(1f)) { ask("$n के बारे में मेरी मदद करो। पहले पूछो कि मुझे क्या जानना है।") }
    }
  }
  Text("Recent Activity", fontFamily = FontFamily.Serif, style = MaterialTheme.typography.titleLarge)
  chat.filter { it.first == "user" }.takeLast(3).reversed().forEach { m ->
    OutlinedCard({ go("Chat") }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) { Text(m.second, Modifier.padding(16.dp), maxLines = 2) }
  }
}

@Composable
fun Talk(chat: List<Pair<String, String>>, start: () -> Unit, stop: () -> Unit) {
  Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
    Title(Voice.persona.value)
    Image(androidx.compose.ui.res.painterResource(R.drawable.duo), "MAYA और JARVIS", Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)), contentScale = androidx.compose.ui.layout.ContentScale.FillWidth)
    Text("Tap to talk or say \"Maya\" / \"Jarvis\"")
    Title(chat.lastOrNull()?.second?.take(160) ?: "\"Maya\" या \"Jarvis\" बोलें")
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
      FilledIconButton(start, Modifier.size(80.dp)) { Text("🎙️", style = MaterialTheme.typography.headlineMedium) }
      FilledTonalIconButton(stop, Modifier.size(80.dp)) { Text("✕", style = MaterialTheme.typography.headlineMedium) }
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
