package com.example.hrmonitor.ui.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hrmonitor.data.export.DayRecap
import com.example.hrmonitor.data.export.RecapFormat
import com.example.hrmonitor.data.model.DailyHrSummary
import com.example.hrmonitor.ui.components.*
import com.example.hrmonitor.ui.theme.DangerRed
import com.example.hrmonitor.ui.theme.Orange
import com.example.hrmonitor.ui.theme.TextSecondary

private val NormalGreen = Color(0xFF66BB6A)
private val RANGES = listOf(7, 30, 90)

@Composable
fun RecapScreen(vm: RecapViewModel) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        ScreenTitle("Rekap", "Riwayat harian: detak jantung, jurnal, to-do")
        SegmentedPill(
            RANGES.map { "$it hari" }, RANGES.indexOf(ui.rangeDays).coerceAtLeast(0),
            { vm.setRange(RANGES[it]) }, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Ekspor", fontSize = 13.sp, color = TextSecondary)
            SmallPill("PDF", { vm.export(ExportFormat.PDF) }, accent = true, enabled = !ui.exporting && ui.days.isNotEmpty())
            SmallPill("CSV", { vm.export(ExportFormat.CSV) }, accent = true, enabled = !ui.exporting && ui.days.isNotEmpty())
            if (ui.exporting) CircularProgressIndicator(Modifier.size(18.dp), color = Orange, strokeWidth = 2.dp)
        }
        ErrorText(ui.error)

        when {
            ui.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = Orange) }
            ui.days.isEmpty() -> EmptyState("", "Belum ada data", "Hubungkan sensor, tulis jurnal, atau tambah to-do — rekapnya muncul di sini.")
            else -> LazyColumn(
                Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(ui.days, key = { it.date.toString() }) { d ->
                    val key = d.date.toString()
                    DayCard(d, expanded == key) { expanded = if (expanded == key) null else key }
                }
            }
        }
    }
}

@Composable
private fun DayCard(d: DayRecap, open: Boolean, onClick: () -> Unit) {
    GlassCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(d.date.format(RecapFormat.dayLong).replaceFirstChar { it.uppercase() }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text(
                    buildList {
                        if (d.todos.isNotEmpty()) add("To-do ${d.todoDone}/${d.todos.size}")
                        if (d.journals.isNotEmpty()) add("${d.journals.size} jurnal ${RecapFormat.moodEmoji(d.avgMood?.let { m -> Math.round(m).toInt() })}".trim())
                    }.joinToString(" · ").ifEmpty { "Tanpa catatan" },
                    fontSize = 12.sp, color = TextSecondary
                )
            }
            d.hr?.let {
                Column(horizontalAlignment = Alignment.End) {
                    Text("${it.avgBpm.toInt()}", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Orange)
                    Text("bpm rata-rata", fontSize = 10.sp, color = TextSecondary)
                }
            }
        }
        d.hr?.let { ZoneBar(it) }

        if (open) {
            d.hr?.let {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Min ${it.minBpm} · Maks ${it.maxBpm} bpm\n" +
                        "Normal ${RecapFormat.minutes(it.normalSamples)} mnt · Exercise ${RecapFormat.minutes(it.exerciseSamples)} mnt · Danger ${RecapFormat.minutes(it.dangerSamples)} mnt",
                    fontSize = 12.sp, color = TextSecondary
                )
            }
            if (d.todos.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("To-do", fontSize = 12.sp, color = Orange, fontWeight = FontWeight.SemiBold)
                d.todos.forEach { t ->
                    Text((if (t.done) "✓ " else "○ ") + t.title, fontSize = 13.sp, color = if (t.done) TextSecondary else Color.White)
                }
            }
            if (d.journals.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text("Jurnal", fontSize = 12.sp, color = Orange, fontWeight = FontWeight.SemiBold)
                d.journals.forEach { j ->
                    val head = listOfNotNull(RecapFormat.moodEmoji(j.mood).ifEmpty { null }, j.title?.ifBlank { null }).joinToString(" ")
                    if (head.isNotEmpty()) Text(head, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    Text(j.body, fontSize = 13.sp, color = Color.White.copy(alpha = .8f))
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}

@Composable
private fun ZoneBar(h: DailyHrSummary) {
    val total = (h.normalSamples + h.exerciseSamples + h.dangerSamples).coerceAtLeast(1)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = .08f))) {
        if (h.normalSamples > 0) Box(Modifier.weight(h.normalSamples.toFloat() / total).fillMaxHeight().background(NormalGreen))
        if (h.exerciseSamples > 0) Box(Modifier.weight(h.exerciseSamples.toFloat() / total).fillMaxHeight().background(Orange))
        if (h.dangerSamples > 0) Box(Modifier.weight(h.dangerSamples.toFloat() / total).fillMaxHeight().background(DangerRed))
    }
}
