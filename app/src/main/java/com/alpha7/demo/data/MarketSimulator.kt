// DEMO_ONLY — zastąpiony przez ExchangeDataProvider (FAZA A)
// Nie używać w trybie LIVE.
package com.alpha7.demo.data

import java.util.Random

class MarketSimulator {
    private val rand = Random()

    fun stepPrice(price: Double, trend: Double): Double {
        val noise = rand.nextGaussian() * 0.002
        val burst = if (rand.nextDouble() < 0.05) rand.nextGaussian() * 0.012 else 0.0
        return price * (1 + trend + noise + burst)
    }

    fun stepTrend(trend: Double): Double {
        val newTrend = trend + rand.nextGaussian() * 0.0003
        return newTrend.coerceIn(-0.003, 0.003)
    }

    fun generateVolume(baseVolume: Double, priceChange: Double): Double {
        val volumeMultiplier = 1.0 + Math.abs(priceChange) * 20 + rand.nextGaussian() * 0.3
        return baseVolume * volumeMultiplier.coerceAtLeast(0.1)
    }

    fun generateBidAsk(price: Double, spreadBps: Double): Pair<Double, Double> {
        val halfSpread = price * (spreadBps / 10000.0) / 2
        return Pair(price - halfSpread, price + halfSpread)
    }

    fun generateSpreadBps(baseSpread: Double): Double {
        return baseSpread * (1 + rand.nextGaussian() * 0.2).coerceIn(0.5, 2.0)
    }
}
