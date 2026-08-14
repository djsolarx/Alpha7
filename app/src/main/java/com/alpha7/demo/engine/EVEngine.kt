package com.alpha7.demo.engine

import com.alpha7.demo.data.EVCaculation
import com.alpha7.demo.data.FeatureVector
import com.alpha7.demo.data.MarketData
import kotlin.math.abs

/**
 * FAZA 4 - EV Engine na kalibrowanym P.
 * NetEV = P(win)*E[win] - P(loss)*E[loss] - (fees + spread + slippage + impact)
 */
class EVEngine {
    companion object {
        const val TAKER_FEE_PCT = 0.005      // % per strona
        const val BASE_SLIPPAGE_PCT = 0.002  // %
        const val MIN_NET_EV_PCT = 0.001     // minimalny net edge (%)
    }

    data class CostBreakdown(
        val feesPct: Double,
        val spreadPct: Double,
        val slippagePct: Double,
        val impactPct: Double,
        val totalPct: Double
    )

    fun spreadPct(market: MarketData): Double {
        val mid = (market.bid + market.ask) / 2.0
        return if (mid > 0) (market.ask - market.bid) / mid * 100.0 else 0.0
    }

    fun slippagePct(features: FeatureVector): Double {
        val volFactor = 1.0 + (features.atr1mPercent / 100.0) * 40.0
        val liqFactor = if (features.volumeRatio > 0.2) (1.0 / features.volumeRatio).coerceIn(0.5, 3.0) else 3.0
        return (BASE_SLIPPAGE_PCT * volFactor * liqFactor).coerceIn(0.01, 0.5)
    }

    fun impactPct(features: FeatureVector): Double {
        val liq = if (features.volumeRatio > 0.2) (1.0 / features.volumeRatio).coerceIn(0.5, 3.0) else 3.0
        return (0.002 * liq).coerceIn(0.001, 0.3)
    }

    fun costs(market: MarketData, features: FeatureVector): CostBreakdown {
        val fees = TAKER_FEE_PCT * 2
        val spread = spreadPct(market)
        val slip = slippagePct(features)
        val imp = impactPct(features)
        return CostBreakdown(fees, spread, slip, imp, fees + spread + slip + imp)
    }

    fun compute(pWin: Double, features: FeatureVector, market: MarketData): EVCaculation {
        val c = costs(market, features)
        val momentumProxy = if (features.momentum5m != 0.0) features.momentum5m else features.momentum12
        val momentumComp = abs(features.momentum1m) * 5.0
        val volComp = features.atr1mPercent * 2.0
        val expectedWin = (momentumComp + volComp) / 100.0
        val expectedLoss = (features.atr1mPercent * 0.8) / 100.0
        val totalCost = c.totalPct / 100.0
        val netEV = (pWin * expectedWin) - ((1 - pWin) * expectedLoss) - totalCost
        android.util.Log.d("ALPHA7_EV", "pWin=${"%.3f".format(pWin)}, expectedWin=${"%.4f".format(expectedWin)}, expectedLoss=${"%.4f".format(expectedLoss)}, totalCost=${"%.4f".format(totalCost)}, netEV=${"%.4f".format(netEV)}")
        android.util.Log.d("ALPHA7_EV", "  atr1mPercent=${"%.3f".format(features.atr1mPercent)}, momentum5m=${"%.3f".format(features.momentum5m)}, mtfAlignment=${"%.3f".format(features.mtfAlignment)}")
        android.util.Log.d("ALPHA7_EV", "  fees=${"%.3f".format(c.feesPct)}, spread=${"%.3f".format(c.spreadPct)}, slippage=${"%.3f".format(c.slippagePct)}, impact=${"%.3f".format(c.impactPct)}")
        return EVCaculation(pWin, expectedWin * 100, expectedLoss * 100, c.totalPct, netEV * 100)
    }

    fun gate(ev: EVCaculation): Boolean = ev.netEV > MIN_NET_EV_PCT
}
