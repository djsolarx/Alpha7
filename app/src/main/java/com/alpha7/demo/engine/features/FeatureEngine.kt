package com.alpha7.demo.engine.features

import com.alpha7.demo.data.FeatureVector
import com.alpha7.demo.data.exchange.OrderBookState
import com.alpha7.demo.data.exchange.TradeEvent
import com.alpha7.demo.data.market.Candle
import com.alpha7.demo.data.market.IndicatorEngine

/**
 * PHASE 2 - FeatureEngine
 * Sklada FeatureVector z: zamkniete swiece M1 + order book + trade flow.
 * Jesli historia niewystarczajaca -> null (caller uzywa fallbacku).
 */
class FeatureEngine {

    fun build(candles: List<Candle>, book: OrderBookState?, trades: List<TradeEvent>): FeatureVector? {
        val snap = IndicatorEngine.compute(candles) ?: return null
        val ti = tradeImbalance(trades)
        return FeatureVector(
            momentum3 = snap.m1, momentum6 = snap.m5, momentum12 = snap.m15,
            momentum1m = snap.m5, momentum5m = snap.m15,
            atr = snap.atr, atrPercent = snap.atrPct, atr1mPercent = snap.atrPct,
            volumeRatio = snap.rvol, obImbalance = book?.obiL5 ?: 0.0, rsi = snap.rsi14,
            volatilityRegime = snap.volRatio, trendStrength = snap.m15, mtfAlignment = snap.emaAlignment,
            m1Return = snap.m1, m5Return = snap.m5, m15Return = snap.m15,
            emaSpreadPct = snap.emaSpreadPct, emaSlopePct = snap.emaSlopePct, emaAlignment = snap.emaAlignment,
            bbPosition = snap.bbPosition, bbWidthPct = snap.bbWidthPct,
            macdHist = snap.macdHist, macdHistSlope = snap.macdHistSlope,
            vwapDistancePct = snap.vwapDistancePct, realizedVolPct = snap.realizedVolPct,
            volRatio = snap.volRatio, volumeAcceleration = snap.volumeAcceleration,
            tradeImbalance = ti, obiL1 = book?.obiL1 ?: 0.0, obiL10 = book?.obiL10 ?: 0.0,
            spreadBps = (book?.spreadPercent ?: 0.0) * 100.0,
            featureSource = "M1"
        )
    }

    private fun tradeImbalance(trades: List<TradeEvent>): Double {
        if (trades.isEmpty()) return 0.0
        var buy = 0.0
        var sell = 0.0
        for (t in trades) {
            if (t.isAggressiveBuy) buy += t.quantity else sell += t.quantity
        }
        val total = buy + sell
        return if (total > 0) (buy - sell) / total else 0.0
    }
}
