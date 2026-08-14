package com.alpha7.demo.data

data class MarketData(
    val symbol: String, val price: Double, val open: Double, val high: Double,
    val low: Double, val close: Double, val volume: Double, val bid: Double,
    val ask: Double, val trend: Double = 0.0, val history: List<Double> = emptyList(),
    val volumeHistory: List<Double> = emptyList(), val highHistory: List<Double> = emptyList(),
    val lowHistory: List<Double> = emptyList()
)

data class FeatureVector(
    val momentum3: Double, val momentum6: Double, val momentum12: Double,
    val momentum1m: Double, val momentum5m: Double,
    val atr: Double, val atrPercent: Double, val atr1mPercent: Double,
    val volumeRatio: Double, val obImbalance: Double, val rsi: Double,
    val volatilityRegime: Double, val trendStrength: Double, val mtfAlignment: Double,
    // ===== PHASE 2: feature'y z zamknietych swiec M1 =====
    val m1Return: Double = 0.0,
    val m5Return: Double = 0.0,
    val m15Return: Double = 0.0,
    val emaSpreadPct: Double = 0.0,
    val emaSlopePct: Double = 0.0,
    val emaAlignment: Double = 0.0,
    val bbPosition: Double = 0.5,
    val bbWidthPct: Double = 0.0,
    val macdHist: Double = 0.0,
    val macdHistSlope: Double = 0.0,
    val vwapDistancePct: Double = 0.0,
    val realizedVolPct: Double = 0.0,
    val volRatio: Double = 1.0,
    val volumeAcceleration: Double = 1.0,
    val tradeImbalance: Double = 0.0,
    val obiL1: Double = 0.0,
    val obiL10: Double = 0.0,
    val spreadBps: Double = 0.0,
    val featureSource: String = "1s",
    // ===== CANDLE PATTERN INTELLIGENCE =====
    val candlePatternScore: Int = 0,
    val candlePatternDirection: String = "NEUTRAL",
    val candlePatternName: String = "NONE",
    val candlePatternTier: String = "NONE",
    val candleSignalLevel: String = "NONE",
    val hasStrongCandlePattern: Boolean = false
)

data class AlphaScoreBreakdown(
    val momentumScore: Int, val volumeScore: Int, val orderFlowScore: Int,
    val trendScore: Int, val riskScore: Int, val totalScore: Int
) {
    fun probabilityOfWin(): Double = (totalScore / 1000.0) * 0.8 + 0.1
}

data class EVCaculation(
    val probabilityWin: Double, val expectedWin: Double, val expectedLoss: Double,
    val costs: Double, val netEV: Double
) {
    val isProfitable: Boolean get() = netEV > 0.02
}

sealed class RiskVerdict {
    object Approved : RiskVerdict()
    data class ReducedSize(val factor: Double) : RiskVerdict()
    data class Rejected(val reason: String) : RiskVerdict()
}

data class AllocationResult(val notionalAmount: Double, val kellyFraction: Double, val riskPerTrade: Double)

data class PositionV2(
    val id: Int, val symbol: String, val side: String, val entryPrice: Double,
    val quantity: Double, val investedAmount: Double, val entryTime: Long, val entryTick: Int,
    val entryAlphaScore: Int, val entryEV: Double, val currentPrice: Double = entryPrice,
    val currentValue: Double = investedAmount, val unrealizedPnl: Double = 0.0,
    val unrealizedPnlPercent: Double = 0.0, val trailingStop: Double = 0.0,
    val peakPrice: Double = entryPrice, val evCollapseTicks: Int = 0, val currentEV: Double = entryEV
)

data class ClosedTradeV2(
    val id: Int, val symbol: String, val entryPrice: Double, val exitPrice: Double,
    val quantity: Double, val investedAmount: Double, val exitValue: Double,
    val pnlAmount: Double, val pnlPercent: Double, val holdingTicks: Int,
    val exitReason: ExitReason, val entryAlphaScore: Int, val entryEV: Double, val timestamp: Long
)

enum class ExitReason(val label: String) {
    EV_COLLAPSE("EV Collapse"), PROBABILITY_COLLAPSE("Score Drop"), TIME_STOP("Time Stop"),
    TRAILING_STOP("Trailing Stop"), TAKE_PROFIT("Take Profit"),
    OPPORTUNITY_ROTATION("Rotation"), DRAWDOWN_LIMIT("DD Limit")
}

data class PortfolioState(
    val initialCapital: Double = 100.0, val cash: Double = 100.0,
    val investedValue: Double = 0.0, val unrealizedPnl: Double = 0.0,
    val realizedPnl: Double = 0.0, val totalFees: Double = 0.0,
    val equity: Double = 100.0, val peakEquity: Double = 100.0,
    val drawdown: Double = 0.0, val roiPercent: Double = 0.0,
    val equityCurve: List<EquityPoint> = emptyList(), val dailyPnl: Double = 0.0,
    val totalTrades: Int = 0, val winningTrades: Int = 0, val losingTrades: Int = 0
) {
    val winRate: Double get() = if (totalTrades > 0) winningTrades.toDouble() / totalTrades else 0.0
}

