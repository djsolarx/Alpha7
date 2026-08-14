package com.alpha7.demo

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alpha7.demo.data.*
import com.alpha7.demo.data.exchange.*
import com.alpha7.demo.engine.*
import com.alpha7.demo.engine.paper.CandidateOpportunity
import com.alpha7.demo.engine.paper.MultiPortfolioPaperExperimentEngine
import com.alpha7.demo.engine.prediction.PredictionEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class UiState(
    val markets: List<MarketData> = emptyList(),
    val features: Map<String, FeatureVector> = emptyMap(),
    val alphaScores: Map<String, AlphaScoreBreakdown> = emptyMap(),
    val evs: Map<String, EVCaculation> = emptyMap(),
    val portfolio: PortfolioState = PortfolioState(),
    val portfolioMetrics: PortfolioMetrics = PortfolioMetrics(),
    val openPositions: List<PositionV2> = emptyList(),
    val closedTrades: List<ClosedTradeV2> = emptyList(),
    val strategyGenomes: List<StrategyGenome> = emptyList(),
    val ensembleStats: String = "No active strategies",
    val marketSituations: List<MarketSituation> = emptyList(),
    val memoryStats: MemoryStats = MemoryStats(),
    val settings: AppSettings = AppSettings(),
    val connectionState: ConnectionState = ConnectionState(),
    val dataQuality: DataQualityReport? = null,
    val modelStatus: com.alpha7.demo.engine.prediction.ModelStatus = com.alpha7.demo.engine.prediction.ModelStatus(),
    val experimentSnapshot: com.alpha7.demo.engine.paper.ExperimentSnapshot? = null,
    val selectedSymbol: String = "BTC/USDT",
    val aiStatus: AIStatus = AIStatus("INITIALIZING", "Starting...", 0, 0, 0),
    val currentTick: Int = 0
)

class Alpha7ViewModel : ViewModel() {
    private val simulator = MarketSimulator()
    private val alphaEngine = AlphaEngine()
    private val riskEngine = RiskAllocationEngine()
    private val exitEngine = ExitEngine()
    private val portfolioEngine = PortfolioEngine()
    private val analyticsEngine = PortfolioAnalyticsEngine()
    private val strategyLab = StrategyLab()
    private val memoryEngine = MemoryEngine()
    private val dataQualityEngine = DataQualityEngine()
    private val predictionEngine = PredictionEngine()
    private val exchangeDataProvider = ExchangeDataProvider(viewModelScope)
    private val experimentEngine = MultiPortfolioPaperExperimentEngine(100.0)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state
    private var tradeIdCounter = 0
    private var positionIdCounter = 0
    private var tickCounter = 0
    private var useRealData = true

    init {
        val initialGenomes = strategyLab.initialize()
        _state.value = UiState(strategyGenomes = initialGenomes, ensembleStats = strategyLab.getEnsembleStats())
        exchangeDataProvider.start()
        startSimulation()
        viewModelScope.launch { delay(6000); trainModel() }
    }

    private fun trainModel() {
        val histories = exchangeDataProvider.marketState.value.values.map { it.priceHistory }
        _state.value = _state.value.copy(modelStatus = predictionEngine.status.value)
    }

    override fun onCleared() { super.onCleared(); exchangeDataProvider.stop() }
    fun selectSymbol(symbol: String) { _state.value = _state.value.copy(selectedSymbol = symbol) }
    fun updateSettings(s: AppSettings) { _state.value = _state.value.copy(settings = s) }
    fun toggleDataSource() { useRealData = !useRealData }
    fun refreshStrategies() {
        val u = strategyLab.updateFromTrades(_state.value.closedTrades)
        _state.value = _state.value.copy(strategyGenomes = u, ensembleStats = strategyLab.getEnsembleStats())
    }

    private fun startSimulation() {
        viewModelScope.launch { delay(3000); while (true) { tick(); delay(_state.value.settings.refreshIntervalMs) } }
    }

