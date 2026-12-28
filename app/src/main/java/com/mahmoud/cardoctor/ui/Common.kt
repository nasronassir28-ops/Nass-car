package com.mahmoud.cardoctor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF0E1116)
val CardBg = Color(0xFF181D26)
val Accent = Color(0xFF35D0BA)
val Muted = Color(0xFF9AA4B2)
val Good = Color(0xFF4ADE80)
val Warn = Color(0xFFFBBF24)
val Bad = Color(0xFFF87171)

val Scheme = darkColorScheme(
    primary = Accent, onPrimary = Color(0xFF04211D),
    background = Bg, onBackground = Color(0xFFE8ECF2),
    surface = CardBg, onSurface = Color(0xFFE8ECF2),
    surfaceVariant = Color(0xFF222936), onSurfaceVariant = Muted,
    secondaryContainer = Color(0xFF1E3D39), onSecondaryContainer = Color(0xFFD6FFF8),
)

fun severityColor(s: Int): Color = when (s) { 3 -> Bad; 2 -> Warn; else -> Accent }

@Composable
fun Page(content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun Panel(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    var m = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CardBg)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(modifier = m.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
}

@Composable
fun Title(text: String, color: Color = Color.Unspecified) {
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = color)
}

@Composable
fun Note(text: String, color: Color = Muted) {
    Text(text, fontSize = 14.sp, color = color, lineHeight = 21.sp)
}

@Composable
fun Heading(text: String) {
    Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun Bullets(title: String, items: List<String>) {
    if (items.isEmpty()) return
    Text(title, fontWeight = FontWeight.Bold, color = Accent, fontSize = 14.sp)
    items.forEachIndexed { i, s -> Text("${i + 1}. $s", fontSize = 14.sp, lineHeight = 21.sp) }
}
