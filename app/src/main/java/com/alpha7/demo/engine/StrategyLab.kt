package com.alpha7.demo.engine

import com.alpha7.demo.data.ClosedTradeV2
import com.alpha7.demo.data.StrategyArchetype
import com.alpha7.demo.data.StrategyGenome

/**
 * ALPHA7 REAL CORE v0.1 - HONEST MODE
 * Zadnej losowosci. Strategie pozostaja UNVALIDATED,
 * dopoki TradeLedger nie dostarczy prawdziwych transakcji
 * z atrybucja strategyId (Phase 7).
 */
class StrategyLab {

    private val genomes = mutableListOf<StrategyGenome>()

    fun initialize(): List<StrategyGenome> {
        genomes.clear()
        listOf(
            StrategyArchetype.MOMENTUM_SCALPER,
            StrategyArchetype.BREAKOUT_HUNTER,
            StrategyArchetype.MEAN_REVERSION
        ).forEachIndexed { index, archetype ->
            genomes.add(
                StrategyGenome(
                    id = "STRAT-00${index + 1}",
                    archetype = archetype,
                    dna = emptyMap(),
                    historicalEV = 0.0,
                    historicalWinRate = 0.0,
                    avgHoldingTicks = 0,
                    confidence = 0.0,
                    activeInEnsemble = false,
                    lastUpdated = System.currentTimeMillis()
                )
            )
        }
        return genomes.toList()
    }

    /**
     * v0.1: ClosedTradeV2 nie ma jeszcze pola strategyId,
     * wiec nie mozna przypisac wyniku do strategii.
     * Do tego czasu wszystkie strategie sa UNVALIDATED i NIEAKTYWNE.
     * Aktywacja wymaga: >= 50 trades na strategie ORAZ dodatniego net EV.
     */
    fun updateFromTrades(closedTrades: List<ClosedTradeV2>): List<StrategyGenome> {
        // Celowo nie modyfikujemy genomow bez prawdziwej atrybucji.
        return genomes.toList()
    }

    fun getEnsembleStats(): String {
        val active = genomes.filter { it.activeInEnsemble }
        return if (active.isEmpty()) {
            "0 active | NO VALIDATED STRATEGY (UNVALIDATED)"
        } else {
            val avgEV = active.map { it.historicalEV }.average()
            "${active.size} active | avg EV: ${String.format("%.3f%%", avgEV)}"
        }
    }
}
