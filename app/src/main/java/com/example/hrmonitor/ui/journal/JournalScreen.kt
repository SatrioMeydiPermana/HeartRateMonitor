package com.example.hrmonitor.ui.journal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hrmonitor.data.export.RecapFormat
import com.example.hrmonitor.data.model.JournalEntry
import com.example.hrmonitor.ui.components.*
import com.example.hrmonitor.ui.theme.DangerRed
import com.example.hrmonitor.ui.theme.Orange
import com.example.hrmonitor.ui.theme.TextSecondary
import java.time.LocalDate

@Composable
fun JournalScreen(vm: JournalViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<JournalEntry?>(null) }
    var creating by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenTitle("Jurnal", "Catat harimu", trailing = { SmallPill("+ Tulis", { creating = true }, accent = true) })

        when {
            ui.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = Orange) }
            ui.entries.isEmpty() -> EmptyState("", "Belum ada jurnal", "Tulis perasaan atau kegiatanmu hari ini. Rekap harian akan menggabungkannya dengan data detak jantung.")
            else -> LazyColumn(
                Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(ui.entries, key = { it.id }) { e -> EntryCard(e) { editing = e } }
            }
        }
        ErrorText(ui.error)
    }

    if (creating || editing != null) {
        EntryEditor(
            entry = editing, saving = ui.saving, error = ui.error,
            onDismiss = { creating = false; editing = null; vm.clearError() },
            onSave = { date, mood, title, body ->
                vm.save(editing?.id, date, mood, title, body) { creating = false; editing = null }
            },
            onDelete = editing?.let { e -> { vm.delete(e.id) { editing = null } } }
        )
    }
}

@Composable
private fun EntryCard(e: JournalEntry, onClick: () -> Unit) {
    val date = runCatching { LocalDate.parse(e.entryDate) }.getOrNull()
    GlassCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                date?.format(RecapFormat.dayShort) ?: e.entryDate,
                fontSize = 12.sp, color = Orange, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
            )
            Text(RecapFormat.moodEmoji(e.mood), fontSize = 18.sp)
        }
        if (!e.title.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(e.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(4.dp))
        Text(e.body, fontSize = 14.sp, color = Color.White.copy(alpha = .8f), maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun EntryEditor(
    entry: JournalEntry?, saving: Boolean, error: String?,
    onDismiss: () -> Unit,
    onSave: (LocalDate, Int?, String, String) -> Unit,
    onDelete: (() -> Unit)?
) {
    var date by remember { mutableStateOf(entry?.let { runCatching { LocalDate.parse(it.entryDate) }.getOrNull() } ?: LocalDate.now()) }
    var mood by remember { mutableStateOf(entry?.mood) }
    var title by remember { mutableStateOf(entry?.title.orEmpty()) }
    var body by remember { mutableStateOf(entry?.body.orEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF121212),
        title = { Text(if (entry == null) "Jurnal baru" else "Edit jurnal", color = Color.White) },
        text = {
            Column(Modifier.verticalScrollCompat(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField(date, { date = it }, "Tanggal", maxYear = LocalDate.now().year)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    (1..5).forEach { m ->
                        val selected = mood == m
                        Box(
                            Modifier.size(46.dp).glass(CircleShape, if (selected) .25f else .07f)
                                .clickable { mood = if (selected) null else m },
                            contentAlignment = Alignment.Center
                        ) { Text(RecapFormat.moodEmoji(m), fontSize = 22.sp) }
                    }
                }
                GlassField(title, { title = it.take(100) }, "Judul (opsional)")
                GlassField(body, { body = it.take(5000) }, "Ceritakan harimu…", singleLine = false, minLines = 5, maxLines = 10)
                ErrorText(error)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(date, mood, title, body) }, enabled = !saving) {
                Text(if (saving) "Menyimpan…" else "Simpan", color = Orange)
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = { confirmDelete = true }) { Text("Hapus", color = DangerRed) }
                TextButton(onClick = onDismiss) { Text("Batal", color = TextSecondary) }
            }
        }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Color(0xFF121212),
            title = { Text("Hapus jurnal ini?", color = Color.White) },
            text = { Text("Jurnal yang dihapus tidak bisa dikembalikan.", color = TextSecondary) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete?.invoke() }) { Text("Hapus", color = DangerRed) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal", color = TextSecondary) } }
        )
    }
}

@Composable
private fun Modifier.verticalScrollCompat(): Modifier =
    this.then(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))
