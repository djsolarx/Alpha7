package com.alpha7.demo.engine

import com.alpha7.demo.data.exchange.ConnectionStatus
import com.alpha7.demo.data.exchange.DataFeedStatus
import com.alpha7.demo.data.exchange.ExchangeDataProvider

data class DataQualityReport(
    val dqs: Int,
    val freshnessScore: Int,
    val completenessScore: Int,
    val latencyScore: Int,
    val connectionScore: Int,
    val consistencyScore: Int,
    val dataAgeMs: Long,
    val averageLatencyMs: Double,
    val p95LatencyMs: Double,
    val symbolsWithData: Int,
    val totalSymbols: Int,
    val connectionStatus: ConnectionStatus,
    val tradingAllowed: Boolean,
    val tradingMode: TradingQualityMode,
    val issues: List<String>
)

enum class TradingQualityMode {
    FULL_TRADING,
    REDUCED_SIZING,
    WATCH_ONLY,
    NO_TRADE
}

/**
 * ALPHA7 FAZA A — Data Quality Engine (progi dostosowane do sieci mobilnej)
 *
 * DQS 0-100:
 * >= 90  FULL TRADING
 * 70-89  REDUCED SIZING
 * 50-69  WATCH ONLY
 * < 50   NO TRADE
 */
class DataQualityEngine {

    companion object {
        const val DQS_EXCELLENT = 90
        const val DQS_GOOD = 70
        const val DQS_ACCEPTABLE = 50

        const val MAX_DATA_AGE_MS = 3000
        const val MAX_LATENCY_MS = 1000
        const val MAX_P95_LATENCY_MS = 2000
    }

    fun evaluate(
        feedStatus: DataFeedStatus,
        marketState: Map<String, ExchangeDataProvider.MarketDataState>,
        orderBookAges: Map<String, Long>,
        totalSymbols: Int
    ): DataQualityReport {
        val issues = mutableListOf<String>()

        val freshnessScore = evaluateFreshness(orderBookAges, issues)
        val symbolsWithData = marketState.size
        val completenessScore = evaluateCompleteness(symbolsWithData, totalSymbols, issues)
        val latencyScore = evaluateLatency(feedStatus, issues)
        val connectionScore = evaluateConnection(feedStatus, issues)
        val consistencyScore = evaluateConsistency(marketState, issues)

        val dqs = (
            freshnessScore * 0.30 +
            completenessScore * 0.20 +
            latencyScore * 0.20 +
            connectionScore * 0.15 +
            consistencyScore * 0.15
        ).toInt().coerceIn(0, 100)

        val tradingMode = when {
            dqs >= DQS_EXCELLENT -> TradingQualityMode.FULL_TRADING
            dqs >= DQS_GOOD -> TradingQualityMode.REDUCED_SIZING
            dqs >= DQS_ACCEPTABLE -> TradingQualityMode.WATCH_ONLY
            else -> TradingQualityMode.NO_TRADE
        }

        val dataAge = orderBookAges.values.filter { it != Long.MAX_VALUE }.maxOrNull() ?: 0L

        return DataQualityReport(
            dqs = dqs,
            freshnessScore = freshnessScore,
            completenessScore = completenessScore,
            latencyScore = latencyScore,
            connectionScore = connectionScore,
            consistencyScore = consistencyScore,
            dataAgeMs = dataAge,
            averageLatencyMs = feedStatus.averageLatencyMs,
            p95LatencyMs = feedStatus.p95LatencyMs,
            symbolsWithData = symbolsWithData,
            totalSymbols = totalSymbols,
            connectionStatus = feedStatus.connectionStatus,
            tradingAllowed = dqs >= DQS_ACCEPTABLE,
            tradingMode = tradingMode,
            issues = issues
        )
    }

    private fun evaluateFreshness(orderBookAges: Map<String, Long>, issues: MutableList<String>): Int {
        if (orderBookAges.isEmpty()) {
            issues.add("Brak danych order book")
            return 0
        }
        val validAges = orderBookAges.values.filter { it != Long.MAX_VALUE }
        if (validAges.isEmpty()) {
            issues.add("Order book jeszcze nie dotarl - oczekiwanie na pierwszy snapshot")
            return 20
        }
        val maxAge = validAges.maxOrNull() ?: Long.MAX_VALUE

        return when {
            maxAge <= 500 -> 100
            maxAge <= 1000 -> 90
            maxAge <= MAX_DATA_AGE_MS -> 75
            maxAge <= 6000 -> 50
            else -> {
                issues.add("Dane przestarzale: ${maxAge}ms")
                20
            }
        }
    }

