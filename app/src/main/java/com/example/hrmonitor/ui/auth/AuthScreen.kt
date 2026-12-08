package com.example.hrmonitor.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hrmonitor.ui.components.AmbientBackground
import com.example.hrmonitor.ui.components.DateField
import com.example.hrmonitor.ui.components.PillButton
import com.example.hrmonitor.ui.components.SegmentedPill
import com.example.hrmonitor.ui.theme.*
import androidx.compose.foundation.background
import java.time.LocalDate

@Composable
fun AuthScreen(
    state: AuthUiState,
    onLogin: (email: String, password: String) -> Unit,
    onRegister: (
        name: String, username: String, birthDate: LocalDate?, email: String, password: String,
        contactName: String, contactPhone: String
    ) -> Unit,
    onDismissMessage: () -> Unit
) {
    var isRegister by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var birthDate by remember { mutableStateOf<LocalDate?>(null) }
    var contactName by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AmbientBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 24.dp)
                .imePadding(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HeartLogo()
            Spacer(Modifier.height(18.dp))
            Text(
                "HR Monitor",
                style = TextStyle(
                    brush = Brush.horizontalGradient(listOf(OrangeLight, Orange)),
                    fontSize = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp
                )
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (isRegister) "Buat akunmu dan mulai memantau" else "Selamat datang kembali",
                fontSize = 15.sp, color = TextSecondary
            )
            Spacer(Modifier.height(30.dp))

            SegmentedPill(
                options = listOf("Masuk", "Daftar"),
                selected = if (isRegister) 1 else 0,
                onSelect = { isRegister = it == 1; onDismissMessage() },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(22.dp))

            AnimatedVisibility(
                visible = isRegister,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column {
                    GlassField(name, { name = it; onDismissMessage() }, "Nama lengkap")
                    Spacer(Modifier.height(12.dp))
                    GlassField(
                        username,
                        { username = it.filter { c -> c.isLetterOrDigit() || c == '_' }.lowercase().take(20); onDismissMessage() },
                        "Username (untuk dicari teman)"
                    )
                    Spacer(Modifier.height(12.dp))
                    DateField(
                        birthDate, { birthDate = it; onDismissMessage() }, "Tanggal lahir",
                        maxDate = LocalDate.now(), maxYear = LocalDate.now().year
                    )
                    Text(
                        "Umur dihitung otomatis dari tanggal lahir untuk Max HR (220 − umur)",
                        fontSize = 12.sp, color = TextSecondary,
                        modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 12.dp)
                    )
                    GlassField(contactName, { contactName = it; onDismissMessage() }, "Nama kontak darurat")
                    Spacer(Modifier.height(12.dp))
                    GlassField(
                        contactPhone,
                        { contactPhone = it.filter { c -> c.isDigit() || c == '+' }.take(16); onDismissMessage() },
                        "No. WhatsApp kontak darurat", KeyboardType.Phone
                    )
                    Text(
                        "Dihubungi bila zona Danger bertahan 1,5 menit. Prototipe peringatan dini, bukan alat diagnosis medis.",
                        fontSize = 12.sp, color = TextSecondary,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 12.dp)
                    )
                }
            }
            GlassField(email, { email = it; onDismissMessage() }, "Email", KeyboardType.Email)
            Spacer(Modifier.height(12.dp))
            GlassField(
                password, { password = it; onDismissMessage() }, "Password",
                KeyboardType.Password, password = true
            )

            state.error?.let {
                Spacer(Modifier.height(14.dp))
                Text(it, color = DangerRed, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            state.info?.let {
                Spacer(Modifier.height(14.dp))
                Text(it, color = Orange, fontSize = 13.sp, textAlign = TextAlign.Center)
            }

            Spacer(Modifier.height(26.dp))
            PillButton(
                text = if (isRegister) "Daftar" else "Masuk",
                loading = state.loading,
                onClick = {
                    if (isRegister) onRegister(name, username, birthDate, email, password, contactName, contactPhone)
                    else onLogin(email, password)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun HeartLogo() {
    val t = rememberInfiniteTransition(label = "logo")
    val pulse by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    Box(Modifier.size(110.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(110.dp).graphicsLayer {
                val s = 0.85f + 0.2f * pulse
                scaleX = s; scaleY = s; alpha = .35f + .3f * pulse
            }.background(
                Brush.radialGradient(listOf(Orange, Color.Transparent)), CircleShape
            )
        )
        Icon(
            Icons.Default.Favorite, contentDescription = null, tint = Orange,
            modifier = Modifier.size(52.dp).graphicsLayer {
                val s = 0.95f + 0.12f * pulse
                scaleX = s; scaleY = s
            }
        )
    }
}

@Composable
private fun GlassField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false
) {
    TextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder, color = TextSecondary) },
        singleLine = true,
        shape = CircleShape,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.White.copy(alpha = .12f),
            unfocusedContainerColor = Color.White.copy(alpha = .07f),
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            cursorColor = Orange,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White
        ),
        modifier = Modifier.fillMaxWidth().height(56.dp)
    )
}
