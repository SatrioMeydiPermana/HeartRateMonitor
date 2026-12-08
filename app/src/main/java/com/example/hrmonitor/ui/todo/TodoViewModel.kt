package com.example.hrmonitor.ui.todo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hrmonitor.data.model.Todo
import com.example.hrmonitor.data.planner.TodoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TodoUiState(
    val todos: List<Todo> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null
)

class TodoViewModel(private val repo: TodoRepository) : ViewModel() {
    private val _ui = MutableStateFlow(TodoUiState())
    val ui: StateFlow<TodoUiState> = _ui.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            val from = LocalDate.now().minusDays(60)
            runCatching { repo.list(from = from) }
                .onSuccess { list -> _ui.update { it.copy(todos = list, loading = false, error = null) } }
                .onFailure { e -> _ui.update { it.copy(loading = false, error = "Gagal memuat to-do: ${e.message}") } }
        }
    }

    fun add(title: String, date: LocalDate) = mutate { repo.add(title.trim(), date) }

    fun toggle(t: Todo) {
        _ui.update { s -> s.copy(todos = s.todos.map { if (it.id == t.id) it.copy(done = !t.done) else it }) }
        mutate { repo.setDone(t.id, !t.done) }
    }

    fun edit(t: Todo, title: String, date: LocalDate) = mutate { repo.edit(t.id, title.trim(), date) }
    fun delete(t: Todo) = mutate { repo.delete(t.id) }
    fun clearError() = _ui.update { it.copy(error = null) }

    private fun mutate(block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }.onFailure { e -> _ui.update { it.copy(error = "Gagal: ${e.message}") } }
            refresh()
        }
    }
}
