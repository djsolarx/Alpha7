package com.alpha7.demo.engine.paper
data class ArmPolicy(
    val armId: String, val name: String,
    val minScore: Int, val minEvBps: Double, val minTiming: Int, val maxCostBps: Double
)

data class CandidateOpportunity(
    val symbol: String, val score: Int, val netEvBps: Double,
    val timing: Int, val costBps: Double, val price: Double,
    val direction: String = "LONG"
)

data class ArmPosition(
    val symbol: String, val qty: Double, val invested: Double,
    val entryPrice: Double, val entryFee: Double,
    var peak: Double, var current: Double, val openTick: Long,
    val side: String = "LONG"
)

data class ArmSnapshot(
    val armId: String, val name: String, val equity: Double, val roiPct: Double,
    val realized: Double, val unrealized: Double, val fees: Double,
    val trades: Int, val wins: Int, val losses: Int,
    val winRate: Double, val expectancy: Double, val maxDrawdownPct: Double, val openPositions: Int
)

data class ExperimentSnapshot(
    val arms: List<ArmSnapshot>, val observations: Int, val leadingArm: String?
)

class ArmPortfolio(val initialCapital: Double) {
    var cash = initialCapital
    var fees = 0.0
    var realized = 0.0
    var trades = 0
    var wins = 0
    var losses = 0
    var peakEquity = initialCapital
    var maxDrawdownPct = 0.0
    val positions = mutableMapOf<String, ArmPosition>()

    fun markToMarket(prices: Map<String, Double>) {
        for ((sym, p) in positions) prices[sym]?.let { p.current = it; if (it > p.peak) p.peak = it }
    }
    fun equity(): Double { var v = cash; for ((_, p) in positions) v += p.qty * p.current; return v }
    fun unrealized(): Double { var v = 0.0; for ((_, p) in positions) v += p.qty * p.current - p.invested - p.entryFee; return v }

    fun open(symbol: String, notional: Double, price: Double, spreadBps: Double, feeBps: Double, tick: Long, side: String = "LONG") {
        val exec = price * (1 + spreadBps / 20000.0)
        val fee = notional * feeBps / 10000.0
        cash -= (notional + fee); fees += fee
        positions[symbol] = ArmPosition(symbol, notional / exec, notional, exec, fee, exec, exec, tick, side)
    }
    fun close(symbol: String, px: Double, spreadBps: Double, feeBps: Double) {
        val p = positions[symbol] ?: return
        val exec = if (p.side == "SHORT") px * (1 + spreadBps / 20000.0) else px * (1 - spreadBps / 20000.0)
        val gross = p.qty * exec
        val fee = gross * feeBps / 10000.0
        cash += gross - fee; fees += fee
        val pnl = if (p.side == "SHORT") (p.invested - p.entryFee) - (gross + fee) else gross - fee - p.invested - p.entryFee
        realized += pnl; trades++; if (pnl > 0) wins++ else losses++
        positions.remove(symbol)
    }
    fun updateDrawdown() {
        val eq = equity()
        if (eq > peakEquity) peakEquity = eq
        val dd = if (peakEquity > 0) (peakEquity - eq) / peakEquity * 100.0 else 0.0
        if (dd > maxDrawdownPct) maxDrawdownPct = dd
    }
}

class MultiPortfolioPaperExperimentEngine(initialCapital: Double = 100.0) {
    private class ArmRunner(val policy: ArmPolicy, capital: Double) {
        val pf = ArmPortfolio(capital)
        fun accepts(c: CandidateOpportunity): Boolean {
            if (c.score < policy.minScore) return false
            // Nie handluj jeśli direction = NEUTRAL (brak potwierdzenia trendu)
            if (c.direction == "NEUTRAL") return false
            if (c.netEvBps < policy.minEvBps) return false
            if (c.timing < policy.minTiming) return false
            if (c.costBps > policy.maxCostBps) return false
            // Filtry jakości dla SHORT
            if (c.direction == "SHORT" && c.score < 650) return false
            if (c.direction == "SHORT" && c.netEvBps < 0.15) return false  // Anti-Fake: SHORT wymaga netEV >= 0.15
            if (c.direction == "SHORT" && c.timing < 75) return false
            // Filtry jakości dla LONG
            if (c.direction == "LONG" && c.score < 550) return false
            return true
        }
    }

