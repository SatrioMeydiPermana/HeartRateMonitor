package com.example.hrmonitor.data.export

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.hrmonitor.data.model.DailyHrSummary
import com.example.hrmonitor.data.model.JournalEntry
import com.example.hrmonitor.data.model.Todo
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DayRecap(
    val date: LocalDate,
    val hr: DailyHrSummary?,
    val journals: List<JournalEntry>,
    val todos: List<Todo>
) {
    val todoDone get() = todos.count { it.done }
    val avgMood: Double? get() = journals.mapNotNull { it.mood }.takeIf { it.isNotEmpty() }?.average()
}

object RecapFormat {
    const val SAMPLE_SECONDS = 10
    val dayLong: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale("id", "ID"))
    val dayShort: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale("id", "ID"))
    fun minutes(samples: Int) = samples * SAMPLE_SECONDS / 60
    fun moodEmoji(mood: Int?) = when (mood) { 1 -> "😞"; 2 -> "😕"; 3 -> "😐"; 4 -> "🙂"; 5 -> "😄"; else -> "" }
    fun moodWord(mood: Int?) = when (mood) {
        1 -> "Sangat buruk"; 2 -> "Buruk"; 3 -> "Biasa"; 4 -> "Baik"; 5 -> "Sangat baik"; else -> ""
    }
}

class ExportManager(private val context: Context) {

    private val dir get() = File(context.cacheDir, "exports").apply { mkdirs() }

    fun writeCsv(days: List<DayRecap>, fileName: String): File {
        val sb = StringBuilder("\uFEFF")
        sb.append("tanggal,tipe,judul,isi,status,mood,avg_bpm,min_bpm,max_bpm,menit_normal,menit_exercise,menit_danger\r\n")
        fun row(vararg c: Any?) = sb.append(c.joinToString(",") { csv(it) }).append("\r\n")
        days.sortedBy { it.date }.forEach { d ->
            val date = d.date.toString()
            d.hr?.let { h ->
                row(
                    date, "RINGKASAN_HR", "", "", "", "",
                    h.avgBpm, h.minBpm, h.maxBpm,
                    RecapFormat.minutes(h.normalSamples), RecapFormat.minutes(h.exerciseSamples),
                    RecapFormat.minutes(h.dangerSamples)
                )
            }
            d.journals.forEach { j ->
                row(date, "JURNAL", j.title.orEmpty(), j.body, "", j.mood ?: "", "", "", "", "", "", "")
            }
            d.todos.forEach { t ->
                row(date, "TODO", t.title, "", if (t.done) "selesai" else "belum", "", "", "", "", "", "", "")
            }
        }
        return File(dir, fileName).apply { writeText(sb.toString(), Charsets.UTF_8) }
    }

    private fun csv(v: Any?): String {
        val s = v?.toString().orEmpty()
        val safe = if (s.isNotEmpty() && s[0] in "=+@" || s.startsWith("-") && s.length > 1 && !s[1].isDigit()) "'$s" else s
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' })
            "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun writePdf(days: List<DayRecap>, ownerName: String, rangeText: String, fileName: String): File {
        val pdf = PdfDocument()
        val w = PdfWriter(pdf)

        w.text("Rekap Harian — HR Monitor", w.title)
        w.text("$ownerName  ·  $rangeText", w.muted)
        w.gap(10f)

        if (days.isEmpty()) w.text("Tidak ada data pada rentang ini.", w.body)

        days.sortedByDescending { it.date }.forEach { d ->
            w.ensure(70f)
            w.gap(8f)
            w.text(d.date.format(RecapFormat.dayLong).replaceFirstChar { it.uppercase() }, w.heading)
            w.rule()

            val h = d.hr
            if (h != null) {
                w.text(
                    "Detak jantung: rata-rata ${h.avgBpm.toInt()} bpm (min ${h.minBpm}, maks ${h.maxBpm})",
                    w.body
                )
                w.text(
                    "Durasi zona: Normal ${RecapFormat.minutes(h.normalSamples)} mnt · " +
                        "Exercise ${RecapFormat.minutes(h.exerciseSamples)} mnt · " +
                        "Danger ${RecapFormat.minutes(h.dangerSamples)} mnt",
                    w.muted
                )
            } else w.text("Detak jantung: tidak ada data", w.muted)

            if (d.todos.isNotEmpty()) {
                w.gap(4f)
                w.text("To-do (${d.todoDone}/${d.todos.size} selesai)", w.bold)
                d.todos.forEach { t -> w.text((if (t.done) "[x] " else "[  ] ") + t.title, w.body, indent = 10f) }
            }
            if (d.journals.isNotEmpty()) {
                w.gap(4f)
                w.text("Jurnal", w.bold)
                d.journals.forEach { j ->
                    val head = listOfNotNull(
                        RecapFormat.moodWord(j.mood).takeIf { it.isNotEmpty() }?.let { "Mood: $it" },
                        j.title?.takeIf { it.isNotBlank() }
                    ).joinToString(" — ")
                    if (head.isNotEmpty()) w.text(head, w.italic, indent = 10f)
                    w.text(j.body, w.body, indent = 10f)
                    w.gap(3f)
                }
            }
        }
        w.finish()

        val out = File(dir, fileName)
        out.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return out
    }

    fun share(file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(send, "Bagikan / simpan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private class PdfWriter(private val pdf: PdfDocument) {
    private val pageW = 595; private val pageH = 842; private val margin = 40f
    private var pageNo = 0
    private var page: PdfDocument.Page? = null
    private var y = 0f

    private fun paint(size: Float, bold: Boolean = false, italic: Boolean = false, gray: Boolean = false) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            color = if (gray) 0xFF666666.toInt() else 0xFF111111.toInt()
            typeface = Typeface.create(
                Typeface.SANS_SERIF,
                when { bold && italic -> Typeface.BOLD_ITALIC; bold -> Typeface.BOLD; italic -> Typeface.ITALIC; else -> Typeface.NORMAL }
            )
        }

    val title = paint(20f, bold = true)
    val heading = paint(13f, bold = true).apply { color = 0xFFE64A19.toInt() }
    val bold = paint(11f, bold = true)
    val body = paint(10.5f)
    val muted = paint(10f, gray = true)
    val italic = paint(10.5f, italic = true, gray = true)

    init { newPage() }

    private fun newPage() {
        page?.let { pdf.finishPage(it) }
        pageNo++
        page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
        y = margin
    }

    fun finish() { page?.let { pdf.finishPage(it) }; page = null }

    fun ensure(h: Float) { if (y + h > pageH - margin) newPage() }
    fun gap(h: Float) { y += h }

    fun rule() {
        ensure(8f)
        page!!.canvas.drawLine(margin, y, pageW - margin, y, paint(1f, gray = true))
        y += 8f
    }

    fun text(s: String, p: Paint, indent: Float = 0f) {
        val maxW = pageW - margin * 2 - indent
        val lineH = p.textSize * 1.4f
        for (para in s.split('\n')) {
            var rest = para
            if (rest.isEmpty()) { ensure(lineH); y += lineH; continue }
            while (rest.isNotEmpty()) {
                val n = p.breakText(rest, true, maxW, null).coerceAtLeast(1)
                var cut = n
                if (n < rest.length) {                       // potong di spasi terakhir bila memungkinkan
                    val sp = rest.lastIndexOf(' ', n)
                    if (sp > 0) cut = sp
                }
                ensure(lineH)
                page!!.canvas.drawText(rest.substring(0, cut).trimEnd(), margin + indent, y + p.textSize, p)
                y += lineH
                rest = rest.substring(cut).trimStart()
            }
        }
    }
}
