package com.example.hrmonitor.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hrmonitor.data.export.RecapFormat
import com.example.hrmonitor.data.model.ChatMessage
import com.example.hrmonitor.data.model.FriendRow
import com.example.hrmonitor.ui.components.*
import com.example.hrmonitor.ui.theme.DangerRed
import com.example.hrmonitor.ui.theme.Orange
import com.example.hrmonitor.ui.theme.OrangeLight
import com.example.hrmonitor.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun localTime(iso: String) =
    runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()) }.getOrNull()

@Composable
fun ChatScreen(vm: ChatViewModel, friend: FriendRow, onBack: () -> Unit, onRemoveFriend: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var menu by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    LaunchedEffect(ui.messages.size) {
        if (ui.messages.isNotEmpty()) listState.animateScrollToItem(ui.messages.lastIndex)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        // ---- header
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallPill("‹ Kembali", onBack)
            Spacer(Modifier.width(12.dp))
            Avatar(friend.avatarUrl, friend.fullName, 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(friend.fullName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
                Text("@${friend.username}", fontSize = 12.sp, color = TextSecondary, maxLines = 1)
            }
            Box {
                SmallPill("⋯", { menu = true })
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Hapus teman", color = DangerRed) }, onClick = { menu = false; confirmRemove = true })
                }
            }
        }

        // ---- pesan
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                ui.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Orange)
                ui.messages.isEmpty() -> EmptyState("💬", "Mulai obrolan", "Kirim pesan pertama ke ${friend.fullName.substringBefore(' ')}.", Modifier.align(Alignment.Center))
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(ui.messages, key = { _, m -> m.id }) { i, m ->
                        val day = localTime(m.createdAt)?.toLocalDate()
                        val prevDay = ui.messages.getOrNull(i - 1)?.let { localTime(it.createdAt)?.toLocalDate() }
                        if (day != null && day != prevDay) DayDivider(day)
                        Bubble(m, mine = m.senderId == ui.myId)
                    }
                }
            }
        }

        ErrorText(ui.error)

        // ---- input
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            GlassField(
                ui.input, vm::onInput, "Tulis pesan…",
                modifier = Modifier.weight(1f), singleLine = false, maxLines = 4
            )
            Spacer(Modifier.width(8.dp))
            SmallPill("Kirim", vm::send, accent = true, enabled = ui.input.isNotBlank() && !ui.sending, modifier = Modifier.height(56.dp))
        }
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            containerColor = Color(0xFF121212),
            title = { Text("Hapus ${friend.fullName}?", color = Color.White) },
            text = { Text("Kalian tidak bisa saling kirim pesan lagi sampai berteman kembali.", color = TextSecondary) },
            confirmButton = { TextButton(onClick = { confirmRemove = false; onRemoveFriend() }) { Text("Hapus", color = DangerRed) } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Batal", color = TextSecondary) } }
        )
    }
}

@Composable
private fun DayDivider(day: LocalDate) {
    val label = when (day) {
        LocalDate.now() -> "Hari ini"
        LocalDate.now().minusDays(1) -> "Kemarin"
        else -> day.format(RecapFormat.dayShort)
    }
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), Alignment.Center) {
        Text(label, fontSize = 11.sp, color = TextSecondary)
    }
}

@Composable
private fun Bubble(m: ChatMessage, mine: Boolean) {
    val shape = RoundedCornerShape(
        topStart = 18.dp, topEnd = 18.dp,
        bottomStart = if (mine) 18.dp else 4.dp, bottomEnd = if (mine) 4.dp else 18.dp
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 290.dp)
                .then(
                    if (mine) Modifier.background(Brush.horizontalGradient(listOf(OrangeLight, Orange)), shape)
                    else Modifier.glass(shape, .10f)
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(m.body, fontSize = 15.sp, color = if (mine) Color.Black else Color.White)
            val time = localTime(m.createdAt)?.format(timeFmt).orEmpty()
            Text(
                if (mine && m.readAt != null) "$time ✓✓" else time,
                fontSize = 10.sp, color = if (mine) Color.Black.copy(alpha = .6f) else TextSecondary,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}
