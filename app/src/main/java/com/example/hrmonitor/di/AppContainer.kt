package com.example.hrmonitor.di

import android.content.Context
import com.example.hrmonitor.data.SupabaseProvider
import com.example.hrmonitor.data.auth.AuthRepository
import com.example.hrmonitor.data.ble.BleHeartRateRepository
import com.example.hrmonitor.data.emergency.EmergencyAlertRepository
import com.example.hrmonitor.data.export.ExportManager
import com.example.hrmonitor.data.log.HeartRateLogRepository
import com.example.hrmonitor.data.planner.JournalRepository
import com.example.hrmonitor.data.planner.RecapRepository
import com.example.hrmonitor.data.planner.TodoRepository
import com.example.hrmonitor.data.social.ChatRepository
import com.example.hrmonitor.data.social.SocialRepository
import com.example.hrmonitor.ml.HeartRateStateClassifier
import com.example.hrmonitor.ml.TfLiteHeartRateClassifier

class AppContainer(context: Context) {
    private val supabase = SupabaseProvider.client
    val authRepository = AuthRepository(supabase)
    val logRepository = HeartRateLogRepository(supabase)
    val bleRepository = BleHeartRateRepository(context.applicationContext)
    val emergencyRepository = EmergencyAlertRepository(supabase)
    val journalRepository = JournalRepository(supabase)
    val todoRepository = TodoRepository(supabase)
    val recapRepository = RecapRepository(supabase)
    val socialRepository = SocialRepository(supabase)
    val chatRepository = ChatRepository(supabase)
    val exportManager = ExportManager(context.applicationContext)
    val stateClassifier: HeartRateStateClassifier = TfLiteHeartRateClassifier(context.applicationContext)
}
