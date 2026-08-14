package com.alpha7.demo.engine.paper

data class PaperAccount(
    val initialCapital: Double,
    var cash: Double = initialCapital,
    var reserved: Double = 0.0,
    var invested: Double = 0.0,
    var realizedPnl: Double = 0.0,
    var fees: Double = 0.0,
    var deposits: Double = 0.0,
    var withdrawals: Double = 0.0
) {
    val available get() = cash
    val equity get() = cash + reserved + invested
    val profit get() = equity - (initialCapital + deposits - withdrawals)
}

data class PaperTradingPosition(
    val symbol: String, var quantity: Double, var investedAmount: Double,
    var entryFee: Double, var entryPrice: Double, var peakPrice: Double,
    var currentPrice: Double = entryPrice
) { val unrealized get() = quantity * currentPrice - investedAmount }

data class LedgerClosedTrade(
    val symbol: String, val entryPrice: Double, val exitPrice: Double, val quantity: Double,
    val investedAmount: Double, val exitValue: Double, val entryFeePortion: Double,
    val exitFee: Double, val netPnl: Double, val holdingMs: Long, val exitReason: String, val closedAt: Long
)

class PaperTradingLedger(initialCapital: Double) {
    val account = PaperAccount(initialCapital)
    val positions = mutableMapOf<String, PaperTradingPosition>()
    val closedTrades = mutableListOf<LedgerClosedTrade>()

    fun reserve(amount: Double): Boolean {
        if (amount <= 0 || amount > account.cash) return false
        account.cash -= amount; account.reserved += amount; return true
    }
    fun release(amount: Double) {
        val a = minOf(amount, account.reserved)
        account.reserved -= a; account.cash += a
    }

    fun applyBuyFill(symbol: String, notional: Double, price: Double, fee: Double, reservedUsed: Double) {
        val used = minOf(reservedUsed, account.reserved)
        account.reserved -= used
        account.invested += notional
        account.fees += fee
        val pos = positions[symbol]
        if (pos == null) {
            positions[symbol] = PaperTradingPosition(symbol, notional / price, notional, fee, price, price, price)
        } else {
            val newQty = pos.quantity + notional / price
            pos.entryPrice = (pos.entryPrice * pos.quantity + price * (notional / price)) / newQty
            pos.quantity = newQty
            pos.investedAmount += notional
            pos.entryFee += fee
        }
    }

    fun applySellFill(symbol: String, notional: Double, price: Double, fee: Double, now: Long, reason: String, entryTickMs: Long): LedgerClosedTrade? {
        val pos = positions[symbol] ?: return null
        val qty = notional / price
        if (qty > pos.quantity) return null
        val fraction = qty / pos.quantity
        val costBasis = pos.investedAmount * fraction
        val entryFeePortion = pos.entryFee * fraction
        val netPnl = notional - costBasis - entryFeePortion - fee
        account.cash += notional - fee
        account.invested -= costBasis
        account.fees += fee
        account.realizedPnl += netPnl
        val entryPrice = pos.entryPrice
        pos.quantity -= qty; pos.investedAmount -= costBasis; pos.entryFee -= entryFeePortion
        if (pos.quantity <= 1e-9) positions.remove(symbol)
        val trade = LedgerClosedTrade(symbol, entryPrice, price, qty, costBasis, notional, entryFeePortion, fee, netPnl, now - entryTickMs, reason, now)
        closedTrades.add(trade)
        return trade
    }

    fun markToMarket(prices: Map<String, Double>) {
        for ((sym, pos) in positions) {
            val px = prices[sym] ?: continue
            pos.currentPrice = px
            if (px > pos.peakPrice) pos.peakPrice = px
        }
    }
}
