package com.alpha7.demo.data

import kotlin.math.abs

class TradingEngine {
    companion object {
        const val ATR_PERIOD = 14
        const val ATR_MULTIPLIER = 2.0
        const val MOMENTUM_PERIOD = 6
        const val MOMENTUM_THRESHOLD = 0.9
        const val TAKE_PROFIT = 1.5
    }

    fun calculateATR(history: List<Double>): Double {
        if (history.size < (ATR_PERIOD + 1)) return 0.0
        val recent = history.takeLast(ATR_PERIOD + 1)
        var sum = 0.0
        for (i in 1 until recent.size) {
            sum += abs(recent[i] - recent[i - 1])
        }
        return sum / ATR_PERIOD
    }

    fun calculateMomentum(history: List<Double>): Double {
        if (history.size < (MOMENTUM_PERIOD + 1)) return 0.0
        val old = history[history.size - 1 - MOMENTUM_PERIOD]
        val now = history.last()
        return ((now / old) - 1.0) * 100.0
    }

    fun alphaScore(momentum: Double, atr: Double, price: Double): Int {
        val atrPercent = if (price > 0) (atr / price) * 100.0 else 0.0
        val score = 500 + (momentum * 90) - (atrPercent * 35)
        return score.toInt().coerceIn(0, 1000)
    }
}
