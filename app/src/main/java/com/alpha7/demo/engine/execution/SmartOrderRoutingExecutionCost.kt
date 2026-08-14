package com.alpha7.demo.engine.execution

import kotlin.math.min
import kotlin.math.sqrt

data class VenueQuote(
    val venue: String,
    val bid: Double,
    val ask: Double,
    val depthL5Notional: Double,
    val latencyMs: Long,
    val dataQuality: Int,
    val takerFeeBps: Double = 10.0,
    val makerFeeBps: Double = 2.0
)

data class RouteCostBreakdown(
    val feeBps: Double, val spreadBps: Double, val slippageBps: Double,
    val depthImpactBps: Double, val latencyBps: Double,
    val adverseSelectionBps: Double, val qualityPenaltyBps: Double, val totalBps: Double
)

data class RouteRecommendation(
    val venue: String, val side: String, val executionStyle: String,
    val routeScore: Int, val cost: RouteCostBreakdown,
    val expectedNetAfterExecutionBps: Double, val status: String, val reasons: List<String>
)

class SmartOrderRoutingExecutionCostEngine {
    companion object {
        const val MAX_SPREAD_BPS = 12.0
        const val MAX_LATENCY_MS = 750L
        const val MIN_DATA_QUALITY = 70
        const val BASE_SLIPPAGE_BPS = 0.5
        const val LATENCY_BPS_PER_SEC = 0.5
        const val MAX_LATENCY_BPS = 5.0
    }

    fun evaluate(side: String, notional: Double, netEvBps: Double, quotes: List<VenueQuote>): List<RouteRecommendation> {
        return quotes.map { build(side, notional, netEvBps, it) }
            .sortedByDescending { it.routeScore }
            .mapIndexed { i, r -> if (i == 0 && r.status == "READY") r.copy(status = "PREFERRED") else r }
    }

    private fun build(side: String, notional: Double, netEvBps: Double, q: VenueQuote): RouteRecommendation {
        val reasons = mutableListOf<String>()
        val mid = (q.bid + q.ask) / 2.0
        val spreadBps = if (mid > 0) (q.ask - q.bid) / mid * 10000.0 else 999.0
        val participation = if (q.depthL5Notional > 0) notional / q.depthL5Notional else 1.0
        val depthImpactBps = min(sqrt(participation.coerceAtLeast(0.0)), 10.0)
        val slippageBps = BASE_SLIPPAGE_BPS + depthImpactBps * 0.5
        val latencyBps = min(q.latencyMs / 1000.0 * LATENCY_BPS_PER_SEC, MAX_LATENCY_BPS)
        val adverseBps = min(0.5 * slippageBps + 0.25 * spreadBps, 5.0)
        val qualityPenaltyBps = (100 - q.dataQuality) * 0.01
        val feeBps = q.takerFeeBps
        val total = feeBps + spreadBps + slippageBps + depthImpactBps + latencyBps + adverseBps + qualityPenaltyBps
        val expectedNet = netEvBps - total

        if (spreadBps > MAX_SPREAD_BPS) reasons.add("WIDE_SPREAD")
        if (q.latencyMs > MAX_LATENCY_MS) reasons.add("HIGH_LATENCY")
        if (q.dataQuality < MIN_DATA_QUALITY) reasons.add("LOW_DATA_QUALITY")
        if (expectedNet <= 0.0) reasons.add("NEGATIVE_NET_AFTER_EXECUTION")

        val blocked = reasons.any { it in listOf("WIDE_SPREAD", "HIGH_LATENCY", "LOW_DATA_QUALITY", "NEGATIVE_NET_AFTER_EXECUTION") }
        val status = if (blocked) "BLOCKED" else "READY"

        val spreadScore = (100 - spreadBps * 8).coerceIn(0.0, 100.0)
        val liqScore = (q.depthL5Notional / 1000.0).coerceIn(0.0, 100.0)
        val latScore = (100 - q.latencyMs / 10.0).coerceIn(0.0, 100.0)
        val netScore = (50 + expectedNet * 20).coerceIn(0.0, 100.0)
        val routeScore = (netScore * 0.4 + spreadScore * 0.2 + liqScore * 0.2 + latScore * 0.1 + q.dataQuality * 0.1).toInt().coerceIn(0, 100)
        val style = if (q.latencyMs <= 200) "MARKETABLE_LIMIT" else "LIMIT"

        return RouteRecommendation(q.venue, side, style, routeScore,
            RouteCostBreakdown(feeBps, spreadBps, slippageBps, depthImpactBps, latencyBps, adverseBps, qualityPenaltyBps, total),
            expectedNet, status, reasons)
    }
}
