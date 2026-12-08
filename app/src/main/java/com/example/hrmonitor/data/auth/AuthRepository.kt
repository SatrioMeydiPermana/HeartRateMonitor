package com.example.hrmonitor.data.auth

import com.example.hrmonitor.data.model.AvatarUpdate
import com.example.hrmonitor.data.model.Profile
import com.example.hrmonitor.data.model.ProfileUpdate
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.storage.storage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class SignUpResult { SIGNED_IN, CONFIRM_EMAIL }

object Username {
    private val VALID = Regex("^[a-z0-9_]{3,20}$")
    fun normalize(raw: String) = raw.trim().removePrefix("@").lowercase()
    fun isValid(normalized: String) = VALID.matches(normalized)
    const val RULE = "Username 3–20 karakter: huruf kecil, angka, atau underscore"
}

class AuthRepository(private val supabase: SupabaseClient) {

    private val _profile = MutableStateFlow<Profile?>(null)
    val profile: StateFlow<Profile?> = _profile.asStateFlow()

    fun currentUserId(): String? = supabase.auth.currentUserOrNull()?.id

    suspend fun restoreSession(): Boolean {
        supabase.auth.awaitInitialization()
        if (supabase.auth.currentUserOrNull() == null) return false
        loadProfile()
        return true
    }

    suspend fun signIn(email: String, password: String) {
        supabase.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
        loadProfile()
    }

    suspend fun signUp(
        fullName: String, username: String, birthDate: String,
        email: String, password: String,
        emergencyContactName: String, emergencyContactPhone: String
    ): SignUpResult {
        try {
            supabase.auth.signUpWith(Email) {
                this.email = email
                this.password = password
                this.data = buildJsonObject {
                    put("full_name", fullName)
                    put("username", username)
                    put("birth_date", birthDate)
                    put("emergency_contact_name", emergencyContactName)
                    put("emergency_contact_phone", emergencyContactPhone)
                }
            }
        } catch (e: Exception) {
            throw friendlyError(e)
        }
        if (supabase.auth.currentSessionOrNull() == null) return SignUpResult.CONFIRM_EMAIL
        loadProfile()
        return SignUpResult.SIGNED_IN
    }

    suspend fun loadProfile() {
        val uid = supabase.auth.currentUserOrNull()?.id ?: error("Belum login")
        _profile.value = supabase.from("profiles")
            .select { filter { eq("id", uid) } }
            .decodeSingle<Profile>()
    }

    suspend fun updateProfile(update: ProfileUpdate) {
        val uid = currentUserId() ?: error("Belum login")
        try {
            supabase.from("profiles").update(update) { filter { eq("id", uid) } }
        } catch (e: Exception) {
            throw friendlyError(e)
        }
        loadProfile()
    }

    suspend fun uploadAvatar(jpegBytes: ByteArray) {
        val uid = currentUserId() ?: error("Belum login")
        val bucket = supabase.storage.from("avatars")
        val path = "$uid/avatar.jpg"
        bucket.upload(path, jpegBytes) { upsert = true }
        val url = "${bucket.publicUrl(path)}?v=${System.currentTimeMillis()}"
        supabase.from("profiles").update(AvatarUpdate(url)) { filter { eq("id", uid) } }
        loadProfile()
    }

    suspend fun signOut() {
        supabase.auth.signOut()
        _profile.value = null
    }

    private fun friendlyError(e: Exception): Exception {
        val m = e.message.orEmpty()
        return when {
            "profiles_username_uniq" in m || "duplicate key" in m && "username" in m ->
                IllegalStateException("Username sudah dipakai, coba yang lain")
            "profiles_username_format" in m -> IllegalStateException(Username.RULE)
            "Tanggal lahir tidak valid" in m -> IllegalStateException("Tanggal lahir tidak valid")
            "profiles_age_check" in m -> IllegalStateException("Umur harus antara 5–120 tahun")
            // sign-up: trigger handle_new_user gagal karena username bentrok
            "Database error saving new user" in m ->
                IllegalStateException("Gagal membuat akun. Username mungkin sudah dipakai, coba yang lain")
            else -> e
        }
    }
}
