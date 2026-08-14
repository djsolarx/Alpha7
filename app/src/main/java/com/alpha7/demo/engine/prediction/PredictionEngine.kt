package com.alpha7.demo.engine.prediction

import com.alpha7.demo.data.FeatureVector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

data class ModelStatus(
    val trained: Boolean = false,
    val samples: Int = 0,
    val featureCount: Int = 0,
    val brier: Double = 0.0,
    val baseRate: Double = 0.5,
    val calibrationError: Double = 0.0,
    val lastTrainedAt: Long = 0L,
    val message: String = "NOT_TRAINED"
)

class PredictionEngine {
    companion object {
        const val HORIZON = 5
        const val LABEL_THRESHOLD_PCT = 0.02
        const val MIN_SAMPLES = 200
        const val FEATURE_COUNT = 8
    }

    private val _status = MutableStateFlow(ModelStatus())
    val status: StateFlow<ModelStatus> = _status

    private var trained = false
    private val w = DoubleArray(FEATURE_COUNT)
    private var bias = 0.0
    private val mean = DoubleArray(FEATURE_COUNT)
    private val std = DoubleArray(FEATURE_COUNT) { 1.0 }
    private var plattA = 1.0
    private var plattB = 0.0

    fun train(histories: List<List<Double>>) {
        val xs = ArrayList<DoubleArray>(); val ys = ArrayList<Double>()
        for (h in histories) {
            val n = h.size
            if (n < 320 + HORIZON) continue
            for (i in 320 until n - HORIZON) {
                xs.add(featuresAt(h, i))
                val fut = (h[i + HORIZON] / h[i] - 1.0) * 100.0
                ys.add(if (fut > LABEL_THRESHOLD_PCT) 1.0 else 0.0)
            }
        }
        val n = xs.size
        if (n < MIN_SAMPLES) {
            trained = false
            _status.value = ModelStatus(false, n, FEATURE_COUNT, message = "INSUFFICIENT_DATA")
            return
        }
        for (j in 0 until FEATURE_COUNT) {
            var m = 0.0; for (x in xs) m += x[j]; m /= n
            var v = 0.0; for (x in xs) v += (x[j] - m) * (x[j] - m); v /= n
            mean[j] = m; std[j] = if (sqrt(v) > 1e-9) sqrt(v) else 1.0
        }
        val cut = (n * 0.8).toInt()
        val valCount = (n - cut).coerceAtLeast(1)
        for (j in 0 until FEATURE_COUNT) w[j] = 0.0
        bias = 0.0
        repeat(60) {
            for (idx in 0 until cut) {
                val x = stand(xs[idx])
                val err = sigmoid(dot(x) + bias) - ys[idx]
                for (j in 0 until FEATURE_COUNT) w[j] -= 0.05 * (err * x[j] + 0.001 * w[j])
                bias -= 0.05 * err
            }
        }
        plattA = 1.0; plattB = 0.0
        repeat(40) {
            var dA = 0.0; var dB = 0.0
            for (idx in cut until n) {
                val p = sigmoid(dot(stand(xs[idx])) + bias).coerceIn(1e-6, 1 - 1e-6)
                val logit = ln(p / (1 - p))
                val q = 1.0 / (1.0 + exp(-(plattA * logit + plattB)))
                val err = q - ys[idx]
                dA += err * logit; dB += err
            }
            plattA -= 0.1 * dA / valCount; plattB -= 0.1 * dB / valCount
        }
        var brier = 0.0
        val binP = DoubleArray(5); val binY = DoubleArray(5); val binC = IntArray(5)
        for (idx in cut until n) {
            val q = calibrated(sigmoid(dot(stand(xs[idx])) + bias))
            brier += (q - ys[idx]) * (q - ys[idx])
            val b = (q * 5).toInt().coerceIn(0, 4)
            binP[b] += q; binY[b] += ys[idx]; binC[b]++
        }
        brier /= valCount
        var ece = 0.0
        for (b in 0 until 5) if (binC[b] > 0) ece += (binC[b].toDouble() / valCount) * abs(binP[b] / binC[b] - binY[b] / binC[b])
        trained = true
        _status.value = ModelStatus(true, n, FEATURE_COUNT, brier, ys.average(), ece, System.currentTimeMillis(), "TRAINED")
    }

    fun calibratedPUp(f: FeatureVector): Double? {
        if (!trained) return null
        val x = stand(featuresFromVector(f))
        return calibrated(sigmoid(dot(x) + bias)).coerceIn(0.02, 0.98)
    }

    private fun featuresAt(h: List<Double>, i: Int): DoubleArray {
        val m3 = if (i >= 3) (h[i] / h[i - 3] - 1) * 100 else 0.0
        val m6 = if (i >= 6) (h[i] / h[i - 6] - 1) * 100 else 0.0
        val m12 = if (i >= 12) (h[i] / h[i - 12] - 1) * 100 else 0.0
        val m60 = if (i >= 60) (h[i] / h[i - 60] - 1) * 100 else 0.0
        val m300 = if (i >= 300) (h[i] / h[i - 300] - 1) * 100 else 0.0
        val rsi = rsiCalc(h, i, 14)
        val vol = volRegime(h, i)
        val mtf = (sgn(m12) + sgn(m60) + sgn(m300)) / 3.0
        return doubleArrayOf(m3, m6, m12, rsi - 50, (vol - 1) * 100, mtf, m60, m300)
    }

    private fun featuresFromVector(f: FeatureVector): DoubleArray {
        return doubleArrayOf(
            f.momentum3, f.momentum6, f.momentum12, f.rsi - 50.0, 
            (f.volatilityRegime - 1.0) * 100.0, f.mtfAlignment,
            f.momentum1m, f.momentum5m
        )
    }

    private fun sgn(v: Double) = when { v > 0.02 -> 1.0; v < -0.02 -> -1.0; else -> 0.0 }
    private fun rsiCalc(h: List<Double>, i: Int, p: Int): Double {
        if (i < p) return 50.0
        var g = 0.0; var l = 0.0
        for (k in i - p + 1..i) { val d = h[k] - h[k - 1]; if (d > 0) g += d else l -= d }
        return if (l == 0.0) 100.0 else 100.0 - 100.0 / (1.0 + g / l)
    }
    private fun volRegime(h: List<Double>, i: Int): Double {
        if (i < 30) return 1.0
        val a = sd((i - 9..i).map { h[it] / h[it - 1] - 1 })
        val b = sd((i - 29..i - 10).map { h[it] / h[it - 1] - 1 })
        return if (b > 0) a / b else 1.0
    }
    private fun sd(v: List<Double>): Double {
        if (v.size < 2) return 0.0
        val m = v.average()
        return sqrt(v.map { (it - m) * (it - m) }.average())
    }

    private fun stand(x: DoubleArray): DoubleArray {
        val o = DoubleArray(FEATURE_COUNT)
        for (j in 0 until FEATURE_COUNT) o[j] = (x[j] - mean[j]) / std[j]
        return o
    }
    private fun dot(x: DoubleArray): Double { var s = 0.0; for (i in x.indices) s += w[i] * x[i]; return s }
    private fun sigmoid(z: Double) = 1.0 / (1.0 + exp(-z))
    private fun calibrated(p: Double): Double {
        val cl = p.coerceIn(1e-6, 1 - 1e-6)
        val logit = ln(cl / (1 - cl))
        return 1.0 / (1.0 + exp(-(plattA * logit + plattB)))
    }
}
