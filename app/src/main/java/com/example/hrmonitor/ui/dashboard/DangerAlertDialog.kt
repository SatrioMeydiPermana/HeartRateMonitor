package com.example.hrmonitor.ui.dashboard

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hrmonitor.domain.HeartRateState
import com.example.hrmonitor.ui.theme.DangerRed
import com.example.hrmonitor.ui.theme.Orange
import com.example.hrmonitor.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun DangerAlertDialog(alert: DangerAlertUi, onDismiss: () -> Unit) {
    val threshold = (alert.maxHr * HeartRateState.DANGER.fromPct / 100.0).roundToInt()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1A),
        shape = RoundedCornerShape(28.dp),
        title = {
            Text("Zona berbahaya", color = DangerRed, fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                Text(
                    "Detak jantungmu ${alert.bpm} BPM berada di zona berbahaya (> $threshold BPM). " +
                        "Sebaiknya istirahat sejenak dan atur napas.",
                    color = Color.White, fontSize = 15.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    if (alert.contactName != null)
                        "Jika kondisi ini bertahan 1,5 menit, pesan peringatan akan dikirim otomatis ke ${alert.contactName} lewat WhatsApp."
                    else
                        "Kontak darurat belum diatur, jadi pesan otomatis tidak akan terkirim.",
                    color = Color.White.copy(alpha = .85f), fontSize = 13.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Prototipe pemantauan/peringatan dini, bukan alat diagnosis medis.",
                    color = TextSecondary, fontSize = 12.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Mengerti", color = Orange, fontWeight = FontWeight.Bold)
            }
        }
    )
}
