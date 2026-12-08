package com.example.hrmonitor.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hrmonitor.ui.theme.DangerRed
import com.example.hrmonitor.ui.theme.Orange
import com.example.hrmonitor.ui.theme.OrangeLight
import com.example.hrmonitor.ui.theme.TextSecondary

fun Modifier.glass(shape: Shape = CircleShape, alpha: Float = 0.07f): Modifier = this
    .clip(shape)
    .background(Color.White.copy(alpha = alpha), shape)
    .border(
        0.8.dp,
        Brush.verticalGradient(listOf(Color.White.copy(alpha = .28f), Color.White.copy(alpha = .03f))),
        shape
    )

@Composable
fun AmbientBackground(
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val t = rememberInfiniteTransition(label = "ambient")
    val drift by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse),
        label = "drift"
    )
    val glow by animateColorAsState(if (danger) DangerRed else Orange, tween(800), label = "glow")

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            .drawBehind {
                val w = size.width
                val h = size.height
                drawRect(
                    Brush.radialGradient(
                        listOf(glow.copy(alpha = .32f), Color.Transparent),
                        center = Offset(w * (.3f + .4f * drift), h * .17f),
                        radius = w * 1.0f
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(glow.copy(alpha = .15f), Color.Transparent),
                        center = Offset(w * (.95f - .5f * drift), h * .85f),
                        radius = w * .85f
                    )
                )
            },
        content = content
    )
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    loading: Boolean = false,
    enabled: Boolean = true
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.94f else 1f,
        spring(dampingRatio = 0.5f, stiffness = 500f), label = "press"
    )
    val base = if (filled)
        Modifier
            .shadow(18.dp, CircleShape, ambientColor = Orange, spotColor = Orange)
            .background(Brush.horizontalGradient(listOf(OrangeLight, Orange)), CircleShape)
    else Modifier.glass(CircleShape, .08f)

    Box(
        modifier
            .height(54.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(base)
            .clickable(
                interactionSource = interaction, indication = null,
                enabled = enabled && !loading, onClick = onClick
            )
            .padding(horizontal = 36.dp),
        contentAlignment = Alignment.Center
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = Color.Black, strokeWidth = 2.5.dp)
        else Text(
            text, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            color = if (filled) Color.Black else Orange
        )
    }
}

@Composable
fun SegmentedPill(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.glass(CircleShape, .08f).padding(4.dp)) {
        val itemW = maxWidth / options.size
        val x by animateDpAsState(
            itemW * selected,
            spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "seg"
        )
        Box(
            Modifier
                .offset { IntOffset(x.roundToPx(), 0) }
                .width(itemW).height(40.dp)
                .background(Brush.horizontalGradient(listOf(OrangeLight, Orange)), CircleShape)
        )
        Row {
            options.forEachIndexed { i, label ->
                Box(
                    Modifier
                        .width(itemW).height(40.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        color = if (i == selected) Color.Black else TextSecondary
                    )
                }
            }
        }
    }
}