data class EquityPoint(val tick: Int, val equity: Double, val cash: Double, val invested: Double)

data class AIStatus(
    val phase: String, val detail: String, val marketsScanned: Int,
    val opportunitiesFound: Int, val positionsMonitored: Int
)

data class PortfolioMetrics(
    val sharpeRatio: Double = 0.0, val sortinoRatio: Double = 0.0, val maxDrawdown: Double = 0.0,
    val profitFactor: Double = 0.0, val expectancy: Double = 0.0, val avgWinAmount: Double = 0.0,
    val avgLossAmount: Double = 0.0, val avgHoldingTicks: Double = 0.0, val winRate: Double = 0.0,
    val totalTrades: Int = 0, val bestTrade: Double = 0.0, val worstTrade: Double = 0.0
)

enum class StrategyArchetype(val label: String) {
    MOMENTUM_SCALPER("Momentum Scalper"), BREAKOUT_HUNTER("Breakout Hunter"),
    MEAN_REVERSION("Mean Reversion"), ORDER_FLOW_READER("Order Flow Reader"),
    VOLATILITY_TRADER("Volatility Trader"), TREND_FOLLOWER("Trend Follower")
}

data class StrategyGenome(
    val id: String, val archetype: StrategyArchetype, val dna: Map<StrategyArchetype, Double>,
    val historicalEV: Double, val historicalWinRate: Double, val avgHoldingTicks: Int,
    val confidence: Double, val activeInEnsemble: Boolean, val lastUpdated: Long
)

enum class MarketRegime(val label: String) {
    BULL_TREND("Bull Trend"), BEAR_TREND("Bear Trend"), SIDEWAYS("Sideways"),
    HIGH_VOLATILITY("High Volatility"), LOW_VOLATILITY("Low Volatility"), MOMENTUM_BURST("Momentum Burst")
}

enum class Direction { UP, FLAT, DOWN }

data class SituationOutcome(
    val direction: Direction, val magnitude: Double, val maxFavorableExcursion: Double,
    val maxAdverseExcursion: Double, val optimalHoldingTicks: Int
)

data class MarketSituation(
    val id: String, val timestamp: Long, val symbol: String, val marketRegime: MarketRegime,
    val featureSummary: String, val outcome: SituationOutcome?
)

data class MemoryStats(
    val totalSituations: Int = 0, val situationsWithOutcome: Int = 0, val avgSimilarity: Double = 0.0,
    val upOutcomes: Int = 0, val flatOutcomes: Int = 0, val downOutcomes: Int = 0,
    val currentRegime: MarketRegime = MarketRegime.SIDEWAYS
)

enum class AppTheme(val label: String) { DARK("Dark"), LIGHT("Light"), SYSTEM("System") }

enum class TradingMode(val label: String) {
    DEMO("DEMO - Simulation"), PAPER("Paper Trading"), LIVE("Live Trading")
}

enum class CompoundStrategy(val label: String) {
    FULL_COMPOUND("100% Compound"), PARTIAL_VAULT("80% Invest / 20% Vault"), FIXED_WITHDRAWAL("Fixed Withdrawal")
}

data class AppSettings(
    val apiEndpoint: String = "https://api.alpha7.demo",
    val tradingMode: TradingMode = TradingMode.DEMO,
    val refreshIntervalMs: Long = 1000,
    val notificationsEnabled: Boolean = true,
    val theme: AppTheme = AppTheme.DARK,
    val compoundStrategy: CompoundStrategy = CompoundStrategy.FULL_COMPOUND,
    val maxDrawdownLimit: Double = 10.0,
    val maxConcurrentPositions: Int = 4
)

data class ConnectionState(
    val isConnected: Boolean = true, val latencyMs: Long = 12,
    val lastUpdate: Long = System.currentTimeMillis(), val dataQuality: Int = 95,
    val mode: TradingMode = TradingMode.DEMO
)

// ============================================================================
// VirtualOrder - wymagane przez PaperTradingPerformanceDatabase (BUILD 0.2.25)
// ============================================================================
data class VirtualOrder(
    val orderId: String = "",
    val clientOrderId: String = "",
    val symbol: String = "",
    val exchange: String = "",
    val nativeSymbol: String = "",
    val side: String = "",
    val executionStyle: String = "",
    val requestedNotional: Double = 0.0,
    val requestedPrice: Double = 0.0,
    val routeScore: Int = 0,
    val timingScore: Int = 0,
    val estimatedCost: Double = 0.0,
    val createdAt: Long = 0L,
    val acknowledgedAt: Long? = null,
    val firstFillAt: Long? = null,
    val terminalAt: Long? = null,
    val filledNotional: Double = 0.0,
    val averageFillPrice: Double = 0.0,
    val totalFees: Double = 0.0,
    val repriceCount: Int = 0,
    val status: String = ""
)
