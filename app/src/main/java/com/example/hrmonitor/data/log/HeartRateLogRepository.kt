package com.example.hrmonitor.data.log

import com.example.hrmonitor.data.model.HeartRateLogInsert
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from

class HeartRateLogRepository(private val supabase: SupabaseClient) {
    suspend fun insert(userId: String, bpm: Int, state: String) {
        supabase.from("heart_rate_logs")
            .insert(HeartRateLogInsert(userId, bpm, state))
    }
}
