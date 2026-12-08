package com.example.hrmonitor.ui.recap

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hrmonitor.data.auth.AuthRepository
import com.example.hrmonitor.data.export.DayRecap
import com.example.hrmonitor.data.export.ExportManager
import com.example.hrmonitor.data.export.RecapFormat
import com.example.hrmonitor.data.planner.JournalRepository
import com.example.hrmonitor.data.planner.RecapRepository
import com.example.hrmonitor.data.planner.TodoRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

enum class ExportFormat(val ext: String, val mime: String) {
    PDF("pdf", "application/pdf"),
    CSV("csv", "text/csv")
}

data class RecapUiState(
    val rangeDays: Int = 7,
    val days: List<DayRecap> = emptyList(),
    val loading: Boolean = true,
    val exporting: Boolean = false,
    val error: String? = null,
    val info: String? = null
)

class RecapViewModel(
    private val recap: RecapRepository,
    private val journals: JournalRepository,
    private val todos: TodoRepository,
    private val exporter: ExportManager,
    private val auth: AuthRepository
) : ViewModel() {

    private val _ui = MutableStateFlow(RecapUiState())
    val ui: StateFlow<RecapUiState> = _ui.asStateFlow()

    init { load() }

    fun setRange(days: Int) {
        if (days == _ui.value.rangeDays) return
        _ui.update { it.copy(rangeDays = days) }
        load()
    }

    fun load() {
        val range = _ui.value.rangeDays
        val to = LocalDate.now()
        val from = to.minusDays(range - 1L)
        _ui.update { it.copy(loading = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching {
                coroutineScope {
                    val hr = async { recap.hrSummary(from, to) }
                    val j = async { journals.list(from, to, limit = 1000) }
                    val t = async { todos.list(from, to, limit = 2000) }
                    merge(hr.await(), j.await(), t.await())
                }
            }.onSuccess { list ->
                _ui.update { it.copy(days = list, loading = false) }
            }.onFailure { e ->
                _ui.update { it.copy(loading = false, error = "Gagal memuat rekap: ${e.message}") }
            }
        }
    }

    private fun merge(
        hr: List<com.example.hrmonitor.data.model.DailyHrSummary>,
        j: List<com.example.hrmonitor.data.model.JournalEntry>,
        t: List<com.example.hrmonitor.data.model.Todo>
    ): List<DayRecap> {
        val hrBy = hr.associateBy { it.day }
        val jBy = j.groupBy { it.entryDate }
        val tBy = t.groupBy { it.forDate }
        return (hrBy.keys + jBy.keys + tBy.keys)
            .mapNotNull { d -> runCatching { LocalDate.parse(d) }.getOrNull() }
            .distinct()
            .sortedDescending()
            .map { d ->
                val k = d.toString()
                DayRecap(d, hrBy[k], jBy[k].orEmpty().sortedBy { it.id }, tBy[k].orEmpty().sortedBy { it.id })
            }
    }

    fun export(format: ExportFormat) {
        val state = _ui.value
        if (state.days.isEmpty()) { _ui.update { it.copy(error = "Tidak ada data untuk diekspor") }; return }
        val to = LocalDate.now()
        val from = to.minusDays(state.rangeDays - 1L)
        val name = "rekap_${from}_${to}.${format.ext}"
        val owner = auth.profile.value?.fullName ?: "Pengguna"
        val rangeText = "${from.format(RecapFormat.dayShort)} – ${to.format(RecapFormat.dayShort)}"

        _ui.update { it.copy(exporting = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching {
                val file = withContext(Dispatchers.IO) {
                    when (format) {
                        ExportFormat.CSV -> exporter.writeCsv(state.days, name)
                        ExportFormat.PDF -> exporter.writePdf(state.days, owner, rangeText, name)
                    }
                }
                exporter.share(file, format.mime)
            }.onFailure { e ->
                _ui.update { it.copy(error = "Gagal ekspor: ${e.message}") }
            }
            _ui.update { it.copy(exporting = false) }
        }
    }

    fun clearMessages() = _ui.update { it.copy(error = null, info = null) }
}
