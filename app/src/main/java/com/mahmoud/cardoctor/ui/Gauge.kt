package com.mahmoud.cardoctor.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** عدّاد دائري على شكل عدّادات السيارة */
@Composable
fun Gauge(value: Double, max: Double, text: String, unit: String, label: String, color: Color, modifier: Modifier = Modifier) {
    val fraction by animateFloatAsState((value / max).toFloat().coerceIn(0f, 1f), label = "gauge")
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(CardBg).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                val w = size.minDimension * 0.09f
                val arc = Size(size.width - w, size.height - w)
                val at = Offset(w / 2, w / 2)
                drawArc(Color(0xFF2A3341), 135f, 270f, false, at, arc, style = Stroke(w, cap = StrokeCap.Round))
                drawArc(color, 135f, 270f * fraction, false, at, arc, style = Stroke(w, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(unit, fontSize = 12.sp, color = Muted)
            }
        }
        Text(label, fontSize = 13.sp, color = Muted)
    }
}

/** مربّع في الشاشة الرئيسية */
@Composable
fun Tile(icon: ImageVector, title: String, subtitle: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(color.copy(alpha = 0.22f), CardBg)))
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color)
        Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 10.dp))
        Text(subtitle, fontSize = 12.sp, color = Muted, minLines = 2)
    }
}
