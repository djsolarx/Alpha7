package com.alpha7.demo.engine.paper

import java.util.UUID

data class ExperimentArmConfig(val armId: String, val name: String, val minScore: Int, val minEvBps: Double, val minTiming: Int, val maxCostBps: Double)

data class ArmStats(var observations: Int = 0, var accepted: Int = 0, var outcomes: Int = 0, var wins: Int = 0, var netPnl: Double = 0.0) {
    val expectancy get() = if (outcomes > 0) netPnl / outcomes else 0.0
    val winRate get() = if (outcomes > 0) wins.toDouble() / outcomes else 0.0
}

class PaperTradingExperimentEngine {
    val runId = "A7EXP-" + UUID.randomUUID().toString().take(8)
    val arms = listOf(
        ExperimentArmConfig("CONTROL", "ALPHA7 Baseline", 700, 0.5, 0, 30.0),
        ExperimentArmConfig("TIMING80", "Timing Strict", 700, 0.5, 80, 30.0),
        ExperimentArmConfig("COSTDISC", "Cost Disciplined", 750, 1.5, 70, 8.0)
    )
    val stats = arms.associate { it.armId to ArmStats() }
    private val pending = mutableMapOf<String, MutableList<String>>()

    data class Observation(val armId: String, val accepted: Boolean, val reason: String)

    fun observe(symbol: String, score: Int, netEvBps: Double, timing: Int, costBps: Double): List<Observation> {
        val out = mutableListOf<Observation>()
        for (a in arms) {
            val reasons = mutableListOf<String>()
            if (score < a.minScore) reasons.add("SCORE_BELOW_THRESHOLD")
            if (netEvBps < a.minEvBps) reasons.add("EV_BELOW_THRESHOLD")
            if (timing < a.minTiming) reasons.add("TIMING_BELOW_THRESHOLD")
            if (costBps > a.maxCostBps) reasons.add("COST_ABOVE_THRESHOLD")
            val accepted = reasons.isEmpty()
            val s = stats[a.armId]!!
            s.observations++
            if (accepted) { s.accepted++; pending.getOrPut(symbol) { mutableListOf() }.add(a.armId) }
            out.add(Observation(a.armId, accepted, reasons.firstOrNull() ?: "ACCEPTED"))
        }
        return out
    }

    fun linkOutcome(symbol: String, pnl: Double) {
        val pend = pending.remove(symbol) ?: return
        pend.forEach { arm ->
            val s = stats[arm]!!
            s.outcomes++; s.netPnl += pnl
            if (pnl > 0) s.wins++
        }
    }

    fun leadingArm(): String? = stats.entries.filter { it.value.outcomes >= 5 }.maxByOrNull { it.value.expectancy }?.key
}
