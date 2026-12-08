package com.example.hrmonitor.domain

sealed interface DangerEvent {
    data object None : DangerEvent
    data object Entered : DangerEvent
    data class EscalationDue(val durationMs: Long, val episodeId: Int) : DangerEvent
    data object Exited : DangerEvent
}

class DangerEpisodeTracker(
    private val escalationAfterMs: Long = ESCALATION_AFTER_MS,
    private val retryCooldownMs: Long = RETRY_COOLDOWN_MS,
    private val maxAttempts: Int = MAX_ATTEMPTS
) {
    companion object {
        const val ESCALATION_AFTER_MS = 90_000L   // 1,5 menit
        const val RETRY_COOLDOWN_MS = 30_000L
        const val MAX_ATTEMPTS = 3
    }

    var dangerStartTimeMs: Long? = null
        private set
    var emergencySent: Boolean = false
        private set
    var episodeId: Int = 0
        private set

    private var attempts = 0
    private var retryNotBeforeMs = 0L

    fun onState(state: HeartRateState?, nowMs: Long): DangerEvent {
        val start = dangerStartTimeMs
        if (state == HeartRateState.DANGER) {
            if (start == null) {
                dangerStartTimeMs = nowMs
                emergencySent = false
                attempts = 0
                retryNotBeforeMs = 0L
                episodeId++
                return DangerEvent.Entered
            }
            val duration = nowMs - start
            if (!emergencySent && duration >= escalationAfterMs &&
                nowMs >= retryNotBeforeMs && attempts < maxAttempts
            ) {
                emergencySent = true
                attempts++
                return DangerEvent.EscalationDue(duration, episodeId)
            }
            return DangerEvent.None
        }
        if (start != null) {
            reset()
            return DangerEvent.Exited
        }
        return DangerEvent.None
    }

    fun onSendFailed(episode: Int, nowMs: Long) {
        if (episode != episodeId || dangerStartTimeMs == null) return   // episode sudah berakhir/berganti
        emergencySent = false
        retryNotBeforeMs = nowMs + retryCooldownMs
    }

    fun reset() {
        dangerStartTimeMs = null
        emergencySent = false
        attempts = 0
        retryNotBeforeMs = 0L
    }
}

class StateStabilizer(private val confirmTicks: Int = 2) {
    private var stable: HeartRateState? = null
    private var candidate: HeartRateState? = null
    private var candidateTicks = 0

    fun update(raw: HeartRateState?): HeartRateState? {
        if (raw == null) { reset(); return null }
        val current = stable
        if (current == null) { stable = raw; return raw }
        if (raw == current) { candidate = null; candidateTicks = 0; return current }
        if (raw == candidate) candidateTicks++ else { candidate = raw; candidateTicks = 1 }
        if (candidateTicks >= confirmTicks) { stable = raw; candidate = null; candidateTicks = 0 }
        return stable
    }

    fun reset() { stable = null; candidate = null; candidateTicks = 0 }
}
