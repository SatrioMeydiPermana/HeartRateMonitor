package com.example.hrmonitor.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hrmonitor.ui.theme.Orange
import com.example.hrmonitor.ui.theme.OrangeDeep
import com.example.hrmonitor.ui.theme.OrangeLight
import com.example.hrmonitor.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AnimatedSplash(onFinished: () -> Unit) {
    val reveal = remember { Animatable(0f) }
    val sweep = remember { Animatable(0f) }
    val heart = remember { Animatable(0.4f) }
    val textAlpha = remember { Animatable(0f) }

    val beatT = rememberInfiniteTransition(label = "beat")
    val beat by beatT.animateFloat(
        1f, 1.12f,
        infiniteRepeatable(tween(430, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "beat"
    )

    LaunchedEffect(Unit) {
        launch { reveal.animateTo(1f, tween(1300)) }
        launch { sweep.animateTo(360f, tween(1400, easing = FastOutSlowInEasing)) }
        launch { heart.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow)) }
        delay(500)
        textAlpha.animateTo(1f, tween(700))
        delay(900)
        onFinished()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .drawBehind {
                val r = reveal.value
                drawRect(
                    Brush.radialGradient(
                        listOf(Orange.copy(alpha = .38f * r), Color.Transparent),
                        center = Offset(size.width / 2, size.height * .45f),
                        radius = size.width * 1.1f * r + 1f
                    )
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(160.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 5.dp.toPx()
                    val tl = Offset(stroke * 2, stroke * 2)
                    val sz = Size(this.size.width - stroke * 4, this.size.height - stroke * 4)
                    val brush = Brush.sweepGradient(
                        listOf(OrangeDeep, Orange, OrangeLight, Orange, OrangeDeep),
                        center = center
                    )
                    rotate(-90f, pivot = center) {
                        for (i in 3 downTo 1) {
                            drawArc(
                                brush, 0f, sweep.value, false, tl, sz,
                                alpha = .08f * (4 - i),
                                style = Stroke(stroke + i * 7.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                        drawArc(brush, 0f, sweep.value, false, tl, sz, style = Stroke(stroke, cap = StrokeCap.Round))
                    }
                }
                Icon(
                    Icons.Default.Favorite, contentDescription = null, tint = Orange,
                    modifier = Modifier.size(64.dp).graphicsLayer {
                        val s = heart.value * beat
                        scaleX = s; scaleY = s
                    }
                )
            }
            Spacer(Modifier.height(30.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha.value
                    translationY = (1f - textAlpha.value) * 28.dp.toPx()
                }
            ) {
                Text(
                    "HR Monitor",
                    style = TextStyle(
                        brush = Brush.horizontalGradient(listOf(OrangeLight, Orange)),
                        fontSize = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp
                    )
                )
                Spacer(Modifier.height(6.dp))
                Text("Pantau detak jantungmu, real-time", fontSize = 14.sp, color = TextSecondary)
            }
        }
    }
}
