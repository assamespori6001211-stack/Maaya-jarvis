package com.mayajarvis
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun Avatar(size: androidx.compose.ui.unit.Dp) {
  Image(androidx.compose.ui.res.painterResource(R.drawable.duo), "Maya",
    Modifier.size(size).clip(CircleShape).border(2.dp, Color(0xFFFF2D9B), CircleShape),
    contentScale = androidx.compose.ui.layout.ContentScale.Crop)
}

@Composable
fun ChatHeader(who: String, back: () -> Unit) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    TextButton(back) { Text("←", color = Color.White, style = MaterialTheme.typography.headlineSmall) }
    Text(if (who == "MAYA") "👑" else "🔷")
    Spacer(Modifier.width(6.dp))
    Column(Modifier.weight(1f)) {
      Text(if (who == "MAYA") "Maya" else "Jarvis", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
      Text("● Online", color = Color(0xFF00E676))
    }
    Avatar(44.dp)
  }
}

@Composable
fun Messages(chat: List<Pair<String, String>>) {
  chat.forEach { (role, text) ->
    val user = role == "user"
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (user) Arrangement.End else Arrangement.Start,
      verticalAlignment = Alignment.Top) {
      if (!user) { Avatar(38.dp); Spacer(Modifier.width(8.dp)) }
      Box(Modifier.fillMaxWidth(0.82f)
        .background(
          if (user) Brush.horizontalGradient(listOf(Color(0xFF3A1280), Color(0xFF5E17EB)))
          else Brush.horizontalGradient(listOf(Color(0xFF101A3A), Color(0xFF1B0F3D))),
          RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp,
            bottomStart = if (user) 20.dp else 4.dp, bottomEnd = if (user) 4.dp else 20.dp))
        .border(1.dp, if (user) Color(0xFF7C4DFF) else Color(0xFF2B4BFF),
          RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp,
            bottomStart = if (user) 20.dp else 4.dp, bottomEnd = if (user) 4.dp else 20.dp))
        .padding(14.dp)) {
        Column {
          if (user) Text("👤 Boss", color = Color(0xFFCFC4FF), style = MaterialTheme.typography.labelMedium)
          Text(text, color = Color.White)
        }
      }
    }
  }
}
