package com.example.hrmonitor.ui.friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hrmonitor.data.model.FriendRow
import com.example.hrmonitor.data.model.SearchUser
import com.example.hrmonitor.data.social.ChatRepository
import com.example.hrmonitor.data.social.SocialRepository
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FriendsUiState(
    val rows: List<FriendRow> = emptyList(),
    val query: String = "",
    val results: List<SearchUser> = emptyList(),
    val searching: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
    val info: String? = null
) {
    val friends get() = rows.filter { it.status == "accepted" }
    val incoming get() = rows.filter { it.status == "pending" && it.incoming }
    val outgoing get() = rows.filter { it.status == "pending" && !it.incoming }
    val unreadTotal get() = friends.sumOf { it.unread }
}

@OptIn(FlowPreview::class)
class FriendsViewModel(
    private val social: SocialRepository,
    private val chat: ChatRepository
) : ViewModel() {

    private val _ui = MutableStateFlow(FriendsUiState())
    val ui: StateFlow<FriendsUiState> = _ui.asStateFlow()

    val badge: StateFlow<Int> = _ui
        .map { (it.unreadTotal + it.incoming.size).toInt() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private var watcher: Job? = null
    private var searchJob: Job? = null

    fun start() {
        if (watcher?.isActive == true) return
        refresh()
        watcher = viewModelScope.launch {
            launch { runCatching { chat.start() } }
            chat.changes.debounce(300).collect { refresh() }
        }
    }

    fun stop() {
        watcher?.cancel(); watcher = null
        searchJob?.cancel()
        viewModelScope.launch { chat.stop() }
        _ui.value = FriendsUiState()
    }

    fun refresh() {
        viewModelScope.launch {
            runCatching { social.friendships() }
                .onSuccess { rows -> _ui.update { it.copy(rows = rows, loading = false) } }
                .onFailure { e -> _ui.update { it.copy(loading = false, error = "Gagal memuat teman: ${e.message}") } }
        }
    }

    fun onQuery(q: String) {
        val clean = q.filter { it.isLetterOrDigit() || it == '_' }.lowercase().take(20)
        _ui.update { it.copy(query = clean, error = null, info = null) }
        searchJob?.cancel()
        if (clean.length < 3) { _ui.update { it.copy(results = emptyList(), searching = false) }; return }
        searchJob = viewModelScope.launch {
            delay(350)   // debounce ketikan
            _ui.update { it.copy(searching = true) }
            runCatching { social.search(clean) }
                .onSuccess { r -> _ui.update { it.copy(results = r, searching = false) } }
                .onFailure { e -> _ui.update { it.copy(searching = false, error = "Pencarian gagal: ${e.message}") } }
        }
    }

    fun sendRequest(u: SearchUser) = act("Permintaan dikirim ke @${u.username}") { social.sendRequest(u.id) }
    fun respond(r: FriendRow, accept: Boolean) =
        act(if (accept) "Sekarang berteman dengan @${r.username}" else null) { social.respond(r.friendshipId, accept) }
    fun remove(r: FriendRow, msg: String? = null) = act(msg) { social.remove(r.friendshipId) }

    fun clearMessages() = _ui.update { it.copy(error = null, info = null) }

    private fun act(success: String?, block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess { _ui.update { it.copy(info = success, error = null) }; refresh() }
                .onFailure { e -> _ui.update { it.copy(error = e.message ?: "Terjadi kesalahan") } }
        }
    }
}
