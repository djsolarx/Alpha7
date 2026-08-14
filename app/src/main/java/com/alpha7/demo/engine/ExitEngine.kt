package com.alpha7.demo.engine

import com.alpha7.demo.data.ExitReason
import com.alpha7.demo.data.FeatureVector
import com.alpha7.demo.data.PositionV2

class ExitEngine {
    companion object {
        const val EV_COLLAPSE_TICKS = 3
        const val PROBABILITY_COLLAPSE_RATIO = 0.6
        const val TIME_STOP_TICKS = 120        // 2 minuty dla horyzontu minutowego
        const val TIME_STOP_MIN_PROFIT = 0.1
        const val TAKE_PROFIT_PCT = 1.5
        const val TRAILING_ATR_MULTIPLIER = 2.0
        const val HARD_STOP_PCT = -1.5
    }

    data class ExitDecision(val shouldExit: Boolean, val reason: ExitReason)

    fun evaluateExit(
        position: PositionV2, currentPrice: Double, currentEV: Double,
        currentAlphaScore: Int, features: FeatureVector, allPositions: List<PositionV2>,
        maxPositions: Int, betterOpportunityEV: Double, currentTick: Int
    ): ExitDecision {
        val pnlPercent = position.unrealizedPnlPercent
        val ticksHeld = currentTick - position.entryTick

        // Hard stop - bezpieczeństwo kapitału
        if (pnlPercent <= HARD_STOP_PCT) return ExitDecision(true, ExitReason.TRAILING_STOP)

        // EV collapse - przewaga zniknęła
        if (position.evCollapseTicks >= EV_COLLAPSE_TICKS) return ExitDecision(true, ExitReason.EV_COLLAPSE)

        // Probability collapse - score spadł istotnie
        if (currentAlphaScore < position.entryAlphaScore * PROBABILITY_COLLAPSE_RATIO) return ExitDecision(true, ExitReason.PROBABILITY_COLLAPSE)

        // Take profit
        if (pnlPercent >= TAKE_PROFIT_PCT) return ExitDecision(true, ExitReason.TAKE_PROFIT)

        // Trailing stop oparty na ATR 1m (nie 1s)
        val atrPrice = currentPrice * (features.atr1mPercent / 100.0)
        val trailingStopLevel = position.peakPrice - atrPrice * TRAILING_ATR_MULTIPLIER
        if (ticksHeld > 5 && currentPrice <= trailingStopLevel && pnlPercent < TAKE_PROFIT_PCT) {
            return ExitDecision(true, ExitReason.TRAILING_STOP)
        }

        // Time stop - przewaga nie zrealizowała się w 2 minuty
        if (ticksHeld > TIME_STOP_TICKS && pnlPercent < TIME_STOP_MIN_PROFIT) return ExitDecision(true, ExitReason.TIME_STOP)

        // Rotacja - lepsza okazja
        if (allPositions.size >= maxPositions && betterOpportunityEV > currentEV * 3 && currentEV < 0.1) {
            return ExitDecision(true, ExitReason.OPPORTUNITY_ROTATION)
        }

        return ExitDecision(false, ExitReason.TAKE_PROFIT)
    }
}
