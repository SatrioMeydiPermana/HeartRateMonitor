package com.example.hrmonitor.data.emergency

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class EmergencyAlertRepository(private val supabase: SupabaseClient) {

    suspend fun send(message: String) {
        val response = supabase.functions.invoke(
            function = "send-emergency-wa",
            body = buildJsonObject { put("message", message) },
            headers = Headers.build { append(HttpHeaders.ContentType, "application/json") }
        )
        if (!response.status.isSuccess()) error("server menjawab ${response.status.value}")
    }
}

object EmergencyMessage {
    const val DISCLAIMER =
        "Pesan ini dari prototipe pemantauan/peringatan dini, bukan alat diagnosis medis. " +
            "Jika darurat, hubungi 112."

    fun build(userName: String, bpmNow: Int, bpmAvg: Int, durationMs: Long): String =
        buildString {
            appendLine("⚠️ PERINGATAN DINI — Detak jantung di zona DANGER")
            appendLine()
            appendLine("${userName.ifBlank { "Pengguna" }} terdeteksi berada di zona DANGER selama ${formatDuration(durationMs)}.")
            appendLine("BPM terkini: $bpmNow | rata-rata selama zona DANGER: $bpmAvg")
            appendLine()
            appendLine("Mohon segera hubungi untuk memastikan kondisinya.")
            appendLine()
            append(DISCLAIMER)
        }

    fun formatDuration(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val m = total / 60
        val s = total % 60
        return when {
            m == 0L -> "$s detik"
            s == 0L -> "$m menit"
            else -> "$m menit $s detik"
        }
    }
}
