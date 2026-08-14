package com.alpha7.demo.engine.ev

import com.alpha7.demo.data.EVCaculation
import com.alpha7.demo.data.FeatureVector
import com.alpha7.demo.data.MarketData
import com.alpha7.demo.data.exchange.OrderBookState
import kotlin.math.abs
import kotlin.math.sqrt

data class CostBreakdown(
    val feeBps: Double,
    val spreadBps: Double,
    val slippageBps: Double,
    val impactBps: Double,
    val totalBps: Double
)

data class EVResult(
    val symbol: String,
    val pUp: Double,
    val expectedMovePct: Double,
    val grossEVPct: Double,
    val cost: CostBreakdown,
    val netEVPct: Double,
    val minEdgeBps: Double,
    val gateOpen: Boolean,
    val calibrated: Boolean,
    val reasons: List<String>
)

/**
 * FAZA 4 - EV Engine na kalibrowanym P.
 * Net EV = (pUp - pDown) * expectedMove - totalCost.
 * Brama otwiera sie tylko gdy Net EV > minEdge ORAZ P jest kalibrowane.
 */
class EVEngine(
    private val takerFeeBps: Double = 10.0,   // prowizja taker / strone
    private val minEdgeBps: Double = 5.0,     // minimalny net edge (bps)
    private val refNotional: Double = 10.0    // referencyjny notional do impact
) {
    fun costBreakdown(market: MarketData, book: OrderBookState?): CostBreakdown {
        val fee = takerFeeBps * 2
        val marketSpreadPercent = if (market.ask > market.bid && market.bid > 0) {
            ((market.ask - market.bid) / ((market.ask + market.bid) / 2.0)) * 100.0
        } else 0.0
        val spreadBps = (book?.spreadPercent ?: marketSpreadPercent) * 100.0
        val depth = (book?.bidVolumeL5 ?: 0.0) + (book?.askVolumeL5 ?: 0.0)
        val impact = if (depth > 0) sqrt(refNotional / depth) else 2.0
        val slippage = 0.5 + impact * 0.5
        val total = fee + spreadBps + slippage + impact
        return CostBreakdown(fee, spreadBps, slippage, impact, total)
    }

    fun evaluate(
        symbol: String,
        pUpCalibrated: Double?,
        scorePUp: Double,
        features: FeatureVector,
        market: MarketData,
        book: OrderBookState?
    ): EVResult {
        val pUp = pUpCalibrated ?: scorePUp
        val calibrated = pUpCalibrated != null
        val pDown = 1.0 - pUp
        // proxy oczekiwanego ruchu z zmienności + momentum
        val expectedMovePct = features.atr1mPercent * 0.8 + abs(features.momentum5m) * 0.3
        val gross = (pUp - pDown) * expectedMovePct
        val cost = costBreakdown(market, book)
        val net = gross - cost.totalBps / 100.0

        val reasons = mutableListOf<String>()
        if (!calibrated) reasons.add("UNCALIBRATED_P")
        if (net * 100 < minEdgeBps) reasons.add("NET_EV_BELOW_MIN_EDGE")
        if (cost.spreadBps > 12) reasons.add("WIDE_SPREAD")

        return EVResult(
            symbol = symbol, pUp = pUp, expectedMovePct = expectedMovePct,
            grossEVPct = gross, cost = cost, netEVPct = net,
            minEdgeBps = minEdgeBps, gateOpen = reasons.isEmpty(),
            calibrated = calibrated, reasons = reasons
        )
    }

    fun toEVCaculation(r: EVResult): EVCaculation = EVCaculation(
        probabilityWin = r.pUp,
        expectedWin = r.expectedMovePct,
        expectedLoss = r.expectedMovePct,
        costs = r.cost.totalBps / 100.0,
        netEV = r.netEVPct
    )
}
