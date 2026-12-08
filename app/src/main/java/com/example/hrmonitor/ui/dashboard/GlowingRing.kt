package com.example.hrmonitor.ui.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hrmonitor.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GlowingRing(
    bpm: Int,
    maxHr: Int?,
    danger: Boolean,
    modifier: Modifier = Modifier,
    diameter: Dp = 260.dp
) {
    val transition = rememberInfiniteTransition(label = "ring")
    val halfBeatMs = if (bpm > 0) (30_000 / bpm).coerceIn(150, 1000) else 900
    val pulse by transition.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(halfBeatMs, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val progress by animateFloatAsState(
        targetValue = if (bpm > 0 && maxHr != null) (bpm / maxHr.toFloat()).coerceIn(0f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
        label = "progress"
    )
    val glow by animateColorAsState(if (danger) DangerRed else Orange, tween(600), label = "glow")
    val c0 = if (danger) Color(0xFFFF8A80) else OrangeDeep
    val c1 = if (danger) DangerRed else Orange
    val c2 = if (danger) Color(0xFFFF5252) else OrangeLight

    Box(modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val stroke = 15.dp.toPx()
            val radius = (this.size.minDimension - stroke * 3.2f) / 2f
            val tl = Offset(c.x - radius, c.y - radius)
            val sz = Size(radius * 2, radius * 2)

            drawCircle(
                brush = Brush.radialGradient(
                    listOf(glow.copy(alpha = .20f + .20f * pulse), Color.Transparent),
                    center = c, radius = radius * 1.6f
                ),
                radius = radius * 1.6f, center = c
            )
            drawCircle(Color.White.copy(alpha = .08f), radius = radius, center = c, style = Stroke(stroke))

            if (progress > 0.002f) {
                val sweep = 360f * progress
                val stops = arrayOf(
                    0f to c0,
                    (progress * 0.6f).coerceAtLeast(0.001f) to c1,
                    progress.coerceAtLeast(0.002f) to c2,
                    1f to c2
                )
                val brush = Brush.sweepGradient(*stops, center = c)
                rotate(-90f, pivot = c) {
                    for (i in 4 downTo 1) {
                        drawArc(
                            brush = brush, startAngle = 0f, sweepAngle = sweep, useCenter = false,
                            topLeft = tl, size = sz, alpha = .05f * (5 - i),
                            style = Stroke(stroke + i * 9.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    drawArc(
                        brush = brush, startAngle = 0f, sweepAngle = sweep, useCenter = false,
                        topLeft = tl, size = sz, style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
                val rad = (-90f + sweep) * (PI / 180.0)
                val tip = Offset(c.x + radius * cos(rad).toFloat(), c.y + radius * sin(rad).toFloat())
                drawCircle(glow.copy(alpha = .35f), radius = 13.dp.toPx(), center = tip)
                drawCircle(Color.White, radius = 5.dp.toPx(), center = tip)
            }

            for (p in listOf(0.5f, 0.6f, 0.7f, 0.8f, 0.9f)) {
                val a = (-90f + 360f * p) * (PI / 180.0)
                val pos = Offset(c.x + radius * cos(a).toFloat(), c.y + radius * sin(a).toFloat())
                drawCircle(
                    if (progress >= p) Color.Black.copy(alpha = .45f) else Color.White.copy(alpha = .35f),
                    radius = 2.2.dp.toPx(), center = pos
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (bpm > 0) bpm.toString() else "--",
                style = TextStyle(
                    brush = Brush.verticalGradient(listOf(Color.White, if (danger) DangerRed else OrangeLight)),
                    fontSize = (diameter.value * 0.30f).sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-2).sp
                )
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Favorite, contentDescription = null,
                    tint = if (danger) DangerRed else Orange,
                    modifier = Modifier.size(14.dp).graphicsLayer {
                        val s = 0.9f + 0.25f * pulse
                        scaleX = s; scaleY = s
                    }
                )
                Spacer(Modifier.width(6.dp))
                Text("BPM", fontSize = 13.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Medium, color = TextSecondary)
            }
        }
    }
}
