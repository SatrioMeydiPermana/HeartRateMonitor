package com.example.hrmonitor.ui.journal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hrmonitor.data.model.JournalEntry
import com.example.hrmonitor.data.model.JournalWrite
import com.example.hrmonitor.data.planner.JournalRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class JournalUiState(
    val entries: List<JournalEntry> = emptyList(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    val error: String? = null
)

class JournalViewModel(private val repo: JournalRepository) : ViewModel() {
    private val _ui = MutableStateFlow(JournalUiState())
    val ui: StateFlow<JournalUiState> = _ui.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            runCatching { repo.list() }
                .onSuccess { list -> _ui.update { it.copy(entries = list, loading = false, error = null) } }
                .onFailure { e -> _ui.update { it.copy(loading = false, error = "Gagal memuat jurnal: ${e.message}") } }
        }
    }

    fun save(id: Long?, date: LocalDate, mood: Int?, title: String, body: String, onDone: () -> Unit) {
        if (body.isBlank()) { _ui.update { it.copy(error = "Isi jurnal tidak boleh kosong") }; return }
        val w = JournalWrite(date.toString(), mood, title.trim().ifEmpty { null }, body.trim())
        _ui.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            runCatching { if (id == null) repo.add(w) else repo.update(id, w) }
                .onSuccess { refresh(); onDone() }
                .onFailure { e -> _ui.update { it.copy(error = "Gagal menyimpan: ${e.message}") } }
            _ui.update { it.copy(saving = false) }
        }
    }

    fun delete(id: Long, onDone: () -> Unit) {
        viewModelScope.launch {
            runCatching { repo.delete(id) }
                .onSuccess { refresh(); onDone() }
                .onFailure { e -> _ui.update { it.copy(error = "Gagal menghapus: ${e.message}") } }
        }
    }

    fun clearError() = _ui.update { it.copy(error = null) }
}
