package com.alpha7.demo.engine.execution

import com.alpha7.demo.data.ClosedTradeV2
import com.alpha7.demo.data.ExitReason
import com.alpha7.demo.data.PositionV2

// FAZA 4 - Paper Ledger: CASH / RESERVED / AVAILABLE + ksiegowanie filli.
// Zasady:
//  - rezerwacja gotowki PRZED orderem,
//  - partial fill ksiegowany natychmiast (CASH->POSITION, FEE),
//  - wygasniecie orderu zwalnia pozostala rezerwacje,
//  - pozycja powstaje dopiero po fillu,
//  - realized P&L liczy entry fee + exit fee.

class PaperLedger(initialCapital: Double) {
    var cash: Double = initialCapital; private set
    var reserved: Double = 0.0; private set
    val available: Double get() = cash - reserved
    var invested: Double = 0.0; private set
    var fees: Double = 0.0; private set
    var realizedPnl: Double = 0.0; private set
    val equity: Double get() = cash + invested
    val positions = mutableMapOf<String, PositionV2>()
    val closedTrades = mutableListOf<ClosedTradeV2>()
    private var posSeq = 0

    fun reserve(amount: Double): Boolean {
        if (amount <= 0 || amount > available) return false
        cash -= 0.0 // srodki zostaja w cash, ale sa zarezerwowane
        reserved += amount
        return true
    }

    fun release(amount: Double) {
        val a = minOf(amount, reserved)
        reserved -= a
    }

    /** Ksieguje fill: czesc rezerwacji przechodzi w pozycje. */
    fun applyFill(symbol: String, fillNotional: Double, fillPrice: Double, fee: Double, nowTick: Int, alphaScore: Int, ev: Double) {
        val used = minOf(fillNotional + fee, reserved)
        reserved -= used
        cash -= (fillNotional + fee)
        invested += fillNotional
        fees += fee
        val pos = positions[symbol]
        if (pos == null) {
            posSeq++
            positions[symbol] = PositionV2(
                id = posSeq, symbol = symbol, side = "LONG", entryPrice = fillPrice,
                quantity = fillNotional / fillPrice, investedAmount = fillNotional,
                entryTime = System.currentTimeMillis(), entryTick = nowTick,
                entryAlphaScore = alphaScore, entryEV = ev, currentPrice = fillPrice,
                currentValue = fillNotional, peakPrice = fillPrice, currentEV = ev
            )
        } else {
            val newQty = pos.quantity + fillNotional / fillPrice
            val newInvested = pos.investedAmount + fillNotional
            positions[symbol] = pos.copy(
                quantity = newQty, investedAmount = newInvested,
                entryPrice = newInvested / newQty, currentPrice = fillPrice,
                currentValue = newInvested, peakPrice = maxOf(pos.peakPrice, fillPrice)
            )
        }
    }

    fun markToMarket(prices: Map<String, Double>) {
        for ((sym, pos) in positions) {
            val px = prices[sym] ?: continue
            val cv = pos.quantity * px
            positions[sym] = pos.copy(
                currentPrice = px, currentValue = cv,
                unrealizedPnl = cv - pos.investedAmount,
                unrealizedPnlPercent = if (pos.investedAmount > 0) (cv - pos.investedAmount) / pos.investedAmount * 100 else 0.0,
                peakPrice = maxOf(pos.peakPrice, px)
            )
        }
    }

    /** Zamyka cala lub czesciowa pozycje; zwraca ClosedTradeV2. */
    fun close(symbol: String, exitPrice: Double, fee: Double, reason: ExitReason, nowTick: Int, tradeId: Int): ClosedTradeV2? {
        val pos = positions[symbol] ?: return null
        val exitValue = pos.quantity * exitPrice
        val pnl = exitValue - pos.investedAmount - fee
        realizedPnl += pnl
        fees += fee
        cash += exitValue - fee
        invested -= pos.investedAmount
        positions.remove(symbol)
        val ct = ClosedTradeV2(
            id = tradeId, symbol = symbol, entryPrice = pos.entryPrice, exitPrice = exitPrice,
            quantity = pos.quantity, investedAmount = pos.investedAmount, exitValue = exitValue,
            pnlAmount = pnl, pnlPercent = if (pos.investedAmount > 0) pnl / pos.investedAmount * 100 else 0.0,
            holdingTicks = nowTick - pos.entryTick, exitReason = reason,
            entryAlphaScore = pos.entryAlphaScore, entryEV = pos.entryEV, timestamp = System.currentTimeMillis()
        )
        closedTrades.add(0, ct)
        return ct
    }
}
