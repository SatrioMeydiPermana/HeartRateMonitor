package com.example.hrmonitor.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hrmonitor.domain.HeartRateState
import com.example.hrmonitor.ui.components.*
import com.example.hrmonitor.ui.theme.Orange
import com.example.hrmonitor.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.Period

@Composable
fun ProfileScreen(vm: ProfileViewModel, onBack: () -> Unit, onSignOut: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val f = ui.form
    val context = LocalContext.current

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.uploadAvatar { AvatarProcessor.toJpeg(context.contentResolver, uri) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        ScreenTitle("Profil", "Atur data dirimu", trailing = { SmallPill("Kembali", onBack) })

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(8.dp))
            Box(contentAlignment = Alignment.Center) {
                Avatar(ui.avatarUrl, f.fullName, 112.dp)
                if (ui.uploadingAvatar) CircularProgressIndicator(Modifier.size(32.dp), color = Orange, strokeWidth = 3.dp)
            }
            Spacer(Modifier.height(12.dp))
            SmallPill(
                "Ganti foto",
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                accent = true, enabled = !ui.uploadingAvatar
            )
            Spacer(Modifier.height(22.dp))

            Field("Nama lengkap") { GlassField(f.fullName, { v -> vm.edit { it.copy(fullName = v) } }, "Nama lengkap") }
            Field("Username") {
                GlassField(
                    f.username,
                    { v -> vm.edit { it.copy(username = v.filter { c -> c.isLetterOrDigit() || c == '_' }.lowercase().take(20)) } },
                    "username", prefix = "@"
                )
            }
            Field("Tanggal lahir") {
                DateField(
                    f.birthDate, { d -> vm.edit { it.copy(birthDate = d) } },
                    "Pilih tanggal lahir", maxDate = LocalDate.now(), maxYear = LocalDate.now().year
                )
                val age = f.birthDate?.let { Period.between(it, LocalDate.now()).years }
                Text(
                    if (age != null) "Umur kamu ${age} tahun · Max HR ${HeartRateState.maxHr(age)} bpm (dipakai klasifikasi, otomatis ikut berubah saat ulang tahun)"
                    else "Isi tanggal lahir supaya umur selalu akurat tanpa perlu diedit tiap tahun",
                    fontSize = 12.sp, color = TextSecondary, modifier = Modifier.padding(start = 20.dp, top = 6.dp)
                )
            }

            Field("Kontak darurat") {
                GlassField(f.contactName, { v -> vm.edit { it.copy(contactName = v) } }, "Nama kontak darurat")
                Spacer(Modifier.height(10.dp))
                GlassField(
                    f.contactPhone,
                    { v -> vm.edit { it.copy(contactPhone = v.filter { c -> c.isDigit() || c == '+' }.take(16)) } },
                    "No. WhatsApp kontak darurat", keyboardType = KeyboardType.Phone
                )
                Text(
                    "Dihubungi bila zona Danger bertahan 1,5 menit. Kosongkan keduanya untuk menonaktifkan.",
                    fontSize = 12.sp, color = TextSecondary, modifier = Modifier.padding(start = 20.dp, top = 6.dp)
                )
            }

            ui.error?.let { Text(it, color = com.example.hrmonitor.ui.theme.DangerRed, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp)) }
            ui.info?.let { Text(it, color = Orange, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp)) }

            Spacer(Modifier.height(18.dp))
            PillButton("Simpan", onClick = vm::save, loading = ui.saving, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            PillButton("Keluar", onClick = onSignOut, filled = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun Field(label: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text(label, fontSize = 12.sp, color = TextSecondary, modifier = Modifier.padding(start = 20.dp, bottom = 6.dp))
        content()
    }
}
