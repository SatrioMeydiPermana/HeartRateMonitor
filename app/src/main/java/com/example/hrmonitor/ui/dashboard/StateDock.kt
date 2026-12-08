package com.example.hrmonitor.ui.dashboard

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hrmonitor.domain.HeartRateState
import com.example.hrmonitor.ui.components.glass
import com.example.hrmonitor.ui.theme.Orange
import com.example.hrmonitor.ui.theme.OrangeLight
import com.example.hrmonitor.ui.theme.TextSecondary

private val DockStates = HeartRateState.entries.filter { it != HeartRateState.DANGER }

private fun HeartRateState.emoji() = when (this) {
    HeartRateState.NORMAL -> "🙂"
    HeartRateState.EXERCISE -> "🏃"
    HeartRateState.DANGER -> "⚠️"
}

@Composable
fun StateDock(current: HeartRateState?, modifier: Modifier = Modifier) {
    val idx = DockStates.indexOf(current)

    BoxWithConstraints(modifier.fillMaxWidth().glass(CircleShape, .08f).padding(6.dp)) {
        val itemW = maxWidth / DockStates.size
        val x by animateDpAsState(
            if (idx >= 0) itemW * idx else 0.dp,
            spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow), label = "dockX"
        )
        val a by animateFloatAsState(if (idx >= 0) 1f else 0f, label = "dockAlpha")

        Box(
            Modifier
                .offset { IntOffset(x.roundToPx(), 0) }
                .width(itemW).height(62.dp)
                .graphicsLayer { alpha = a }
                .shadow(14.dp, RoundedCornerShape(30.dp), ambientColor = Orange, spotColor = Orange)
                .background(Brush.verticalGradient(listOf(OrangeLight, Orange)), RoundedCornerShape(30.dp))
        )
        Row {
            DockStates.forEachIndexed { i, s ->
                val active = i == idx
                val scale by animateFloatAsState(
                    if (active) 1.18f else 1f,
                    spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), label = "emoji"
                )
                Column(
                    Modifier.width(itemW).height(62.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        s.emoji(), fontSize = 22.sp,
                        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        s.label, fontSize = 10.5.sp, maxLines = 1,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) Color.Black else TextSecondary
                    )
                }
            }
        }
    }
}
