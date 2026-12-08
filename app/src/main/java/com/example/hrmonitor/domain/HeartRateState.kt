package com.example.hrmonitor.domain

import kotlin.math.roundToInt

enum class HeartRateState(val label: String, val fromPct: Int, val toPct: Int) {
    NORMAL("Normal", 0, 70),
    EXERCISE("Exercise", 70, 90),
    DANGER("Danger", 90, 100);

    fun zoneText(age: Int): String {
        val max = maxHr(age)
        val lo = (max * fromPct / 100.0).roundToInt()
        val hi = (max * toPct / 100.0).roundToInt()
        return when (this) {
            NORMAL -> "< $hi bpm"
            DANGER -> "> $lo bpm"
            EXERCISE -> "$lo–$hi bpm"
        }
    }

    companion object {
        fun maxHr(age: Int): Int = (220 - age).coerceAtLeast(1)

        fun classify(bpm: Int, age: Int): HeartRateState {
            val pct = bpm * 100.0 / maxHr(age)
            return when {
                pct < 70.0 -> NORMAL
                pct <= 90.0 -> EXERCISE
                else -> DANGER
            }
        }
    }
}
