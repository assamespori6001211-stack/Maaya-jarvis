package com.mayajarvis
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@Composable
fun Header(who: String) {
  val c = MaterialTheme.colorScheme
  if (who == "MAYA") Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    Surface(Modifier.size(96.dp), shape = CircleShape, color = c.primaryContainer) { Box(contentAlignment = Alignment.Center) { Text("♥", style = MaterialTheme.typography.displayMedium) } }
    Text("MAYA", style = MaterialTheme.typography.headlineMedium, color = c.primary)
  } else Surface(Modifier.fillMaxWidth(), shape = CutCornerShape(16.dp), border = BorderStroke(2.dp, c.primary)) {
    Text("> JARVIS ONLINE_", Modifier.padding(20.dp), color = c.primary, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleLarge)
  }
}

@Composable
fun Messages(chat: List<Pair<String, String>>) {
  val c = MaterialTheme.colorScheme
  chat.asReversed().forEach { (role, text) ->
    val user = role == "user"
    if (Voice.persona.value == "MAYA") Box(Modifier.fillMaxWidth(), contentAlignment = if (user) Alignment.CenterEnd else Alignment.CenterStart) {
      Surface(Modifier.fillMaxWidth(0.85f), shape = RoundedCornerShape(24.dp), color = if (user) c.secondaryContainer else c.primaryContainer) { Text(text, Modifier.padding(12.dp)) }
    } else Surface(Modifier.fillMaxWidth(), shape = CutCornerShape(8.dp), border = BorderStroke(1.dp, if (user) c.outline else c.primary)) {
      Text("${if (user) "YOU" else role}> $text", Modifier.padding(10.dp), fontFamily = FontFamily.Monospace)
    }
  }
}
