package com.example.hrmonitor.ui.todo

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hrmonitor.data.export.RecapFormat
import com.example.hrmonitor.data.model.Todo
import com.example.hrmonitor.ui.components.*
import com.example.hrmonitor.ui.theme.DangerRed
import com.example.hrmonitor.ui.theme.Orange
import com.example.hrmonitor.ui.theme.TextSecondary
import java.time.LocalDate

@Composable
fun TodoScreen(vm: TodoViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var showDone by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Todo?>(null) }
    var creating by remember { mutableStateOf(false) }
    val today = LocalDate.now()

    val active = ui.todos.filter { !it.done }
    val done = ui.todos.filter { it.done }.sortedByDescending { it.forDate }
    val overdue = active.filter { it.forDate < today.toString() }
    val todayList = active.filter { it.forDate == today.toString() }
    val upcoming = active.filter { it.forDate > today.toString() }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenTitle("To-do", "${active.size} aktif · ${todayList.size} untuk hari ini", trailing = { SmallPill("+ Tambah", { creating = true }, accent = true) })
        SegmentedPill(
            listOf("Aktif", "Selesai"), if (showDone) 1 else 0, { showDone = it == 1 },
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
        )
        Spacer(Modifier.height(6.dp))

        when {
            ui.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = Orange) }
            !showDone && active.isEmpty() -> EmptyState("", "Semua beres", "Tambahkan tugas baru dengan tombol + Tambah.")
            showDone && done.isEmpty() -> EmptyState("️", "Belum ada yang selesai", "Centang tugas di tab Aktif, nanti muncul di sini.")
            else -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
                if (showDone) {
                    items(done, key = { it.id }) { TodoRow(it, today, vm::toggle) { editing = it } }
                } else {
                    if (overdue.isNotEmpty()) { item { SectionLabel("Terlewat") }; items(overdue, key = { it.id }) { TodoRow(it, today, vm::toggle) { editing = it } } }
                    if (todayList.isNotEmpty()) { item { SectionLabel("Hari ini") }; items(todayList, key = { it.id }) { TodoRow(it, today, vm::toggle) { editing = it } } }
                    if (upcoming.isNotEmpty()) { item { SectionLabel("Mendatang") }; items(upcoming, key = { it.id }) { TodoRow(it, today, vm::toggle) { editing = it } } }
                }
            }
        }
        ErrorText(ui.error)
    }

    if (creating || editing != null) {
        TodoEditor(
            todo = editing,
            onDismiss = { creating = false; editing = null },
            onSave = { title, date ->
                editing?.let { vm.edit(it, title, date) } ?: vm.add(title, date)
                creating = false; editing = null
            },
            onDelete = editing?.let { t -> { vm.delete(t); editing = null } }
        )
    }
}

@Composable
private fun TodoRow(t: Todo, today: LocalDate, onToggle: (Todo) -> Unit, onEdit: () -> Unit) {
    val date = runCatching { LocalDate.parse(t.forDate) }.getOrNull()
    val late = !t.done && date != null && date.isBefore(today)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
            .glass(androidx.compose.foundation.shape.RoundedCornerShape(18.dp), .06f)
            .clickable(onClick = onEdit).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(26.dp)
                .glass(CircleShape, if (t.done) .0f else .10f)
                .background(if (t.done) Orange else Color.Transparent, CircleShape)
                .clickable { onToggle(t) },
            contentAlignment = Alignment.Center
        ) { if (t.done) Text("✓", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                t.title, fontSize = 15.sp,
                color = if (t.done) TextSecondary else Color.White,
                textDecoration = if (t.done) TextDecoration.LineThrough else null
            )
            if (date != null && date != today) {
                Text(date.format(RecapFormat.dayShort), fontSize = 12.sp, color = if (late) DangerRed else TextSecondary)
            }
        }
    }
}

@Composable
private fun TodoEditor(todo: Todo?, onDismiss: () -> Unit, onSave: (String, LocalDate) -> Unit, onDelete: (() -> Unit)?) {
    var title by remember { mutableStateOf(todo?.title.orEmpty()) }
    var date by remember { mutableStateOf(todo?.let { runCatching { LocalDate.parse(it.forDate) }.getOrNull() } ?: LocalDate.now()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF121212),
        title = { Text(if (todo == null) "To-do baru" else "Edit to-do", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassField(title, { title = it.take(200) }, "Apa yang mau dikerjakan?")
                DateField(date, { date = it }, "Tanggal", maxYear = LocalDate.now().year + 2)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(title, date) }, enabled = title.isNotBlank()) { Text("Simpan", color = Orange) } },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Hapus", color = DangerRed) }
                TextButton(onClick = onDismiss) { Text("Batal", color = TextSecondary) }
            }
        }
    )
}
