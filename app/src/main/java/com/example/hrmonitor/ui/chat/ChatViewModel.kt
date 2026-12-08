package com.example.hrmonitor.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hrmonitor.data.auth.AuthRepository
import com.example.hrmonitor.data.model.ChatMessage
import com.example.hrmonitor.data.social.ChatRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatUiState(
    val myId: String = "",
    val messages: List<ChatMessage> = emptyList(),
    val input: String = "",
    val loading: Boolean = true,
    val sending: Boolean = false,
    val error: String? = null
)

class ChatViewModel(
    private val chat: ChatRepository,
    auth: AuthRepository,
    private val otherId: String
) : ViewModel() {

    private val myId = auth.currentUserId().orEmpty()
    private val _ui = MutableStateFlow(ChatUiState(myId = myId))
    val ui: StateFlow<ChatUiState> = _ui.asStateFlow()

    companion object { private const val MAX_LEN = 2000; private const val POLL_MS = 6_000L }

    init {
        load(initial = true)

        viewModelScope.launch {
            chat.incoming.collect { m ->
                val mine = m.senderId == myId && m.receiverId == otherId
                val theirs = m.senderId == otherId && m.receiverId == myId
                if (mine || theirs) {
                    append(m)
                    if (theirs) runCatching { chat.markRead(otherId) }
                }
            }
        }

        viewModelScope.launch {
            while (true) {
                delay(POLL_MS)
                if (!chat.realtimeOk) load(initial = false)
            }
        }
    }

    private fun load(initial: Boolean) {
        viewModelScope.launch {
            runCatching { chat.conversation(otherId) }
                .onSuccess { list ->
                    _ui.update { it.copy(messages = list, loading = false, error = null) }
                    if (list.any { it.senderId == otherId && it.readAt == null }) runCatching { chat.markRead(otherId) }
                }
                .onFailure { e ->
                    if (initial) _ui.update { it.copy(loading = false, error = "Gagal memuat chat: ${e.message}") }
                }
        }
    }

    private fun append(m: ChatMessage) = _ui.update { s ->
        if (s.messages.any { it.id == m.id }) s else s.copy(messages = (s.messages + m).sortedBy { it.id })
    }

    fun onInput(v: String) = _ui.update { it.copy(input = v.take(MAX_LEN), error = null) }

    fun send() {
        val text = _ui.value.input.trim()
        if (text.isEmpty() || _ui.value.sending) return
        _ui.update { it.copy(input = "", sending = true, error = null) }
        viewModelScope.launch {
            runCatching { chat.send(myId, otherId, text) }
                .onSuccess { append(it) }
                .onFailure { e ->
                    _ui.update { s -> s.copy(input = text, error = "Pesan gagal terkirim: ${e.message}") }
                }
            _ui.update { it.copy(sending = false) }
        }
    }
}
