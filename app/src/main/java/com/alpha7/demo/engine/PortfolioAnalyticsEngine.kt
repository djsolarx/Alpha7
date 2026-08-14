package com.alpha7.demo.engine

import com.alpha7.demo.data.*
import kotlin.math.max
import kotlin.math.sqrt

class PortfolioAnalyticsEngine {

    fun calculateMetrics(equityCurve: List<EquityPoint>, closedTrades: List<ClosedTradeV2>): PortfolioMetrics {
        val returns = calculateReturns(equityCurve)
        val sharpe = calculateSharpe(returns)
        val sortino = calculateSortino(returns)
        val maxDrawdown = calculateMaxDrawdown(equityCurve)
        val profitFactor = calculateProfitFactor(closedTrades)
        val expectancy = calculateExpectancy(closedTrades)
        val avgWin = if (closedTrades.filter { it.pnlAmount > 0 }.isNotEmpty()) closedTrades.filter { it.pnlAmount > 0 }.map { it.pnlAmount }.average() else 0.0
        val avgLoss = if (closedTrades.filter { it.pnlAmount < 0 }.isNotEmpty()) closedTrades.filter { it.pnlAmount < 0 }.map { it.pnlAmount }.average() else 0.0
        val avgHolding = if (closedTrades.isNotEmpty()) closedTrades.map { it.holdingTicks.toDouble() }.average() else 0.0
        val winRate = if (closedTrades.isNotEmpty()) closedTrades.count { it.pnlAmount > 0 }.toDouble() / closedTrades.size else 0.0
        val bestTrade = if (closedTrades.isNotEmpty()) closedTrades.maxOf { it.pnlAmount } else 0.0
        val worstTrade = if (closedTrades.isNotEmpty()) closedTrades.minOf { it.pnlAmount } else 0.0

        return PortfolioMetrics(
            sharpeRatio = sharpe, sortinoRatio = sortino, maxDrawdown = maxDrawdown,
            profitFactor = profitFactor, expectancy = expectancy, avgWinAmount = avgWin,
            avgLossAmount = avgLoss, avgHoldingTicks = avgHolding, winRate = winRate,
            totalTrades = closedTrades.size, bestTrade = bestTrade, worstTrade = worstTrade
        )
    }

    private fun calculateReturns(equityCurve: List<EquityPoint>): List<Double> {
        if (equityCurve.size < 2) return emptyList()
        val returns = mutableListOf<Double>()
        for (i in 1 until equityCurve.size) {
            val prev = equityCurve[i - 1].equity
            val curr = equityCurve[i].equity
            if (prev > 0) returns.add((curr - prev) / prev)
        }
        return returns
    }

    private fun calculateSharpe(returns: List<Double>): Double {
        if (returns.size < 2) return 0.0
        val mean = returns.average()
        val std = standardDeviation(returns)
        return if (std > 0) (mean / std) * sqrt(252.0) else 0.0
    }

    private fun calculateSortino(returns: List<Double>): Double {
        if (returns.size < 2) return 0.0
        val mean = returns.average()
        val downside = returns.filter { it < 0 }
        if (downside.isEmpty()) return if (mean > 0) 99.0 else 0.0
        val downsideStd = standardDeviation(downside)
        return if (downsideStd > 0) (mean / downsideStd) * sqrt(252.0) else 0.0
    }

    private fun calculateMaxDrawdown(equityCurve: List<EquityPoint>): Double {
        if (equityCurve.isEmpty()) return 0.0
        var peak = equityCurve.first().equity
        var maxDD = 0.0
        for (point in equityCurve) {
            peak = max(peak, point.equity)
            if (peak > 0) {
                val dd = (peak - point.equity) / peak * 100
                maxDD = max(maxDD, dd)
            }
        }
        return maxDD
    }

    private fun calculateProfitFactor(closedTrades: List<ClosedTradeV2>): Double {
        val grossProfit = closedTrades.filter { it.pnlAmount > 0 }.sumOf { it.pnlAmount }
        val grossLoss = closedTrades.filter { it.pnlAmount < 0 }.sumOf { -it.pnlAmount }
        return if (grossLoss > 0) grossProfit / grossLoss else if (grossProfit > 0) 99.0 else 0.0
    }

    private fun calculateExpectancy(closedTrades: List<ClosedTradeV2>): Double {
        if (closedTrades.isEmpty()) return 0.0
        val winRate = closedTrades.count { it.pnlAmount > 0 }.toDouble() / closedTrades.size
        val avgWin = if (closedTrades.any { it.pnlAmount > 0 }) closedTrades.filter { it.pnlAmount > 0 }.map { it.pnlAmount }.average() else 0.0
        val avgLoss = if (closedTrades.any { it.pnlAmount < 0 }) closedTrades.filter { it.pnlAmount < 0 }.map { -it.pnlAmount }.average() else 0.0
        return (winRate * avgWin) - ((1 - winRate) * avgLoss)
    }

    private fun standardDeviation(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val mean = values.average()
        val variance = values.map { (it - mean) * (it - mean) }.average()
        return sqrt(variance)
    }
}
