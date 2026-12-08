package com.example.hrmonitor.ui.dashboard

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hrmonitor.data.ble.BleState
import com.example.hrmonitor.domain.HeartRateState
import com.example.hrmonitor.ui.components.Avatar
import com.example.hrmonitor.ui.components.PillButton
import com.example.hrmonitor.ui.components.glass
import com.example.hrmonitor.ui.theme.*

private fun blePermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 31)
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)

@Composable
fun DashboardScreen(vm: DashboardViewModel, onOpenProfile: () -> Unit, onSignedOut: () -> Unit) {
    val context = LocalContext.current
    val bpm by vm.bpm.collectAsStateWithLifecycle()
    val state by vm.heartRateState.collectAsStateWithLifecycle()
    val ble by vm.bleState.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val maxHr by vm.maxHr.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val dangerAlert by vm.dangerAlert.collectAsStateWithLifecycle()

    val danger = state == HeartRateState.DANGER
    val connected = ble is BleState.Connected
    val busy = ble is BleState.Scanning || ble is BleState.Connecting

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result -> if (result.values.all { it }) vm.connect() }

    fun onConnectClick() {
        if (connected || busy) { vm.disconnect(); return }
        val granted = blePermissions().all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        if (granted) vm.connect() else permissionLauncher.launch(blePermissions())
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.clearMessage() } }

    dangerAlert?.let { DangerAlertDialog(it, onDismiss = vm::dismissDangerAlert) }

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
            val ringSize = (maxHeight * 0.33f).coerceIn(190.dp, 280.dp)

            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                // ---- Header ----
                Header(
                    name = profile?.fullName?.trim()?.substringBefore(' ').orEmpty(),
                    avatarUrl = profile?.avatarUrl,
                    onProfile = onOpenProfile,
                    onSignOut = { vm.signOut(onSignedOut) },
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                Spacer(Modifier.height(6.dp))
                StatusPill(ble)

                Spacer(Modifier.weight(0.6f))

                // ---- Ring ----
                GlowingRing(bpm = bpm, maxHr = maxHr, danger = danger, diameter = ringSize)

                Spacer(Modifier.height(14.dp))

                // ---- State label ----
                AnimatedContent(
                    targetState = state,
                    transitionSpec = {
                        (fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 3 }) togetherWith
                            (fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 3 })
                    },
                    label = "stateLabel"
                ) { s ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            s?.label ?: "Menunggu data",
                            fontSize = 30.sp, fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.5).sp,
                            color = if (s == HeartRateState.DANGER) DangerRed else Color.White
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            when {
                                s == HeartRateState.DANGER -> "Zona bahaya — kurangi aktivitas"
                                s != null && profile != null -> "Zona ${s.zoneText(profile!!.age)}"
                                else -> "🫀🫀🫀"
                            },
                            fontSize = 13.sp,
                            color = if (s == HeartRateState.DANGER) DangerRed.copy(alpha = .9f) else TextSecondary
                        )
                    }
                }

                Spacer(Modifier.weight(0.5f))

                // ---- ECG (tanpa kotak, melayang) ----
                LiveLabel(connected, Modifier.padding(horizontal = 28.dp).align(Alignment.Start))
                EcgChart(vm.chartProducer, Modifier.fillMaxWidth().height(100.dp))

                Spacer(Modifier.weight(0.4f))

                // ---- Tombol ----
                PillButton(
                    text = when {
                        connected -> "Putuskan"
                        busy -> "Batalkan"
                        else -> "Hubungkan sensor"
                    },
                    filled = !(connected || busy),
                    onClick = ::onConnectClick
                )

                Spacer(Modifier.height(16.dp))

                // ---- Dock state ----
                StateDock(
                    current = state,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
                Spacer(Modifier.height(10.dp))
            }

            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
        }
    }
}

@Composable
private fun Header(
    name: String, avatarUrl: String?, onProfile: () -> Unit, onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menu by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Halo,", fontSize = 15.sp, color = TextSecondary)
            Text(
                if (name.isBlank()) "—" else name,
                fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp,
                color = Color.White, maxLines = 1
            )
        }
        Box {
            Avatar(
                avatarUrl, name, 46.dp,
                Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { menu = true }
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Profil") }, onClick = { menu = false; onProfile() })
                DropdownMenuItem(text = { Text("Keluar") }, onClick = { menu = false; onSignOut() })
            }
        }
    }
}

@Composable
private fun StatusPill(ble: BleState) {
    val t = rememberInfiniteTransition(label = "dot")
    val blink by t.animateFloat(
        0.3f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "blink"
    )
    val dotColor = when (ble) {
        BleState.Connected -> Orange
        BleState.Scanning, BleState.Connecting -> OrangeLight
        is BleState.Error -> DangerRed
        BleState.Idle -> Color.Gray
    }
    val animated = ble is BleState.Connected || ble is BleState.Scanning || ble is BleState.Connecting
    Row(
        Modifier.glass(CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(8.dp)
                .graphicsLayer { alpha = if (animated) blink else 1f }
                .background(dotColor, CircleShape)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            bleStatusText(ble), fontSize = 12.sp, maxLines = 1,
            color = if (ble is BleState.Error) DangerRed else Color.White.copy(alpha = .85f)
        )
    }
}

@Composable
private fun LiveLabel(active: Boolean, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "live")
    val blink by t.animateFloat(
        0.25f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "liveBlink"
    )
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(6.dp)
                .graphicsLayer { alpha = if (active) blink else .4f }
                .background(if (active) Orange else Color.Gray, CircleShape)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "LIVE ECG", fontSize = 11.sp, letterSpacing = 2.5.sp, fontWeight = FontWeight.SemiBold,
            color = if (active) Orange else TextSecondary
        )
    }
}

private fun bleStatusText(s: BleState) = when (s) {
    BleState.Idle -> "Sensor belum terhubung"
    BleState.Scanning -> "Mencari sensor…"
    BleState.Connecting -> "Menghubungkan…"
    BleState.Connected -> "Terhubung"
    is BleState.Error -> s.message
}
