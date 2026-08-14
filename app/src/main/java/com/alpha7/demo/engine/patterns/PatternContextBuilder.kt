package com.alpha7.demo.engine.patterns

import com.alpha7.demo.data.FeatureVector
import com.alpha7.demo.data.MarketData

object PatternContextBuilder {
    fun build(features: FeatureVector, market: MarketData, priceHistory: List<Double>): CandlePatternEngine.PatternContext {
        val trend = when {
            features.momentum5m > 0.3 && features.emaAlignment > 0.5 -> "STRONG_UPTREND"
            features.momentum5m > 0.15 || features.emaAlignment > 0.3 -> "UPTREND"
            features.momentum5m < -0.3 && features.emaAlignment < -0.5 -> "STRONG_DOWNTREND"
            features.momentum5m < -0.15 || features.emaAlignment < -0.3 -> "DOWNTREND"
            else -> "RANGE"
        }
        val recent = priceHistory.takeLast(60)
        val recentHigh = recent.maxOrNull() ?: market.price
        val recentLow = recent.minOrNull() ?: market.price
        val range = recentHigh - recentLow
        val atSupport = if (range > 0) market.price <= recentLow + range * 0.15 else false
        val atResistance = if (range > 0) market.price >= recentHigh - range * 0.15 else false
        val rvol = features.volumeRatio
        val volumeConfirmed = rvol > 1.5
        val atrRatio = if (features.atr > 0) features.atr1mPercent / (features.atrPercent + 0.001) else 0.5
        val htfAligned = features.mtfAlignment > 0.5
        val liquiditySweep = if (recent.size > 2) {
            val prevLow = recent.dropLast(1).minOrNull() ?: recentLow
            val prevHigh = recent.dropLast(1).maxOrNull() ?: recentHigh
            (market.price < prevLow * 1.002 && features.momentum1m > 0) ||
            (market.price > prevHigh * 0.998 && features.momentum1m < 0)
        } else false
        val mid = (market.bid + market.ask) / 2.0
        val spreadBps = if (mid > 0) (market.ask - market.bid) / mid * 10000.0 else 0.0

        return CandlePatternEngine.PatternContext(
            trend = trend, atSupport = atSupport, atResistance = atResistance,
            volumeConfirmed = volumeConfirmed, atrRatio = atrRatio,
            htfAligned = htfAligned, liquiditySweep = liquiditySweep,
            spreadBps = spreadBps, rvol = rvol
        )
    }
}