    private fun timingProxy(f: FeatureVector): Int {
        val dir = if (f.momentum12 > 0) 1.0 else if (f.momentum12 < 0) -1.0 else 0.0
        val align = if (dir != 0.0 && (f.momentum3 > 0) == (dir > 0)) 25.0 else 0.0
        val flow = 25.0 * (f.obImbalance * dir).coerceIn(-1.0, 1.0)
        val mtf = 25.0 * (f.mtfAlignment * dir).coerceIn(-1.0, 1.0)
        return (50.0 + align + flow + mtf).toInt().coerceIn(0, 100)
    }

    private fun tick() {
        tickCounter++
        if (tickCounter % 120 == 0) trainModel()
        val current = _state.value
        val realMarketState = exchangeDataProvider.marketState.value
        val feedStatus = exchangeDataProvider.getFeedStatus()
        val orderBookAges = mutableMapOf<String, Long>()
        for (s in ExchangeDataProvider.SYMBOLS) orderBookAges[s] = exchangeDataProvider.orderBookManager.getDataAge(s)
        val dqReport = dataQualityEngine.evaluate(feedStatus, realMarketState, orderBookAges, ExchangeDataProvider.SYMBOLS.size)
        val uiDQ = dqReport

        val updatedMarkets = mutableListOf<MarketData>()
        val featuresMap = mutableMapOf<String, FeatureVector>()
        if (useRealData && realMarketState.isNotEmpty()) {
            for ((symbol, st) in realMarketState) {
                val fv = exchangeDataProvider.getFeatureVector(symbol)
                if (fv != null) featuresMap[symbol] = fv
                updatedMarkets += MarketData(symbol, st.price, st.price, st.price, st.price, st.price, st.volume24h, st.bid, st.ask, 0.0, st.priceHistory, st.volumeHistory, st.highHistory, st.lowHistory)
            }
        } else {
            for (m in current.markets) {
                val prev = m.price; val np = simulator.stepPrice(m.price, m.trend); val nt = simulator.stepTrend(m.trend)
                val vol = simulator.generateVolume(m.volume, (np - prev) / prev)
                val (b, a) = simulator.generateBidAsk(np, simulator.generateSpreadBps(2.0))
                updatedMarkets += m.copy(price = np, trend = nt, volume = vol, bid = b, ask = a, high = np, low = np, close = np,
                    history = m.history.takeLast(119) + np, volumeHistory = m.volumeHistory.takeLast(119) + vol,
                    highHistory = m.highHistory.takeLast(119) + np, lowHistory = m.lowHistory.takeLast(119) + np)
            }
        }

        val scoresMap = mutableMapOf<String, AlphaScoreBreakdown>()
        val evsMap = mutableMapOf<String, EVCaculation>()
        for (m in updatedMarkets) {
            val f = featuresMap[m.symbol] ?: continue
            val score = alphaEngine.calculateAlphaScore(f)
            val pWin = predictionEngine.calibratedPUp(f) ?: score.probabilityOfWin()
            scoresMap[m.symbol] = score
            evsMap[m.symbol] = alphaEngine.calculateEV(pWin, f, m)
            android.util.Log.d("ALPHA7_TICK", "${m.symbol}: pWin=${"%.3f".format(pWin)}, score=${score.totalScore}, EV=${"%.4f".format(evsMap[m.symbol]?.netEV ?: 0.0)}")
        }

        val dqsMultiplier = dataQualityEngine.getDQSMultiplier(dqReport)
        val tradingAllowed = dataQualityEngine.isTradeAllowed(dqReport) && useRealData

        // ===== BUILD 0.2.32: wspolny strumien okazji dla 3 niezaleznych portfeli =====
        val candidates = mutableListOf<CandidateOpportunity>()
        val spreadMap = mutableMapOf<String, Double>()
        for (m in updatedMarkets) {
            val f = featuresMap[m.symbol] ?: continue
            val sc = scoresMap[m.symbol] ?: continue
            val ev = evsMap[m.symbol] ?: continue
            val mid = (m.bid + m.ask) / 2.0
            val spBps = if (mid > 0) (m.ask - m.bid) / mid * 10000.0 else 0.0
            spreadMap[m.symbol] = spBps
            candidates += CandidateOpportunity(m.symbol, sc.totalScore, ev.netEV, timingProxy(f), spBps, m.price, if (f.candlePatternDirection == "BEARISH" && f.candlePatternScore >= 60 && f.momentum5m < -0.02) "SHORT" else if (f.candlePatternDirection == "BULLISH" && f.candlePatternScore >= 60 && f.momentum5m > 0.02) "LONG" else "NEUTRAL")
        }
        if (tradingAllowed) {
            experimentEngine.onTick(tickCounter.toLong(), candidates, updatedMarkets.associate { it.symbol to it.price }, spreadMap)
        }
        val expSnap = experimentEngine.snapshot()
        if (tickCounter % 30 == 0) {
            for (a in expSnap.arms) Log.i("ALPHA7_AB",
                "${a.armId} eq=${"%.2f".format(a.equity)} roi=${"%.2f".format(a.roiPct)}% trades=${a.trades} wr=${"%.0f".format(a.winRate * 100)}% exp=${"%.4f".format(a.expectancy)} dd=${"%.2f".format(a.maxDrawdownPct)}% open=${a.openPositions}")
        }

        var portfolio = current.portfolio
        val openPositions = current.openPositions.toMutableList()
        val closedTrades = current.closedTrades.toMutableList()
        val updatedPositions = openPositions.map { pos ->
            val m = updatedMarkets.find { it.symbol == pos.symbol }
            if (m != null) {
                val cv = pos.quantity * m.price; val up = cv - pos.investedAmount
                val upp = if (pos.investedAmount > 0) up / pos.investedAmount * 100 else 0.0
                val ev = evsMap[pos.symbol]?.netEV ?: 0.0
                pos.copy(currentPrice = m.price, currentValue = cv, unrealizedPnl = up, unrealizedPnlPercent = upp,
                    peakPrice = maxOf(pos.peakPrice, m.price), currentEV = ev, evCollapseTicks = if (ev <= 0) pos.evCollapseTicks + 1 else 0)
            } else pos
        }.toMutableList()

        val toClose = mutableListOf<PositionV2>()
        for (pos in updatedPositions) {
            val m = updatedMarkets.find { it.symbol == pos.symbol } ?: continue
            val f = featuresMap[pos.symbol] ?: continue
            val sc = scoresMap[pos.symbol] ?: continue
            val ev = evsMap[pos.symbol]?.netEV ?: 0.0
            val bestOther = evsMap.entries.filter { it.key != pos.symbol && updatedPositions.none { p -> p.symbol == it.key } }.maxOfOrNull { it.value.netEV } ?: 0.0
            if (exitEngine.evaluateExit(pos, m.price, ev, sc.totalScore, f, updatedPositions, current.settings.maxConcurrentPositions, bestOther, tickCounter).shouldExit) toClose += pos
        }
        for (pos in toClose) {
            val m = updatedMarkets.find { it.symbol == pos.symbol } ?: continue
            val f = featuresMap[pos.symbol] ?: continue
            val sc = scoresMap[pos.symbol] ?: continue
            val ev = evsMap[pos.symbol]?.netEV ?: 0.0
            val dec = exitEngine.evaluateExit(pos, m.price, ev, sc.totalScore, f, updatedPositions, current.settings.maxConcurrentPositions, 0.0, tickCounter)
            val (np, ct) = portfolioEngine.closePosition(portfolio, pos, m.price, dec.reason, ++tradeIdCounter, tickCounter)
            portfolio = np; closedTrades.add(0, ct); updatedPositions.remove(pos)
        }

        var opportunities = 0
        if (tradingAllowed) for (m in updatedMarkets) {
            if (updatedPositions.any { it.symbol == m.symbol }) continue
            val f = featuresMap[m.symbol] ?: continue
            val sc = scoresMap[m.symbol] ?: continue
            val ev = evsMap[m.symbol] ?: continue
            val adj = ev.copy(netEV = ev.netEV * dqsMultiplier)
            if (!adj.isProfitable) continue
            when (val rv = riskEngine.checkRisk(portfolio, adj, updatedPositions, m.symbol)) {
                is RiskVerdict.Approved -> {
                    val al = riskEngine.allocatePosition(adj, f, portfolio)
                    if (al.notionalAmount > 0) { val (np, npo) = portfolioEngine.openPosition(portfolio, m.symbol, m.price, al.notionalAmount, sc.totalScore, adj.netEV, ++positionIdCounter, tickCounter); portfolio = np; updatedPositions += npo; opportunities++ }
                }
                is RiskVerdict.ReducedSize -> {
                    val al = riskEngine.allocatePosition(adj, f, portfolio, rv.factor)
                    if (al.notionalAmount > 0) { val (np, npo) = portfolioEngine.openPosition(portfolio, m.symbol, m.price, al.notionalAmount, sc.totalScore, adj.netEV, ++positionIdCounter, tickCounter); portfolio = np; updatedPositions += npo; opportunities++ }
                }
                is RiskVerdict.Rejected -> {}
            }
        }

        portfolio = portfolioEngine.updatePortfolio(portfolio, updatedPositions, tickCounter)
        val pm = analyticsEngine.calculateMetrics(portfolio.equityCurve, closedTrades)
        var genomes = current.strategyGenomes; var ens = current.ensembleStats
        if (tickCounter % 5 == 0) { genomes = strategyLab.updateFromTrades(closedTrades); ens = strategyLab.getEnsembleStats() }
        val selM = updatedMarkets.find { it.symbol == current.selectedSymbol }
        val selF = featuresMap[current.selectedSymbol]
        val regime = memoryEngine.detectRegime(selF)
        if (tickCounter % 3 == 0 && selM != null && selF != null) memoryEngine.recordSituation(current.selectedSymbol, selF, regime)
        if (tickCounter % 2 == 0) memoryEngine.assignOutcome()
        val situations = memoryEngine.getSituations()
        val memStats = memoryEngine.getStats().copy(currentRegime = regime)
        val conn = ConnectionState(feedStatus.connectionStatus == ConnectionStatus.CONNECTED, feedStatus.averageLatencyMs.toLong(), feedStatus.lastMessageTimestamp, dqReport.dqs, current.settings.tradingMode)
        val label = if (useRealData) "LIVE" else "SIM"
        val ai = when {
            !tradingAllowed && useRealData -> AIStatus("DATA QUALITY GATE", "DQS=${dqReport.dqs} - trading paused", updatedMarkets.size, 0, updatedPositions.size)
            toClose.isNotEmpty() -> AIStatus("EXECUTING EXITS [$label]", "Closing ${toClose.size}", updatedMarkets.size, opportunities, updatedPositions.size)
            opportunities > 0 -> AIStatus("ALLOCATING [$label]", "Opening $opportunities", updatedMarkets.size, opportunities, updatedPositions.size)
            updatedPositions.isNotEmpty() -> AIStatus("MONITORING [$label]", "Tracking ${updatedPositions.size}", updatedMarkets.size, opportunities, updatedPositions.size)
            else -> AIStatus("SCANNING [$label]", "Analyzing ${updatedMarkets.size} markets", updatedMarkets.size, opportunities, updatedPositions.size)
        }
        _state.value = current.copy(
            markets = updatedMarkets, features = featuresMap, alphaScores = scoresMap, evs = evsMap,
            portfolio = portfolio, portfolioMetrics = pm, openPositions = updatedPositions.toList(),
            closedTrades = closedTrades.take(50), strategyGenomes = genomes, ensembleStats = ens,
            marketSituations = situations, memoryStats = memStats, connectionState = conn,
            dataQuality = uiDQ, modelStatus = predictionEngine.status.value, experimentSnapshot = expSnap,
            aiStatus = ai, currentTick = tickCounter
        )
    }
}
