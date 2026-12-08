package com.example.hrmonitor.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.hrmonitor.data.export.RecapFormat
import com.example.hrmonitor.ui.theme.DangerRed
import com.example.hrmonitor.ui.theme.Orange
import com.example.hrmonitor.ui.theme.TextSecondary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun GlassField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    enabled: Boolean = true,
    prefix: String? = null
) {
    TextField(
        value = value,
        onValueChange = onChange,
        enabled = enabled,
        placeholder = { Text(placeholder, color = TextSecondary) },
        prefix = prefix?.let { { Text(it, color = TextSecondary) } },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        shape = if (singleLine) CircleShape else RoundedCornerShape(24.dp),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.White.copy(alpha = .12f),
            unfocusedContainerColor = Color.White.copy(alpha = .07f),
            disabledContainerColor = Color.White.copy(alpha = .04f),
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            cursorColor = Orange,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            disabledTextColor = TextSecondary
        ),
        modifier = modifier.fillMaxWidth().then(if (singleLine) Modifier.height(56.dp) else Modifier.heightIn(min = 56.dp))
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    date: LocalDate?,
    onDate: (LocalDate) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    maxDate: LocalDate? = null,
    minYear: Int = 1920,
    maxYear: Int = LocalDate.now().year + 5
) {
    var open by remember { mutableStateOf(false) }

    Box(
        modifier.fillMaxWidth().height(56.dp).glass(CircleShape, .07f)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = true }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            date?.format(RecapFormat.dayShort) ?: placeholder,
            color = if (date == null) TextSecondary else Color.White, fontSize = 16.sp
        )
    }

    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: maxDate ?: LocalDate.now())
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = minYear..maxYear,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    if (maxDate == null) return true
                    val d = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    return !d.isAfter(maxDate)
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    open = false
                }) { Text("Pilih", color = Orange) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Batal", color = TextSecondary) } }
        ) { DatePicker(state = state) }
    }
}

@Composable
fun Avatar(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).glass(CircleShape, .10f),
        contentAlignment = Alignment.Center
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url, contentDescription = "Foto profil",
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Text(
                name.trim().firstOrNull()?.uppercase() ?: "?",
                color = Orange, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.4f).sp
            )
        }
    }
}

@Composable
fun GlassCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val base = modifier.fillMaxWidth().glass(RoundedCornerShape(22.dp), .07f)
    Column(
        (if (onClick != null) base.clickable(onClick = onClick) else base).padding(16.dp),
        content = content
    )
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, color = Color.White)
            if (subtitle != null) Text(subtitle, fontSize = 14.sp, color = TextSecondary)
        }
        trailing()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold,
        color = Orange, modifier = modifier.padding(horizontal = 24.dp, vertical = 8.dp)
    )
}

@Composable
fun ErrorText(text: String?) {
    if (text != null) Text(text, color = DangerRed, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp))
}

@Composable
fun SmallPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, accent: Boolean = false, enabled: Boolean = true) {
    Box(
        modifier.height(36.dp).glass(CircleShape, if (accent) .16f else .08f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (accent) Orange else Color.White.copy(alpha = if (enabled) 1f else .4f))
    }
}

@Composable
fun EmptyState(emoji: String, title: String, hint: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(emoji, fontSize = 44.sp)
        Spacer(Modifier.height(10.dp))
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(hint, fontSize = 13.sp, color = TextSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
