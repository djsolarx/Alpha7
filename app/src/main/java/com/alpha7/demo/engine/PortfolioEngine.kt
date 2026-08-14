package com.alpha7.demo.engine

import com.alpha7.demo.data.*

class PortfolioEngine {
    companion object { const val TRADING_FEE = 0.0004 }

    fun openPosition(portfolio: PortfolioState, symbol: String, price: Double, notionalAmount: Double, alphaScore: Int, ev: Double, positionId: Int, currentTick: Int): Pair<PortfolioState, PositionV2> {
        val quantity = notionalAmount / price
        val fee = notionalAmount * TRADING_FEE
        val newPosition = PositionV2(id = positionId, symbol = symbol, side = "LONG", entryPrice = price, quantity = quantity, investedAmount = notionalAmount, entryTime = System.currentTimeMillis(), entryTick = currentTick, entryAlphaScore = alphaScore, entryEV = ev, currentPrice = price, currentValue = notionalAmount, peakPrice = price, currentEV = ev)
        val newPortfolio = portfolio.copy(cash = portfolio.cash - notionalAmount - fee, investedValue = portfolio.investedValue + notionalAmount, totalFees = portfolio.totalFees + fee, equity = portfolio.equity - fee)
        return Pair(newPortfolio, newPosition)
    }

    fun closePosition(portfolio: PortfolioState, position: PositionV2, exitPrice: Double, reason: ExitReason, tradeId: Int, currentTick: Int): Pair<PortfolioState, ClosedTradeV2> {
        val exitValue = position.quantity * exitPrice
        val fee = exitValue * TRADING_FEE
        val pnlAmount = exitValue - position.investedAmount - fee
        val pnlPercent = (pnlAmount / position.investedAmount) * 100
        val closedTrade = ClosedTradeV2(id = tradeId, symbol = position.symbol, entryPrice = position.entryPrice, exitPrice = exitPrice, quantity = position.quantity, investedAmount = position.investedAmount, exitValue = exitValue, pnlAmount = pnlAmount, pnlPercent = pnlPercent, holdingTicks = currentTick - position.entryTick, exitReason = reason, entryAlphaScore = position.entryAlphaScore, entryEV = position.entryEV, timestamp = System.currentTimeMillis())
        val newPortfolio = portfolio.copy(cash = portfolio.cash + exitValue - fee, investedValue = portfolio.investedValue - position.investedAmount, realizedPnl = portfolio.realizedPnl + pnlAmount, totalFees = portfolio.totalFees + fee, totalTrades = portfolio.totalTrades + 1, winningTrades = portfolio.winningTrades + if (pnlAmount > 0) 1 else 0, losingTrades = portfolio.losingTrades + if (pnlAmount <= 0) 1 else 0, dailyPnl = portfolio.dailyPnl + pnlAmount)
        return Pair(newPortfolio, closedTrade)
    }

    fun updatePortfolio(portfolio: PortfolioState, openPositions: List<PositionV2>, currentTick: Int): PortfolioState {
        val investedValue = openPositions.sumOf { it.currentValue }
        val unrealizedPnl = openPositions.sumOf { it.unrealizedPnl }
        val equity = portfolio.cash + investedValue
        val peakEquity = maxOf(portfolio.peakEquity, equity)
        val drawdown = if (peakEquity > 0) ((peakEquity - equity) / peakEquity) * 100 else 0.0
        val roiPercent = if (portfolio.initialCapital > 0) ((equity - portfolio.initialCapital) / portfolio.initialCapital) * 100 else 0.0
        val newEquityPoint = EquityPoint(tick = currentTick, equity = equity, cash = portfolio.cash, invested = investedValue)
        val equityCurve = portfolio.equityCurve.takeLast(200) + newEquityPoint
        return portfolio.copy(investedValue = investedValue, unrealizedPnl = unrealizedPnl, equity = equity, peakEquity = peakEquity, drawdown = drawdown, roiPercent = roiPercent, equityCurve = equityCurve)
    }
}
