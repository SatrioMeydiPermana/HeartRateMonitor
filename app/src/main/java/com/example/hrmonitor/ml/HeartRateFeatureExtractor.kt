package com.example.hrmonitor.ml

import com.example.hrmonitor.domain.HeartRateState
import kotlin.math.sqrt

object HeartRateFeatureExtractor {
    val FEATURE_NAMES = listOf("mean_bpm", "std_bpm", "delta_bpm", "hr_ratio", "ecg_std", "ecg_range")
    const val FEATURE_COUNT = 6

    const val BPM_WINDOW = 15
    const val MIN_BPM_POINTS = 5
    const val MIN_ECG_POINTS = 100
    val VALID_BPM = 30..220
    val VALID_AGE = 5..120

    fun isValidBpm(bpm: List<Int>) = bpm.isNotEmpty() && bpm.all { it in VALID_BPM }

    fun extract(bpm: List<Int>, ecg: List<Int>, age: Int): FloatArray? {
        if (age !in VALID_AGE) return null
        if (bpm.size < MIN_BPM_POINTS || ecg.size < MIN_ECG_POINTS) return null
        if (!isValidBpm(bpm)) return null

        val mean = bpm.average()
        val std = populationStd(bpm.map { it.toDouble() }, mean)
        val delta = (bpm.last() - bpm.first()).toDouble()
        val ratio = mean / HeartRateState.maxHr(age)

        val ecgD = ecg.map { it.toDouble() }
        val ecgStd = populationStd(ecgD, ecgD.average())
        val ecgRange = (ecg.max() - ecg.min()).toDouble()

        return floatArrayOf(
            mean.toFloat(), std.toFloat(), delta.toFloat(), ratio.toFloat(),
            ecgStd.toFloat(), ecgRange.toFloat()
        )
    }

    private fun populationStd(values: List<Double>, mean: Double): Double {
        var s = 0.0
        for (v in values) { val d = v - mean; s += d * d }
        return sqrt(s / values.size)
    }
}
