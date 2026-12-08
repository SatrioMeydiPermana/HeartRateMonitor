package com.example.hrmonitor.ml

import android.content.Context
import android.util.Log
import com.example.hrmonitor.domain.HeartRateState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

interface HeartRateStateClassifier {
    fun classify(bpmWindow: List<Int>, ecgWindow: List<Int>, age: Int): HeartRateState?
}

@Serializable
data class ScalerParams(
    val features: List<String>,
    val classes: List<String>,
    val mean: List<Float>,
    val scale: List<Float>,
    val min: List<Float>? = null,
    val max: List<Float>? = null
) {
    fun isCompatible(): Boolean =
        features == HeartRateFeatureExtractor.FEATURE_NAMES &&
            mean.size == HeartRateFeatureExtractor.FEATURE_COUNT &&
            scale.size == HeartRateFeatureExtractor.FEATURE_COUNT &&
            scale.all { it.isFinite() && it != 0f } &&
            (min == null || min.size == HeartRateFeatureExtractor.FEATURE_COUNT) &&
            (max == null || max.size == HeartRateFeatureExtractor.FEATURE_COUNT) &&
            mean.all { it.isFinite() } &&
            classes.isNotEmpty() &&
            classes.all { c -> HeartRateState.entries.any { it.name == c } }
}

class TfLiteHeartRateClassifier(context: Context) : HeartRateStateClassifier, AutoCloseable {

    companion object {
        private const val TAG = "HrStateClassifier"
        const val MODEL_ASSET = "hr_state_model.tflite"
        const val SCALER_ASSET = "hr_state_scaler.json"

        private val DEFAULT_MIN = floatArrayOf(40f, 0f, -60f, 0.15f, 100f, 300f)
        private val DEFAULT_MAX = floatArrayOf(215f, 20f, 60f, 1.05f, 1500f, 4095f)
    }

    private var interpreter: Interpreter? = null
    private var scaler: ScalerParams? = null

    val modelReady: Boolean get() = interpreter != null && scaler != null

    init {
        runCatching {
            val assets = context.applicationContext.assets
            val params = Json { ignoreUnknownKeys = true }.decodeFromString<ScalerParams>(
                assets.open(SCALER_ASSET).bufferedReader().use { it.readText() }
            )
            require(params.isCompatible()) { "scaler tidak cocok dengan ekstraktor fitur" }

            val bytes = assets.open(MODEL_ASSET).use { it.readBytes() }
            val buf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
            buf.put(bytes).rewind()
            val interp = Interpreter(buf, Interpreter.Options().setNumThreads(1))

            val outShape = interp.getOutputTensor(0).shape()
            require(outShape.size == 2 && outShape[1] == params.classes.size) { "bentuk output model tidak cocok" }
            require(interp.getInputTensor(0).shape().last() == HeartRateFeatureExtractor.FEATURE_COUNT) {
                "bentuk input model tidak cocok"
            }
            scaler = params
            interpreter = interp
            Log.i(TAG, "Model ML dimuat. scaler.mean=${params.mean} kelas=${params.classes}")
        }.onFailure {
            Log.w(TAG, "Model ML belum siap, memakai fallback aturan: ${it.message}")
            interpreter?.close(); interpreter = null; scaler = null
        }
    }

    @Synchronized
    override fun classify(bpmWindow: List<Int>, ecgWindow: List<Int>, age: Int): HeartRateState? {
        if (age !in HeartRateFeatureExtractor.VALID_AGE) return null
        if (!HeartRateFeatureExtractor.isValidBpm(bpmWindow)) return null
        val ruleBased = HeartRateState.classify(bpmWindow.average().roundToInt(), age)

        val features = HeartRateFeatureExtractor.extract(bpmWindow, ecgWindow, age) ?: return ruleBased
        val interp = interpreter
        val sc = scaler
        if (interp == null || sc == null) return ruleBased

        return runCatching {
            val input = Array(1) { FloatArray(HeartRateFeatureExtractor.FEATURE_COUNT) { i ->
                val lo = sc.min?.get(i) ?: DEFAULT_MIN[i]
                val hi = sc.max?.get(i) ?: DEFAULT_MAX[i]
                (features[i].coerceIn(lo, hi) - sc.mean[i]) / sc.scale[i]
            } }
            val output = Array(1) { FloatArray(sc.classes.size) }
            interp.run(input, output)

            val probs = output[0]
            if (probs.any { it.isNaN() || it.isInfinite() }) return@runCatching ruleBased
            val best = probs.indices.maxByOrNull { probs[it] } ?: return@runCatching ruleBased
            val ml = HeartRateState.valueOf(sc.classes[best])
            val ratio = features[3]   // mean BPM / Max HR
            val result = when {
                ratio >= 0.90f -> HeartRateState.DANGER
                ml == HeartRateState.DANGER && ratio < 0.80f -> ruleBased
                else -> ml
            }
            Log.d(TAG, "fitur=${features.joinToString { "%.2f".format(it) }} probs=${probs.joinToString { "%.2f".format(it) }} ml=$ml rule=$ruleBased hasil=$result")
            result
        }.getOrElse {
            Log.w(TAG, "Inferensi gagal, fallback aturan: ${it.message}")
            ruleBased
        }
    }

    override fun close() {
        interpreter?.close(); interpreter = null
    }
}
