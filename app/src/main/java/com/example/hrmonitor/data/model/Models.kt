package com.example.hrmonitor.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.Period

@Serializable
data class Profile(
    val id: String,
    @SerialName("age") val storedAge: Int,
    @SerialName("full_name") val fullName: String,
    val username: String = "",
    @SerialName("birth_date") val birthDate: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    // null untuk akun lama yang dibuat sebelum fitur kontak darurat
    @SerialName("emergency_contact_name") val emergencyContactName: String? = null,
    @SerialName("emergency_contact_phone") val emergencyContactPhone: String? = null
) {
    val age: Int
        get() = birthDate
            ?.let { runCatching { Period.between(LocalDate.parse(it), LocalDate.now()).years }.getOrNull() }
            ?.coerceAtLeast(1)
            ?: storedAge
}

@Serializable
data class ProfileUpdate(
    @SerialName("full_name") val fullName: String,
    val username: String,
    @SerialName("birth_date") val birthDate: String?,
    @SerialName("emergency_contact_name") val emergencyContactName: String?,
    @SerialName("emergency_contact_phone") val emergencyContactPhone: String?
)

@Serializable
data class AvatarUpdate(@SerialName("avatar_url") val avatarUrl: String?)

@Serializable
data class HeartRateLogInsert(
    @SerialName("user_id") val userId: String,
    @SerialName("bpm_value") val bpmValue: Int,
    @SerialName("detected_state") val detectedState: String
)

data class EcgSample(val rawEcg: Int, val bpm: Int)

// ------------------------------------------------------------------ Jurnal & To-do

@Serializable
data class JournalEntry(
    val id: Long,
    @SerialName("entry_date") val entryDate: String,
    val mood: Int? = null,
    val title: String? = null,
    val body: String
)

@Serializable
data class JournalWrite(
    @SerialName("entry_date") val entryDate: String,
    val mood: Int?,
    val title: String?,
    val body: String
)

@Serializable
data class Todo(
    val id: Long,
    val title: String,
    @SerialName("for_date") val forDate: String,
    val done: Boolean = false
)

@Serializable
data class TodoInsert(
    val title: String,
    @SerialName("for_date") val forDate: String,
    val done: Boolean
)

@Serializable data class TodoDoneUpdate(val done: Boolean)
@Serializable data class TodoEdit(val title: String, @SerialName("for_date") val forDate: String)

@Serializable
data class DailyHrSummary(
    val day: String,
    val samples: Int,
    @SerialName("avg_bpm") val avgBpm: Double,
    @SerialName("min_bpm") val minBpm: Int,
    @SerialName("max_bpm") val maxBpm: Int,
    @SerialName("normal_samples") val normalSamples: Int,
    @SerialName("exercise_samples") val exerciseSamples: Int,
    @SerialName("danger_samples") val dangerSamples: Int
)

// ------------------------------------------------------------------ Teman & Chat

@Serializable
data class SearchUser(
    val id: String,
    val username: String,
    @SerialName("full_name") val fullName: String,
    @SerialName("avatar_url") val avatarUrl: String? = null
)

@Serializable
data class FriendRow(
    @SerialName("friendship_id") val friendshipId: Long,
    val status: String,
    val incoming: Boolean,
    @SerialName("user_id") val userId: String,
    val username: String,
    @SerialName("full_name") val fullName: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val unread: Long = 0,
    @SerialName("last_message") val lastMessage: String? = null,
    @SerialName("last_message_at") val lastMessageAt: String? = null
)

@Serializable
data class ChatMessage(
    val id: Long,
    @SerialName("sender_id") val senderId: String,
    @SerialName("receiver_id") val receiverId: String,
    val body: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("read_at") val readAt: String? = null
)

@Serializable
data class MessageInsert(
    @SerialName("sender_id") val senderId: String,
    @SerialName("receiver_id") val receiverId: String,
    val body: String
)