    private fun evaluateCompleteness(symbolsWithData: Int, totalSymbols: Int, issues: MutableList<String>): Int {
        val ratio = if (totalSymbols > 0) symbolsWithData.toDouble() / totalSymbols else 0.0
        return when {
            ratio >= 1.0 -> 100
            ratio >= 0.875 -> 90
            ratio >= 0.75 -> 75
            ratio >= 0.5 -> 50
            else -> {
                issues.add("Tylko $symbolsWithData/$totalSymbols symboli ma dane")
                20
            }
        }
    }

    private fun evaluateLatency(feedStatus: DataFeedStatus, issues: MutableList<String>): Int {
        val avgLatency = feedStatus.averageLatencyMs
        val p95Latency = feedStatus.p95LatencyMs

        if (p95Latency > MAX_P95_LATENCY_MS) {
            issues.add("P95 latency: ${p95Latency.toInt()}ms > ${MAX_P95_LATENCY_MS}ms (siec mobilna)")
        }

        return when {
            avgLatency <= 100 && p95Latency <= 300 -> 100
            avgLatency <= 300 && p95Latency <= 800 -> 90
            avgLatency <= MAX_LATENCY_MS && p95Latency <= MAX_P95_LATENCY_MS -> 75
            avgLatency <= 2000 -> 50
            else -> 20
        }
    }

    private fun evaluateConnection(feedStatus: DataFeedStatus, issues: MutableList<String>): Int {
        return when (feedStatus.connectionStatus) {
            ConnectionStatus.CONNECTED -> {
                val timeSinceLast = System.currentTimeMillis() - feedStatus.lastMessageTimestamp
                when {
                    timeSinceLast <= 2000 -> 100
                    timeSinceLast <= 5000 -> 80
                    timeSinceLast <= 10000 -> 50
                    else -> {
                        issues.add("Brak wiadomosci od ${timeSinceLast}ms")
                        20
                    }
                }
            }
            ConnectionStatus.CONNECTING -> 60
            ConnectionStatus.RECONNECTING -> {
                issues.add("Ponowne laczenie...")
                30
            }
            ConnectionStatus.ERROR -> {
                issues.add("Blad polaczenia")
                10
            }
            ConnectionStatus.DISCONNECTED -> {
                issues.add("Rozlaczono")
                0
            }
        }
    }

    private fun evaluateConsistency(
        marketState: Map<String, ExchangeDataProvider.MarketDataState>,
        issues: MutableList<String>
    ): Int {
        if (marketState.isEmpty()) return 0

        var validCount = 0
        for ((_, state) in marketState) {
            val priceValid = state.price > 0
            val spreadValid = state.spread >= 0
            val spreadReasonable = state.spreadPercent < 1.0
            val midValid = state.mid > 0

            if (priceValid && spreadValid && spreadReasonable && midValid) {
                validCount++
            } else if (state.spreadPercent >= 1.0) {
                issues.add("${state.symbol}: spread ${String.format("%.2f%%", state.spreadPercent)} zbyt duzy")
            }
        }

        val ratio = validCount.toDouble() / marketState.size
        return when {
            ratio >= 1.0 -> 100
            ratio >= 0.875 -> 90
            ratio >= 0.75 -> 75
            ratio >= 0.5 -> 50
            else -> 20
        }
    }

    fun getDQSMultiplier(report: DataQualityReport): Double {
        return when (report.tradingMode) {
            TradingQualityMode.FULL_TRADING -> 1.0
            TradingQualityMode.REDUCED_SIZING -> 0.5
            TradingQualityMode.WATCH_ONLY -> 0.0
            TradingQualityMode.NO_TRADE -> 0.0
        }
    }

    fun isTradeAllowed(report: DataQualityReport): Boolean {
        return report.tradingAllowed &&
               report.connectionStatus == ConnectionStatus.CONNECTED &&
               report.dqs >= DQS_ACCEPTABLE
    }
}