    private val runners = listOf(
        ArmRunner(ArmPolicy("CONTROL", "ALPHA7 Baseline", 600, 0.08, 0, 30.0), initialCapital),
        ArmRunner(ArmPolicy("TIMING80", "Timing Strict", 600, 0.08, 70, 30.0), initialCapital),
        ArmRunner(ArmPolicy("COSTDISC", "Cost Disciplined", 650, 0.10, 75, 20.0), initialCapital)
    )
    private val feeBps = 5.0  // 0.05% fee (zamiast 0.1%)
    private val timeStop = 900L  // 15 minut (było 10)
    private val trailingBps = 50.0  // 0.5% trailing stop  // 1.0% trailing stop  // 0.8% trailing stop
    private val tpBps = 400.0  // 4.0% take profit  // 3.0% take profit
    private var observations = 0

    fun onTick(tick: Long, candidates: List<CandidateOpportunity>, prices: Map<String, Double>, spreadBps: Map<String, Double>) {
        observations += candidates.size
        for (r in runners) {
            r.pf.markToMarket(prices)
            for (sym in r.pf.positions.keys.toList()) {
                val p = r.pf.positions[sym] ?: continue
                val held = tick - p.openTick
                val moveBps = if (p.entryPrice > 0) { if (p.side == "SHORT") (p.entryPrice - p.current) / p.entryPrice * 10000.0 else (p.current - p.entryPrice) / p.entryPrice * 10000.0 } else 0.0
                val takeProfitBps = 25.0  // 0.15% take profit
                val ddBps = if (p.peak > 0) { if (p.side == "SHORT") (p.current - p.peak) / p.peak * 10000.0 else (p.peak - p.current) / p.peak * 10000.0 } else 0.0
                if (held >= timeStop || ddBps >= trailingBps || moveBps >= tpBps) {
                    android.util.Log.d("ALPHA7_TRADE", "${r.policy.armId} CLOSE ${sym} [${p.side}]: entry=${"%.2f".format(p.entryPrice)}, exit=${"%.2f".format(p.current)}, pnl=${"%.3f".format(if (p.side == "SHORT") (p.entryPrice - p.current) / p.entryPrice * 100 else (p.current - p.entryPrice) / p.entryPrice * 100)}%, reason=${if (moveBps >= takeProfitBps && moveBps > 0) "TAKE_PROFIT" else if (held >= timeStop) "TIME" else if (ddBps >= trailingBps) "TRAIL" else "UNKNOWN"}")
                    r.pf.close(sym, p.current, spreadBps[sym] ?: 0.0, feeBps)
                }
            }
            for (c in candidates.sortedByDescending { it.netEvBps }) {
                if (r.pf.positions.size >= 3) break  // Maksymalnie 3 pozycje
                if (r.pf.positions.containsKey(c.symbol)) continue
                if (!r.accepts(c)) continue
                val eq = r.pf.equity()
                val notional = minOf(eq * 0.10, r.pf.cash * 0.9, 10.0 * eq / 100.0)
                if (notional < 1.0) continue
                r.pf.open(c.symbol, notional, c.price, spreadBps[c.symbol] ?: 0.0, feeBps, tick, c.direction)
            android.util.Log.d("ALPHA7_TRADE", "${r.policy.armId} OPEN ${c.symbol} [${c.direction}]: price=${"%.2f".format(c.price)}, notional=${"%.2f".format(notional)}, netEV=${"%.4f".format(c.netEvBps)}, score=${c.score}, timing=${c.timing}")
            }
            r.pf.updateDrawdown()
        }
    }

    fun snapshot(): ExperimentSnapshot {
        val snaps = runners.map { r ->
            val eq = r.pf.equity()
            ArmSnapshot(
                r.policy.armId, r.policy.name, eq,
                (eq - r.pf.initialCapital) / r.pf.initialCapital * 100.0,
                r.pf.realized, r.pf.unrealized(), r.pf.fees,
                r.pf.trades, r.pf.wins, r.pf.losses,
                if (r.pf.trades > 0) r.pf.wins.toDouble() / r.pf.trades else 0.0,
                if (r.pf.trades > 0) r.pf.realized / r.pf.trades else 0.0,
                r.pf.maxDrawdownPct, r.pf.positions.size
            )
        }
        val lead = runners.filter { it.pf.trades >= 5 }
            .maxByOrNull { it.pf.realized / kotlin.math.max(1, it.pf.trades) }?.policy?.armId
        return ExperimentSnapshot(snaps, observations, lead)
    }
}
