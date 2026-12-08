package com.example.hrmonitor.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hrmonitor.data.auth.AuthRepository
import com.example.hrmonitor.data.auth.Username
import com.example.hrmonitor.data.model.ProfileUpdate
import com.example.hrmonitor.domain.PhoneNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.Period

data class ProfileForm(
    val fullName: String = "",
    val username: String = "",
    val birthDate: LocalDate? = null,
    val contactName: String = "",
    val contactPhone: String = ""
)

data class ProfileUiState(
    val form: ProfileForm = ProfileForm(),
    val avatarUrl: String? = null,
    val saving: Boolean = false,
    val uploadingAvatar: Boolean = false,
    val error: String? = null,
    val info: String? = null
)

class ProfileViewModel(private val auth: AuthRepository) : ViewModel() {

    private val _ui = MutableStateFlow(ProfileUiState())
    val ui: StateFlow<ProfileUiState> = _ui.asStateFlow()

    init { resetFromProfile() }

    private fun resetFromProfile() {
        val p = auth.profile.value ?: return
        _ui.update {
            it.copy(
                avatarUrl = p.avatarUrl,
                form = ProfileForm(
                    fullName = p.fullName,
                    username = p.username,
                    birthDate = p.birthDate?.let { d -> runCatching { LocalDate.parse(d) }.getOrNull() },
                    contactName = p.emergencyContactName.orEmpty(),
                    contactPhone = p.emergencyContactPhone.orEmpty()
                )
            )
        }
    }

    fun edit(transform: (ProfileForm) -> ProfileForm) =
        _ui.update { it.copy(form = transform(it.form), error = null, info = null) }

    fun save() {
        val f = _ui.value.form
        val username = Username.normalize(f.username)
        val phone = f.contactPhone.trim()
        val wa = if (phone.isEmpty()) null else PhoneNumber.normalizeWa(phone)
        val age = f.birthDate?.let { Period.between(it, LocalDate.now()).years }

        val error = when {
            f.fullName.isBlank() -> "Nama lengkap wajib diisi"
            !Username.isValid(username) -> Username.RULE
            f.birthDate != null && f.birthDate.isAfter(LocalDate.now()) -> "Tanggal lahir tidak boleh di masa depan"
            age != null && age !in 5..120 -> "Umur harus antara 5–120 tahun"
            phone.isNotEmpty() && wa == null -> "Nomor WhatsApp kontak darurat tidak valid (contoh: 0812xxxxxxxx)"
            phone.isNotEmpty() && f.contactName.isBlank() -> "Nama kontak darurat wajib diisi"
            else -> null
        }
        if (error != null) { _ui.update { it.copy(error = error, info = null) }; return }

        _ui.update { it.copy(saving = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching {
                auth.updateProfile(
                    ProfileUpdate(
                        fullName = f.fullName.trim(),
                        username = username,
                        birthDate = f.birthDate?.toString(),
                        emergencyContactName = f.contactName.trim().ifEmpty { null },
                        emergencyContactPhone = wa
                    )
                )
            }.onSuccess {
                resetFromProfile()
                _ui.update { it.copy(info = "Profil tersimpan") }
            }.onFailure { e ->
                _ui.update { it.copy(error = e.message ?: "Gagal menyimpan profil") }
            }
            _ui.update { it.copy(saving = false) }
        }
    }

    fun uploadAvatar(loader: () -> ByteArray) {
        _ui.update { it.copy(uploadingAvatar = true, error = null, info = null) }
        viewModelScope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.IO) { loader() }
                auth.uploadAvatar(bytes)
            }.onSuccess {
                _ui.update { s -> s.copy(avatarUrl = auth.profile.value?.avatarUrl, info = "Foto profil diperbarui") }
            }.onFailure { e ->
                _ui.update { it.copy(error = "Gagal mengunggah foto: ${e.message}") }
            }
            _ui.update { it.copy(uploadingAvatar = false) }
        }
    }
}
