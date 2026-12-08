package com.example.hrmonitor.ui.dashboard

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hrmonitor.data.auth.AuthRepository
import com.example.hrmonitor.data.ble.BleHeartRateRepository
import com.example.hrmonitor.data.ble.BleState
import com.example.hrmonitor.data.emergency.EmergencyAlertRepository
import com.example.hrmonitor.data.emergency.EmergencyMessage
import com.example.hrmonitor.data.log.HeartRateLogRepository
import com.example.hrmonitor.domain.DangerEpisodeTracker
import com.example.hrmonitor.domain.DangerEvent
import com.example.hrmonitor.domain.HeartRateState
import com.example.hrmonitor.domain.StateStabilizer
import com.example.hrmonitor.ml.HeartRateFeatureExtractor
import com.example.hrmonitor.ml.HeartRateStateClassifier
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class DangerAlertUi(val bpm: Int, val maxHr: Int, val contactName: String?)

@OptIn(FlowPreview::class)
class DashboardViewModel(
    private val ble: BleHeartRateRepository,
    private val auth: AuthRepository,
    private val logs: HeartRateLogRepository,
    private val classifier: HeartRateStateClassifier,
    private val emergency: EmergencyAlertRepository,
    private val clock: () -> Long = SystemClock::elapsedRealtime
) : ViewModel() {

    companion object {
        const val WINDOW_SIZE = 300
        const val ADC_MAX = 4095.0
        private const val CHART_THROTTLE_MS = 40L
        private const val LOG_INTERVAL_MS = 10_000L
        private const val SMOOTHING = 5
        private val VALID_BPM = 30..220

        private const val CLASSIFY_INTERVAL_MS = 1_000L
        private const val STALE_DATA_MS = 5_000L
    }

    val bleState: StateFlow<BleState> = ble.state
    val profile = auth.profile

    private val _bpm = MutableStateFlow(0)

    private val _displayBpm = MutableStateFlow(0)
    val bpm: StateFlow<Int> = _displayBpm.asStateFlow()

    private val _heartRateState = MutableStateFlow<HeartRateState?>(null)
    val heartRateState: StateFlow<HeartRateState?> = _heartRateState.asStateFlow()

    val maxHr: StateFlow<Int?> = auth.profile
        .map { it?.let { p -> HeartRateState.maxHr(p.age) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _dangerAlert = MutableStateFlow<DangerAlertUi?>(null)
    val dangerAlert: StateFlow<DangerAlertUi?> = _dangerAlert.asStateFlow()

    val chartProducer = CartesianChartModelProducer()

    private val window = ArrayDeque<Int>()
    private val recentBpm = ArrayDeque<Int>()
    private val logBuffer = mutableListOf<Int>()
    private val chartTick = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    // ---- ML window & pelacakan DANGER (semua diakses dari main thread) ----
    private val bpmWindow = ArrayDeque<Int>()          // 1 titik/detik, maks BPM_WINDOW
    private var lastValidBpmAtMs = 0L
    private val stabilizer = StateStabilizer(confirmTicks = 2)
    private val dangerTracker = DangerEpisodeTracker()
    private var dangerBpmSum = 0L
    private var dangerBpmCount = 0

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            ble.samples.collect { s ->
                window.addLast(s.rawEcg)
                if (window.size > WINDOW_SIZE) window.removeFirst()

                if (s.bpm in VALID_BPM) {
                    recentBpm.addLast(s.bpm)
                    if (recentBpm.size > SMOOTHING) recentBpm.removeFirst()
                    _bpm.value = recentBpm.average().roundToInt()
                    lastValidBpmAtMs = clock()
                    logBuffer.add(s.bpm)
                } else {
                    recentBpm.clear()
                    _bpm.value = 0
                }
                chartTick.tryEmit(Unit)
            }
        }

        viewModelScope.launch {
            chartTick.sample(CHART_THROTTLE_MS).collect {
                val snapshot = window.toList()
                chartProducer.runTransaction { lineSeries { series(snapshot) } }
            }
        }

        viewModelScope.launch {
            while (true) {
                delay(LOG_INTERVAL_MS)
                val p = auth.profile.value ?: continue
                if (logBuffer.size < 3) { logBuffer.clear(); continue }
                val avg = logBuffer.average().roundToInt()
                logBuffer.clear()
                val state = _heartRateState.value ?: HeartRateState.classify(avg, p.age)
                runCatching { logs.insert(p.id, avg, state.name) }
                    .onFailure { _message.value = "Gagal simpan log: ${it.message}" }
            }
        }

        viewModelScope.launch {
            while (true) {
                delay(CLASSIFY_INTERVAL_MS)
                classifyTick()
            }
        }
    }

    // ------------------------------------------------------------------ ML + DANGER

    private fun classifyTick() {
        val p = auth.profile.value
        val now = clock()
        val bpmNow = _bpm.value
        val live = ble.state.value is BleState.Connected &&
            bpmNow > 0 && now - lastValidBpmAtMs <= STALE_DATA_MS

        if (live) {
            bpmWindow.addLast(bpmNow)
            while (bpmWindow.size > HeartRateFeatureExtractor.BPM_WINDOW) bpmWindow.removeFirst()
        } else {
            bpmWindow.clear()
        }

        val shown = when {
            bpmNow <= 0 -> 0
            live && bpmWindow.isNotEmpty() -> bpmWindow.average().roundToInt()
            else -> _displayBpm.value
        }
        _displayBpm.value = shown

        val tracked: HeartRateState? = when {
            p == null || bpmNow <= 0 -> {
                stabilizer.reset()
                _heartRateState.value = null
                null
            }
            !live -> {
                stabilizer.reset()
                null
            }
            else -> {
                val raw = classifier.classify(bpmWindow.toList(), window.toList(), p.age)
                stabilizer.update(raw).also { _heartRateState.value = it }
            }
        }
        handleDangerEpisode(tracked, now, shown)
    }

    private fun handleDangerEpisode(state: HeartRateState?, now: Long, bpmNow: Int) {
        val event = dangerTracker.onState(state, now)

        if (event is DangerEvent.Entered) {
            dangerBpmSum = 0; dangerBpmCount = 0
            val p = auth.profile.value
            _dangerAlert.value = DangerAlertUi(
                bpm = bpmNow,
                maxHr = HeartRateState.maxHr(p?.age ?: 0),
                contactName = if (p?.emergencyContactPhone.isNullOrBlank()) null
                else p?.emergencyContactName?.takeIf { it.isNotBlank() }
            )
        }
        if (state == HeartRateState.DANGER) { dangerBpmSum += bpmNow; dangerBpmCount++ }

        when (event) {
            is DangerEvent.EscalationDue -> sendEmergency(event, bpmNow)
            DangerEvent.Exited -> { _dangerAlert.value = null; dangerBpmSum = 0; dangerBpmCount = 0 }
            else -> Unit
        }
    }

    private fun sendEmergency(event: DangerEvent.EscalationDue, bpmNow: Int) {
        val p = auth.profile.value
        if (p == null || p.emergencyContactPhone.isNullOrBlank()) {
            _message.value = "Kontak darurat belum diatur — pesan tidak terkirim"
            return
        }
        val avg = if (dangerBpmCount > 0) (dangerBpmSum.toDouble() / dangerBpmCount).roundToInt() else bpmNow
        val text = EmergencyMessage.build(p.fullName, bpmNow, avg, event.durationMs)
        val who = p.emergencyContactName?.takeIf { it.isNotBlank() } ?: "kontak darurat"

        viewModelScope.launch {
            runCatching { emergency.send(text) }
                .onSuccess { _message.value = "Pesan darurat dikirim ke $who" }
                .onFailure {
                    dangerTracker.onSendFailed(event.episodeId, clock())   // boleh dicoba lagi setelah cooldown
                    _message.value = "Gagal mengirim pesan darurat: ${it.message}"
                }
        }
    }

    private fun resetDangerTracking() {
        dangerTracker.reset()
        stabilizer.reset()
        bpmWindow.clear()
        dangerBpmSum = 0; dangerBpmCount = 0
        _dangerAlert.value = null
    }

    fun dismissDangerAlert() { _dangerAlert.value = null }

    // ------------------------------------------------------------------ existing API

    fun connect() = ble.start()
    fun disconnect() { ble.disconnect(); resetDangerTracking() }
    fun clearMessage() { _message.value = null }

    fun signOut(onDone: () -> Unit) {
        ble.disconnect()
        resetDangerTracking()
        viewModelScope.launch {
            runCatching { auth.signOut() }
            onDone()
        }
    }

    override fun onCleared() {
        ble.disconnect()
        super.onCleared()
    }
}
