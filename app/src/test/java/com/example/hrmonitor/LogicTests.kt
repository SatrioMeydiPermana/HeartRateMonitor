package com.example.hrmonitor

import com.example.hrmonitor.data.emergency.EmergencyMessage
import com.example.hrmonitor.domain.DangerEpisodeTracker
import com.example.hrmonitor.domain.DangerEvent
import com.example.hrmonitor.domain.HeartRateState
import com.example.hrmonitor.domain.PhoneNumber
import com.example.hrmonitor.ml.HeartRateFeatureExtractor
import org.junit.Assert.*
import org.junit.Test

class PhoneNumberTest {
    @Test fun normalizes() {
        assertEquals("6281234567890", PhoneNumber.normalizeWa("0812-3456-7890"))
        assertEquals("6281234567890", PhoneNumber.normalizeWa("+62 812 3456 7890"))
        assertEquals("6281234567890", PhoneNumber.normalizeWa("6281234567890"))
        assertEquals("6281234567890", PhoneNumber.normalizeWa("81234567890"))
        assertEquals("6281234567890", PhoneNumber.normalizeWa("0062 81234567890"))
    }
    @Test fun rejectsInvalid() {
        assertNull(PhoneNumber.normalizeWa(""))
        assertNull(PhoneNumber.normalizeWa("abc"))
        assertNull(PhoneNumber.normalizeWa("0212345678"))
        assertNull(PhoneNumber.normalizeWa("08123"))
        assertNull(PhoneNumber.normalizeWa("+1 415 555 0100"))
    }
}

class DangerEpisodeTrackerTest {
    private val D = HeartRateState.DANGER

    @Test fun entersOncePerEpisode() {
        val t = DangerEpisodeTracker()
        assertEquals(DangerEvent.Entered, t.onState(D, 0))
        assertEquals(DangerEvent.None, t.onState(D, 1_000))
        assertEquals(0L, t.dangerStartTimeMs)
    }

    @Test fun escalatesAfter90sExactlyOnce() {
        val t = DangerEpisodeTracker()
        t.onState(D, 0)
        assertEquals(DangerEvent.None, t.onState(D, 89_999))
        val e = t.onState(D, 90_000)
        assertTrue(e is DangerEvent.EscalationDue)
        assertEquals(90_000L, (e as DangerEvent.EscalationDue).durationMs)
        assertEquals(DangerEvent.None, t.onState(D, 91_000))
        assertEquals(DangerEvent.None, t.onState(D, 200_000))
    }

    @Test fun exitResetsAndNewEpisodeCanEscalateAgain() {
        val t = DangerEpisodeTracker()
        t.onState(D, 0); t.onState(D, 90_000)
        assertEquals(DangerEvent.Exited, t.onState(HeartRateState.NORMAL, 100_000))
        assertNull(t.dangerStartTimeMs)
        assertFalse(t.emergencySent)
        assertEquals(DangerEvent.Entered, t.onState(D, 110_000))
        assertTrue(t.onState(D, 200_000) is DangerEvent.EscalationDue)
    }

    @Test fun nullStateCountsAsExit() {
        val t = DangerEpisodeTracker()
        t.onState(D, 0)
        assertEquals(DangerEvent.Exited, t.onState(null, 5_000))
        assertEquals(DangerEvent.None, t.onState(null, 6_000))
    }

    @Test fun retriesAfterCooldownOnlyWithinSameEpisode() {
        val t = DangerEpisodeTracker(retryCooldownMs = 30_000, maxAttempts = 2)
        t.onState(D, 0)
        val first = t.onState(D, 90_000) as DangerEvent.EscalationDue
        t.onSendFailed(first.episodeId, 90_000)
        assertEquals(DangerEvent.None, t.onState(D, 100_000))
        assertTrue(t.onState(D, 120_000) is DangerEvent.EscalationDue)
        t.onSendFailed(first.episodeId, 120_000)
        assertEquals(DangerEvent.None, t.onState(D, 200_000))
    }

    @Test fun staleFailureFromOldEpisodeIsIgnored() {
        val t = DangerEpisodeTracker()
        t.onState(D, 0)
        val old = t.onState(D, 90_000) as DangerEvent.EscalationDue
        t.onState(HeartRateState.NORMAL, 95_000)
        t.onState(D, 100_000)
        t.onSendFailed(old.episodeId, 101_000)
        assertFalse(t.emergencySent)
        assertEquals(DangerEvent.None, t.onState(D, 102_000))
    }
}

class FeatureExtractorTest {
    @Test fun matchesPythonReference() {
        val bpm = listOf(72, 74, 73, 75, 78, 80, 83, 85, 88, 90, 93, 95, 97, 100, 102)
        val ecg = List(300) { i -> 2048 + ((i * 37) % 200) - 100 + if (i % 50 == 0) 800 else 0 }
        val f = HeartRateFeatureExtractor.extract(bpm, ecg, 20)!!
        val expected = floatArrayOf(85.666664f, 9.870270f, 30f, 0.428333f, 120.73352f, 949f)
        for (i in expected.indices) assertEquals(expected[i], f[i], 0.01f)
    }

    @Test fun rejectsInvalidInput() {
        val ecg = List(300) { 2048 }
        assertNull(HeartRateFeatureExtractor.extract(listOf(70, 72), ecg, 20))
        assertNull(HeartRateFeatureExtractor.extract(listOf(70, 72, 71, 73, 0), ecg, 20))
        assertNull(HeartRateFeatureExtractor.extract(List(10) { 70 }, ecg, 3))
        assertNull(HeartRateFeatureExtractor.extract(List(10) { 70 }, List(10) { 2048 }, 20))
    }
}

class HeartRateStateTest {
    @Test fun ruleFallbackBoundaries() {          // umur 20 -> maxHr 200
        assertEquals(HeartRateState.NORMAL, HeartRateState.classify(139, 20))
        assertEquals(HeartRateState.EXERCISE, HeartRateState.classify(140, 20))
        assertEquals(HeartRateState.EXERCISE, HeartRateState.classify(180, 20))
        assertEquals(HeartRateState.DANGER, HeartRateState.classify(181, 20))
    }
    @Test fun messageContainsKeyInfo() {
        val m = EmergencyMessage.build("Budi", 175, 170, 95_000)
        assertTrue(m.contains("DANGER") && m.contains("175") && m.contains("170"))
        assertTrue(m.contains("1 menit 35 detik") && m.contains("bukan alat diagnosis medis"))
    }
}
