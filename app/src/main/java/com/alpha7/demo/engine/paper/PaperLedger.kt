package com.alpha7.demo.engine.paper

data class LedgerPosition(
    val symbol: String,
    var quantity: Double,
    var investedAmount: Double,   // cost basis
    var entryFee: Double,
    var entryPrice: Double,
    var peakPrice: Double,
    var currentPrice: Double,
    var currentValue: Double,
    var unrealizedPnl: Double
)

/**
 * FAZA 4 - Paper Ledger: zrodlo prawdy o kapitale.
 * CASH / RESERVED / INVESTED / FEES / REALIZED / UNREALIZED / EQUITY / ROI.
 */
class PaperLedger(initialCapital: Double) {
    var cash = initialCapital; private set
    var reserved = 0.0; private set
    var fees = 0.0; private set
    var realizedPnl = 0.0; private set
    var deposits = initialCapital; private set
    var withdrawals = 0.0; private set
    val positions = mutableMapOf<String, LedgerPosition>()

    val marketValue: Double get() = positions.values.sumOf { it.currentValue }
    val invested: Double get() = positions.values.sumOf { it.investedAmount }
    val equity: Double get() = cash + marketValue
    val available: Double get() = cash - reserved
    val profit: Double get() = equity - (deposits - withdrawals)
    val roi: Double get() { val base = deposits - withdrawals; return if (base > 0) profit / base * 100 else 0.0 }

    fun reserve(amount: Double): Boolean {
        if (amount <= 0 || amount > available) return false
        reserved += amount; return true
    }
    fun release(amount: Double) { reserved = maxOf(0.0, reserved - amount) }
    private fun consumeReserve(amount: Double) { reserved = maxOf(0.0, reserved - amount) }

    fun applyBuyFill(symbol: String, notional: Double, price: Double, fee: Double) {
        consumeReserve(notional + fee)
        cash -= (notional + fee)
        fees += fee
        val pos = positions[symbol]
        if (pos == null) {
            positions[symbol] = LedgerPosition(symbol, notional / price, notional, fee, price, price, price, notional, 0.0)
        } else {
            val newQty = pos.quantity + notional / price
            pos.entryPrice = (pos.entryPrice * pos.quantity + price * (notional / price)) / newQty
            pos.quantity = newQty
            pos.investedAmount += notional
            pos.entryFee += fee
            pos.currentPrice = price
            pos.currentValue = pos.quantity * price
        }
    }

    fun applySellFill(symbol: String, notional: Double, price: Double, fee: Double): Double {
        val pos = positions[symbol] ?: return 0.0
        val qty = notional / price
        if (qty > pos.quantity) return 0.0
        val fraction = qty / pos.quantity
        val costBasis = pos.investedAmount * fraction
        val entryFeePart = pos.entryFee * fraction
        val realized = notional - costBasis - entryFeePart - fee
        cash += notional - fee
        fees += fee
        realizedPnl += realized
        pos.quantity -= qty
        pos.investedAmount -= costBasis
        pos.entryFee -= entryFeePart
        pos.currentValue = pos.quantity * pos.currentPrice
        if (pos.quantity <= 1e-9) positions.remove(symbol)
        return realized
    }

    fun markToMarket(prices: Map<String, Double>) {
        for ((sym, pos) in positions) {
            val px = prices[sym] ?: pos.currentPrice
            pos.currentPrice = px
            pos.currentValue = pos.quantity * px
            pos.unrealizedPnl = pos.currentValue - pos.investedAmount
            if (px > pos.peakPrice) pos.peakPrice = px
        }
    }
}
