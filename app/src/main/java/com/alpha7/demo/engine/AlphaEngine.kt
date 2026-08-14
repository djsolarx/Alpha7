package com.alpha7.demo.engine

import com.alpha7.demo.data.AlphaScoreBreakdown
import com.alpha7.demo.data.EVCaculation
import com.alpha7.demo.data.FeatureVector
import com.alpha7.demo.data.MarketData
import kotlin.math.exp

class AlphaEngine {
    companion object {
        const val TRADING_FEE = 0.0004
        const val EST_SLIPPAGE = 0.0003
        const val MIN_EV_THRESHOLD = 0.02
    }

    private val evEngine = EVEngine()

    fun calculateAlphaScore(features: FeatureVector): AlphaScoreBreakdown {
        val momentumScore = normalizeToScore(
            features.momentum6 * 0.3 + features.momentum3 * 0.2 +
            features.momentum12 * 0.2 + features.momentum1m * 0.3
        )
        val volumeScore = normalizeToScore(features.volumeRatio - 1.0)
        val orderFlowScore = normalizeToScore(features.obImbalance)
        val trendScore = normalizeToScore(features.trendStrength * 0.6 + features.momentum5m * 0.4)
        val riskScore = normalizeToScore(1.0 / (features.atrPercent + 0.1))
        val alignmentScore = (((features.mtfAlignment + 1.0) / 2.0) * 100).toInt().coerceIn(0, 100)
        val totalScore = ((
            momentumScore * 0.25 + volumeScore * 0.15 + orderFlowScore * 0.18 +
            trendScore * 0.12 + riskScore * 0.10 + alignmentScore * 0.10
        ) * 10).toInt().coerceIn(0, 1000)
        val patternBonus = if (features.hasStrongCandlePattern) 50 else if (features.candlePatternScore > 50) 20 else 0
        val finalScore = (totalScore + patternBonus).coerceIn(0, 1000)
        android.util.Log.d("ALPHA7_SCORE", "${Thread.currentThread().name}: totalScore=$totalScore, patternBonus=$patternBonus, finalScore=$finalScore")
        return AlphaScoreBreakdown(momentumScore, volumeScore, orderFlowScore, trendScore, riskScore, finalScore)
    }

    private fun normalizeToScore(value: Double): Int {
        val normalized = 1.0 / (1.0 + exp(-value * 2))
        return (normalized * 100).toInt().coerceIn(0, 100)
    }

    // FAZA 4: EV liczony przez EVEngine na kalibrowanym P
    fun calculateEV(pWin: Double, features: FeatureVector, market: MarketData): EVCaculation =
        evEngine.compute(pWin, features, market)

    fun calculateEV(score: AlphaScoreBreakdown, features: FeatureVector, market: MarketData): EVCaculation =
        calculateEV(score.probabilityOfWin(), features, market)
}
