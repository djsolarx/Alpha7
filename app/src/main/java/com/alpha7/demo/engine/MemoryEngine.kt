package com.alpha7.demo.engine

import com.alpha7.demo.data.Direction
import com.alpha7.demo.data.FeatureVector
import com.alpha7.demo.data.MarketRegime
import com.alpha7.demo.data.MarketSituation
import com.alpha7.demo.data.MemoryStats

/**
 * ALPHA7 REAL CORE v0.1 - HONEST MODE
 * Sytuacje sa zapisywane z prawdziwych feature'ow.
 * Outcome'y NIE sa losowane - beda dopisywane z prawdziwych cen
 * po przebudowie ViewModel (Phase 1B: CandleEngine + price tracking).
 */
class MemoryEngine {

    private val situations = mutableListOf<MarketSituation>()
    private var situationCounter = 0

    fun recordSituation(symbol: String, features: FeatureVector, regime: MarketRegime): MarketSituation {
        situationCounter++
        val summary = "M6:${String.format("%.2f%%", features.momentum6)} " +
            "Vol:${String.format("%.1fx", features.volumeRatio)} " +
            "ATR:${String.format("%.2f%%", features.atrPercent)} " +
            "RSI:${String.format("%.0f", features.rsi)}"
        val situation = MarketSituation(
            id = "SIT-$situationCounter",
            timestamp = System.currentTimeMillis(),
            symbol = symbol,
            marketRegime = regime,
            featureSummary = summary,
            outcome = null
        )
        situations.add(0, situation)
        if (situations.size > 100) situations.removeAt(situations.size - 1)
        return situation
    }

    /**
     * v0.1: brak losowych outcome'ow.
     * Zwraca 0, dopoki nie podlaczymy prawdziwego sledzenia cen.
     */
    fun assignOutcome(): Int = 0

    fun detectRegime(features: FeatureVector?): MarketRegime {
        if (features == null) return MarketRegime.SIDEWAYS
        return when {
            features.volatilityRegime > 2.0 -> MarketRegime.MOMENTUM_BURST
            features.volatilityRegime > 1.5 -> MarketRegime.HIGH_VOLATILITY
            features.volatilityRegime < 0.5 -> MarketRegime.LOW_VOLATILITY
            features.momentum6 > 0.5 -> MarketRegime.BULL_TREND
            features.momentum6 < -0.5 -> MarketRegime.BEAR_TREND
            else -> MarketRegime.SIDEWAYS
        }
    }

    fun getStats(): MemoryStats {
        val withOutcome = situations.filter { it.outcome != null }
        return MemoryStats(
            totalSituations = situations.size,
            situationsWithOutcome = withOutcome.size,
            avgSimilarity = 0.0,
            upOutcomes = withOutcome.count { it.outcome?.direction == Direction.UP },
            flatOutcomes = withOutcome.count { it.outcome?.direction == Direction.FLAT },
            downOutcomes = withOutcome.count { it.outcome?.direction == Direction.DOWN },
            currentRegime = if (situations.isNotEmpty()) situations.first().marketRegime else MarketRegime.SIDEWAYS
        )
    }

    fun getSituations(): List<MarketSituation> = situations.toList()
}
