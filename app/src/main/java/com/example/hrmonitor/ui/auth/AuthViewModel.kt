package com.example.hrmonitor.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hrmonitor.data.auth.AuthRepository
import com.example.hrmonitor.data.auth.SignUpResult
import com.example.hrmonitor.data.auth.Username
import com.example.hrmonitor.domain.PhoneNumber
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Period

data class AuthUiState(
    val checkingSession: Boolean = true,
    val loggedIn: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val info: String? = null
)

class AuthViewModel(private val repo: AuthRepository) : ViewModel() {

    private val _ui = MutableStateFlow(AuthUiState())
    val ui: StateFlow<AuthUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            val ok = runCatching { repo.restoreSession() }.getOrDefault(false)
            _ui.update { it.copy(checkingSession = false, loggedIn = ok) }
        }
    }

    fun login(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _ui.update { it.copy(error = "Email dan password wajib diisi") }; return
        }
        launchAuth { repo.signIn(email.trim(), password); _ui.update { it.copy(loggedIn = true) } }
    }

    fun register(
        fullName: String, usernameRaw: String, birthDate: LocalDate?, email: String, password: String,
        contactName: String, contactPhone: String
    ) {
        val username = Username.normalize(usernameRaw)
        val age = birthDate?.let { Period.between(it, LocalDate.now()).years }
        val waNumber = PhoneNumber.normalizeWa(contactPhone)
        val error = when {
            fullName.isBlank() -> "Nama lengkap wajib diisi"
            !Username.isValid(username) -> Username.RULE
            birthDate == null -> "Tanggal lahir wajib diisi"
            birthDate.isAfter(LocalDate.now()) -> "Tanggal lahir tidak boleh di masa depan"
            age == null || age !in 5..120 -> "Umur harus antara 5–120 tahun"
            contactName.isBlank() -> "Nama kontak darurat wajib diisi"
            waNumber == null -> "Nomor WhatsApp kontak darurat tidak valid (contoh: 0812xxxxxxxx)"
            !email.contains('@') -> "Email tidak valid"
            password.length < 6 -> "Password minimal 6 karakter"
            else -> null
        }
        if (error != null) { _ui.update { it.copy(error = error) }; return }

        launchAuth {
            when (repo.signUp(fullName.trim(), username, birthDate!!.toString(), email.trim(), password, contactName.trim(), waNumber!!)) {
                SignUpResult.SIGNED_IN -> _ui.update { it.copy(loggedIn = true) }
                SignUpResult.CONFIRM_EMAIL -> _ui.update {
                    it.copy(info = "Registrasi berhasil. Cek email untuk konfirmasi, lalu login.")
                }
            }
        }
    }

    fun onSignedOut() = _ui.update { AuthUiState(checkingSession = false) }
    fun clearMessages() = _ui.update { it.copy(error = null, info = null) }

    private fun launchAuth(block: suspend () -> Unit) {
        _ui.update { it.copy(loading = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching { block() }
                .onFailure { e -> _ui.update { it.copy(error = e.message ?: "Terjadi kesalahan") } }
            _ui.update { it.copy(loading = false) }
        }
    }
}
