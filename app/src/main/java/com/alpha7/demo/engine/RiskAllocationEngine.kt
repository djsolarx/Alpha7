package com.alpha7.demo.engine

import com.alpha7.demo.data.*

class RiskAllocationEngine {
    companion object {
        const val MAX_DRAWDOWN_LIMIT = 10.0
        const val REDUCE_SIZE_DRAWDOWN = 5.0
        const val MAX_CONCURRENT_POSITIONS = 4
        const val MAX_POSITION_PCT = 15.0
        const val RISK_PER_TRADE = 0.5
        const val KELLY_FRACTION = 0.25
    }

    fun checkRisk(portfolio: PortfolioState, ev: EVCaculation, openPositions: List<PositionV2>, symbol: String): RiskVerdict {
        if (portfolio.drawdown > MAX_DRAWDOWN_LIMIT) return RiskVerdict.Rejected("Drawdown limit")
        if (!ev.isProfitable) return RiskVerdict.Rejected("EV below threshold")
        if (openPositions.size >= MAX_CONCURRENT_POSITIONS) return RiskVerdict.Rejected("Max positions")
        if (openPositions.any { it.symbol == symbol }) return RiskVerdict.Rejected("Already in position")
        if (portfolio.dailyPnl < -3.0) return RiskVerdict.Rejected("Daily loss limit")
        if (portfolio.drawdown > REDUCE_SIZE_DRAWDOWN) return RiskVerdict.ReducedSize(0.5)
        return RiskVerdict.Approved
    }

    fun allocatePosition(ev: EVCaculation, features: FeatureVector, portfolio: PortfolioState, sizeFactor: Double = 1.0): AllocationResult {
        val equity = portfolio.equity
        val winLossRatio = if (ev.expectedLoss > 0) ev.expectedWin / ev.expectedLoss else 0.0
        val edge = if (winLossRatio > 0) ev.probabilityWin - (1 - ev.probabilityWin) / winLossRatio else 0.0
        val kelly = if (winLossRatio > 0) edge / winLossRatio else 0.0
        val fractionalKelly = kelly * KELLY_FRACTION
        val targetRiskUSD = equity * (RISK_PER_TRADE / 100.0)
        val volAdjustedSize = if (features.atrPercent > 0) targetRiskUSD / (features.atrPercent * 2.0 / 100.0) else equity * 0.05
        val maxPositionAmount = equity * (MAX_POSITION_PCT / 100.0)
        var notionalAmount = minOf(equity * fractionalKelly.coerceIn(0.0, 1.0), volAdjustedSize, maxPositionAmount)
        notionalAmount *= sizeFactor
        notionalAmount = minOf(notionalAmount, portfolio.cash * 0.95)
        if (notionalAmount < 5.0) return AllocationResult(0.0, 0.0, 0.0)
        return AllocationResult(notionalAmount, fractionalKelly, RISK_PER_TRADE)
    }
}
