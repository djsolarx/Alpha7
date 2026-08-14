package com.alpha7.demo.data.exchange
import com.alpha7.demo.engine.patterns.CandlePatternEngine

import com.alpha7.demo.data.FeatureVector
import com.alpha7.demo.data.MarketData
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.sqrt

class ExchangeDataProvider(
    private val scope: CoroutineScope
) {
    companion object {
        val SYMBOLS = listOf("BTC/USDT", "ETH/USDT", "SOL/USDT", "BNB/USDT", "XRP/USDT", "DOGE/USDT", "AVAX/USDT", "LINK/USDT")
        val BINANCE_SYMBOLS = listOf(
            "BTCUSDT", "ETHUSDT", "SOLUSDT", "BNBUSDT",
            "XRPUSDT", "DOGEUSDT", "AVAXUSDT", "LINKUSDT"
        )
        private const val MAX_PRICE_HISTORY = 400
        
        fun mapBinanceToAlpha7Symbol(bin: String): String? {
            return when(bin) {
                "BTCUSDT" -> "BTC/USDT"
                "ETHUSDT" -> "ETH/USDT"
                "SOLUSDT" -> "SOL/USDT"
                "BNBUSDT" -> "BNB/USDT"
                "XRPUSDT" -> "XRP/USDT"
                "DOGEUSDT" -> "DOGE/USDT"
                "AVAXUSDT" -> "AVAX/USDT"
                "LINKUSDT" -> "LINK/USDT"
                else -> null
            }
        }
    }

    private val wsClient = BinanceWebSocketClient(scope)
    private val httpClient = OkHttpClient()
    val orderBookManager = OrderBookManager()

    private val priceHistory = ConcurrentHashMap<String, ConcurrentLinkedDeque<Double>>()
    private val volumeHistory = ConcurrentHashMap<String, ConcurrentLinkedDeque<Double>>()
    private val highHistory = ConcurrentHashMap<String, ConcurrentLinkedDeque<Double>>()
    private val lowHistory = ConcurrentHashMap<String, ConcurrentLinkedDeque<Double>>()
    private val tradeHistory = ConcurrentHashMap<String, ConcurrentLinkedDeque<TradeEvent>>()
    private val lastPrices = ConcurrentHashMap<String, Double>()
    private val lastClosedOpenTime = ConcurrentHashMap<String, Long>()
    private val tickerVolumes = ConcurrentHashMap<String, Double>()
    private val gapCounter = AtomicLong(0)

    @Volatile
    var clockOffsetMs: Long = 0
        private set

    private val _marketState = MutableStateFlow<Map<String, MarketDataState>>(emptyMap())
    val marketState: StateFlow<Map<String, MarketDataState>> = _marketState

    private val _feedStatus = MutableStateFlow(DataFeedStatus())
    val feedStatus: StateFlow<DataFeedStatus> = _feedStatus

    private var collectionJob: Job? = null
    @Volatile private var started = false

    data class MarketDataState(
        val symbol: String, val price: Double, val bid: Double, val ask: Double,
        val mid: Double, val spread: Double, val spreadPercent: Double, val volume24h: Double,
        val obiL1: Double, val obiL5: Double, val obiL10: Double,
        val priceHistory: List<Double>, val volumeHistory: List<Double>,
        val highHistory: List<Double>, val lowHistory: List<Double>,
        val recentTrades: List<TradeEvent>, val timestamp: Long
    )

    fun start() {
        if (started) return
        started = true
        wsClient.connect(BINANCE_SYMBOLS)
        initHistories()
        scope.launch(Dispatchers.IO) { fetchClockOffset() }
        seedHistoriesFromRest()
        subscribeToStreams()
        startCollectionLoop()
    }

    fun getFeedStatus(): DataFeedStatus = _feedStatus.value

    fun stop() {
        started = false
        collectionJob?.cancel()
        wsClient.disconnect()
    }

    private fun initHistories() {
        for (symbol in SYMBOLS) {
            priceHistory[symbol] = ConcurrentLinkedDeque()
            volumeHistory[symbol] = ConcurrentLinkedDeque()
            highHistory[symbol] = ConcurrentLinkedDeque()
            lowHistory[symbol] = ConcurrentLinkedDeque()
            tradeHistory[symbol] = ConcurrentLinkedDeque()
        }
    }

    private suspend fun fetchClockOffset() {
        try {
            val request = okhttp3.Request.Builder().url("https://api.binance.com/api/v3/time").build()
            httpClient.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string() ?: return
                    val serverTime = JsonParser.parseString(body).asJsonObject.get("serverTime")?.asLong ?: return
                    clockOffsetMs = serverTime - System.currentTimeMillis()
                }
            }
        } catch (e: Exception) { /* clock offset opcjonalny */ }
    }

    private fun seedHistoriesFromRest() {
        scope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis() - clockOffsetMs
            for (symbol in SYMBOLS) {
                try {
                    val bSymbol = symbol.replace("/", "")
                    val url = "https://api.binance.com/api/v3/klines?symbol=$bSymbol&interval=1s&limit=500"
                    val request = okhttp3.Request.Builder().url(url).build()
                    httpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val body = response.body?.string() ?: return@use
                            val arr = JsonParser.parseString(body).asJsonArray
                            for (el in arr) {
                                val k = el.asJsonArray
                                val openTime = k[0].asLong
                                val closeTime = k[6].asLong
                                if (closeTime > now) continue
                                appendClosedCandle(
                                    symbol, openTime,
                                    k[2].asDouble, k[3].asDouble, k[4].asDouble, k[5].asDouble,
                                    triggerResync = false
                                )
                            }
                        }
                    }
                } catch (e: Exception) { /* wypelni sie na zywo */ }
            }
        }
    }

    private fun appendClosedCandle(
        symbol: String, openTime: Long,
        high: Double, low: Double, close: Double, volume: Double,
        triggerResync: Boolean
    ) {
        val last = lastClosedOpenTime[symbol]
        if (last != null && openTime <= last) return
        if (triggerResync && last != null && openTime > last + 1000) {
            val missing = (openTime - (last + 1000)) / 1000
            gapCounter.addAndGet(missing)
            scope.launch(Dispatchers.IO) { resyncSymbol(symbol) }
        }
        lastClosedOpenTime[symbol] = openTime

        priceHistory[symbol]?.apply { addLast(close); while (size > MAX_PRICE_HISTORY) removeFirst() }
        highHistory[symbol]?.apply { addLast(high); while (size > MAX_PRICE_HISTORY) removeFirst() }
        lowHistory[symbol]?.apply { addLast(low); while (size > MAX_PRICE_HISTORY) removeFirst() }
        volumeHistory[symbol]?.apply { addLast(volume); while (size > MAX_PRICE_HISTORY) removeFirst() }
    }

    private suspend fun resyncSymbol(symbol: String) {
        try {
            val bSymbol = symbol.replace("/", "")
            val now = System.currentTimeMillis() - clockOffsetMs
            var start = (lastClosedOpenTime[symbol] ?: return) + 1000
            while (start < now - 1000) {
                val url = "https://api.binance.com/api/v3/klines?symbol=$bSymbol&interval=1s&startTime=$start&limit=1000"
                val request = okhttp3.Request.Builder().url(url).build()
                val text = httpClient.newCall(request).execute().use { it.body?.string() } ?: return
                val arr = JsonParser.parseString(text).asJsonArray
                if (arr.size() == 0) return
                for (el in arr) {
                    val k = el.asJsonArray
                    val openTime = k[0].asLong
                    if (k[6].asLong > now) continue
                    appendClosedCandle(
                        symbol, openTime,
                        k[2].asDouble, k[3].asDouble, k[4].asDouble, k[5].asDouble,
                        triggerResync = false
                    )
                }
                start = arr.last().asJsonArray[0].asLong + 1000
                if (arr.size() < 1000) break
            }
        } catch (e: Exception) { /* resync best-effort */ }
    }

    private fun subscribeToStreams() {
        scope.launch {
            wsClient.orderBookUpdates.collect { orderBook ->
                val symbol = mapBinanceToAlpha7Symbol(orderBook.symbol)
                if (symbol != null) orderBookManager.update(orderBook.copy(symbol = symbol))
            }
        }
        scope.launch {
            wsClient.trades.collect { trade ->
                val symbol = mapBinanceToAlpha7Symbol(trade.symbol)
                if (symbol != null) {
                    lastPrices[symbol] = trade.price
                    val deque = tradeHistory[symbol]
                    deque?.addLast(trade.copy(symbol = symbol))
                    while ((deque?.size ?: 0) > 500) deque?.removeFirst()
                }
            }
        }
        scope.launch {
            wsClient.klines.collect { kline ->
                val symbol = mapBinanceToAlpha7Symbol(kline.symbol)
                if (symbol != null) {
                    lastPrices[symbol] = kline.close
                    if (kline.interval == "1s") {
                        if (kline.isClosed) {
                            appendClosedCandle(
                                symbol, kline.openTime,
                                kline.high, kline.low, kline.close, kline.volume,
                                triggerResync = true
                            )
                        }
                    }
                }
            }
        }
        scope.launch {
            wsClient.tickers.collect { ticker ->
                val symbol = mapBinanceToAlpha7Symbol(ticker.symbol)
                if (symbol != null) {
                    tickerVolumes[symbol] = ticker.volume24h
                    lastPrices[symbol] = ticker.price
                }
            }
        }
        scope.launch {
            var prevConnected = false
            wsClient.connectionStatus.collect { s ->
                val nowConnected = s == ConnectionStatus.CONNECTED
                if (nowConnected && !prevConnected && started) {
                    for (symbol in SYMBOLS) {
                        scope.launch(Dispatchers.IO) { resyncSymbol(symbol) }
                    }
                }
                prevConnected = nowConnected
                _feedStatus.value = _feedStatus.value.copy(connectionStatus = s)
            }
        }
        scope.launch {
            wsClient.feedStatus.collect { s ->
                _feedStatus.value = s.copy(
                    connectionStatus = _feedStatus.value.connectionStatus,
                    sequenceGaps = gapCounter.get()
                )
            }
        }
    }

    private fun startCollectionLoop() {
        collectionJob = scope.launch {
            while (isActive) {
                collectMarketState()
                delay(1000)
            }
        }
    }

    private fun collectMarketState() {
        val states = mutableMapOf<String, MarketDataState>()
        for (symbol in SYMBOLS) {
            val price = lastPrices[symbol] ?: continue
            val orderBook = orderBookManager.getOrderBook(symbol)
            val bid = orderBook?.bestBid?.price ?: price
            val ask = orderBook?.bestAsk?.price ?: price
            val mid = orderBook?.midPrice ?: price
            val spread = orderBook?.spread ?: 0.0
            val spreadPercent = orderBook?.spreadPercent ?: 0.0

            states[symbol] = MarketDataState(
                symbol = symbol, price = price, bid = bid, ask = ask, mid = mid,
                spread = spread, spreadPercent = spreadPercent,
                volume24h = tickerVolumes[symbol] ?: 0.0,
                obiL1 = orderBook?.obiL1 ?: 0.0, obiL5 = orderBook?.obiL5 ?: 0.0, obiL10 = orderBook?.obiL10 ?: 0.0,
                priceHistory = priceHistory[symbol]?.toList() ?: emptyList(),
                volumeHistory = volumeHistory[symbol]?.toList() ?: emptyList(),
                highHistory = highHistory[symbol]?.toList() ?: emptyList(),
                lowHistory = lowHistory[symbol]?.toList() ?: emptyList(),
                recentTrades = tradeHistory[symbol]?.toList()?.takeLast(50) ?: emptyList(),
                timestamp = System.currentTimeMillis()
            )
        }
        _marketState.value = states
    }

    fun getFeatureVector(symbol: String): FeatureVector? {
        val state = _marketState.value[symbol] ?: return null
        return calculateFeatures(state)
    }

    private fun calculateFeatures(state: MarketDataState): FeatureVector {
        val history = state.priceHistory
        val n = history.size
        val momentum3 = if (n >= 4) ((history[n - 1] / history[n - 4]) - 1) * 100 else 0.0
        val momentum6 = if (n >= 7) ((history[n - 1] / history[n - 7]) - 1) * 100 else 0.0
        val momentum12 = if (n >= 13) ((history[n - 1] / history[n - 13]) - 1) * 100 else 0.0
        val momentum1m = if (n >= 61) ((history[n - 1] / history[n - 61]) - 1) * 100 else 0.0
        val momentum5m = if (n >= 301) ((history[n - 1] / history[n - 301]) - 1) * 100 else 0.0

        val atr = if (state.priceHistory.size > 2) { 
            val ph = state.priceHistory.takeLast(120)
            (1 until ph.size).map { abs(ph[it] - ph[it - 1]) }.average() 
        } else calculateATR(state)
        val atrPercent = if (state.price > 0) (atr / state.price) * 100 else 0.0

        val start = maxOf(1, n - 120)
        val rets = if (n > start) (start until n).map { (history[it] / history[it - 1]) - 1 } else emptyList()
        val atr1mPercent = if (rets.isNotEmpty()) standardDeviation(rets) * sqrt(60.0) * 100 else 0.0

        val volumes = state.volumeHistory
        val volumeRatio = if (volumes.size >= 11) {
            val avgVol = volumes.dropLast(1).takeLast(10).average()
            if (avgVol > 0) volumes.last() / avgVol else 1.0
        } else 1.0

        val rsi = calculateRSI(history, 14)
        val volatilityRegime = calculateVolatilityRegime(history)
        val trendStrength = if (n >= 10) {
            val recent = history.takeLast(10)
            ((recent.last() / recent.first()) - 1) * 100
        } else 0.0

        val mtfAlignment = (signDir(momentum12) + signDir(momentum1m) + signDir(momentum5m)) / 3.0

        val m1Return = if (n >= 61) ((history[n - 1] / history[n - 61]) - 1) * 100 else 0.0
        val m5Return = if (n >= 301) ((history[n - 1] / history[n - 301]) - 1) * 100 else 0.0
        val m15Return = if (n >= 901) ((history[n - 1] / history[n - 901]) - 1) * 100 else 0.0

        val ema12 = calculateEMA(history, 12)
        val ema26 = calculateEMA(history, 26)
        val ema50 = calculateEMA(history, 50)
        val emaSpreadPct = if (ema26 > 0) ((ema12 - ema26) / ema26) * 100 else 0.0

        val emaSlopePct = if (n >= 10) {
            val recentEma = calculateEMA(history.takeLast(10), 12)
            val prevEma = calculateEMA(history.takeLast(20).dropLast(10), 12)
            if (prevEma > 0) ((recentEma - prevEma) / prevEma) * 100 else 0.0
        } else 0.0

        val emaAlignment = (signDir(ema12 - ema26) + signDir(ema26 - ema50)) / 2.0

        val (bbPos, bbWid) = calculateBollinger(history, 20)
        val macdHist = calculateMACD(history)

        android.util.Log.d("ALPHA7_FEAT", "history.size=$n, m1m=$momentum1m, m5m=$momentum5m, atr1m=$atr1mPercent")

        // ===== CANDLE PATTERN ANALYSIS =====
        val patternEngine = CandlePatternEngine()
        val tempFeatures = FeatureVector(
            momentum3 = momentum3, momentum6 = momentum6, momentum12 = momentum12,
            momentum1m = momentum1m, momentum5m = momentum5m,
            atr = atr, atrPercent = atrPercent, atr1mPercent = atr1mPercent,
            volumeRatio = volumeRatio, obImbalance = 0.0, rsi = rsi,
            volatilityRegime = volatilityRegime, trendStrength = trendStrength, mtfAlignment = mtfAlignment,
            m1Return = m1Return, m5Return = m5Return, m15Return = m15Return,
            emaSpreadPct = emaSpreadPct, emaSlopePct = emaSlopePct, emaAlignment = emaAlignment,
            bbPosition = bbPos, bbWidthPct = bbWid, macdHist = macdHist,
            macdHistSlope = 0.0, vwapDistancePct = 0.0, realizedVolPct = 0.0,
            volRatio = 1.0, volumeAcceleration = 1.0, tradeImbalance = 0.0,
            obiL1 = 0.0, obiL10 = 0.0, spreadBps = 0.0, featureSource = "1s"
        )
        val patternResult = patternEngine.analyzeFromFeatures(tempFeatures)
        if (patternResult.qualityScore > 0) {
            android.util.Log.d("ALPHA7_CANDLE", "${state.symbol}: ${patternResult.patternName}(${patternResult.patternTier}) score=${patternResult.qualityScore} dir=${patternResult.direction}")
        }

        return FeatureVector(
            momentum3 = momentum3, momentum6 = momentum6, momentum12 = momentum12,
            momentum1m = momentum1m, momentum5m = momentum5m,
            atr = atr, atrPercent = atrPercent, atr1mPercent = atr1mPercent,
            volumeRatio = volumeRatio, obImbalance = 0.0, rsi = rsi,
            volatilityRegime = volatilityRegime, trendStrength = trendStrength,
            mtfAlignment = mtfAlignment,
            m1Return = m1Return, m5Return = m5Return, m15Return = m15Return,
            emaSpreadPct = emaSpreadPct, emaSlopePct = emaSlopePct, emaAlignment = emaAlignment,
            bbPosition = bbPos, bbWidthPct = bbWid, macdHist = macdHist,
            macdHistSlope = 0.0, vwapDistancePct = 0.0, realizedVolPct = 0.0,
            volRatio = 1.0, volumeAcceleration = 1.0, tradeImbalance = 0.0,
            obiL1 = 0.0, obiL10 = 0.0, spreadBps = 0.0,
            featureSource = "1s",
            candlePatternScore = patternResult.qualityScore,
            candlePatternDirection = patternResult.direction,
            candlePatternName = patternResult.patternName,
            candlePatternTier = patternResult.patternTier,
            candleSignalLevel = patternResult.signalLevel,
            hasStrongCandlePattern = patternResult.qualityScore >= 70
        )
    }

    // ===== HELPER FUNCTIONS =====
    
    private fun calculateATR(state: MarketDataState): Double {
        val prices = state.priceHistory.takeLast(14)
        if (prices.size < 2) return 0.0
        val trs = (1 until prices.size).map { abs(prices[it] - prices[it-1]) }
        return trs.average()
    }
    
    private fun standardDeviation(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val mean = values.average()
        val variance = values.map { (it - mean) * (it - mean) }.average()
        return sqrt(variance)
    }
    
    private fun calculateRSI(prices: List<Double>, period: Int): Double {
        if (prices.size < period + 1) return 50.0
        val changes = (1 until prices.size).map { prices[it] - prices[it-1] }
        val gains = changes.filter { it > 0 }
        val losses = changes.filter { it < 0 }.map { abs(it) }
        val avgGain = if (gains.isNotEmpty()) gains.takeLast(period).average() else 0.0
        val avgLoss = if (losses.isNotEmpty()) losses.takeLast(period).average() else 0.0
        if (avgLoss == 0.0) return 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }
    
    private fun calculateVolatilityRegime(prices: List<Double>): Double {
        if (prices.size < 20) return 0.5
        val returns = (1 until prices.size).map { (prices[it] - prices[it-1]) / prices[it-1] }
        val vol = standardDeviation(returns.takeLast(20))
        return (vol * 1000).coerceIn(0.0, 1.0)
    }
    
    private fun signDir(value: Double): Double {
        return when {
            value > 0.01 -> 1.0
            value < -0.01 -> -1.0
            else -> 0.0
        }
    }
    
    private fun calculateEMA(prices: List<Double>, period: Int): Double {
        if (prices.isEmpty()) return 0.0
        if (prices.size < period) return prices.average()
        val multiplier = 2.0 / (period + 1)
        var ema = prices.take(period).average()
        for (i in period until prices.size) {
            ema = (prices[i] - ema) * multiplier + ema
        }
        return ema
    }
    
    private fun calculateBollinger(prices: List<Double>, period: Int): Pair<Double, Double> {
        if (prices.size < period) return Pair(0.5, 0.0)
        val recent = prices.takeLast(period)
        val mean = recent.average()
        val std = standardDeviation(recent)
        val upper = mean + 2 * std
        val lower = mean - 2 * std
        val position = if (upper > lower) (prices.last() - lower) / (upper - lower) else 0.5
        val width = if (mean > 0) (upper - lower) / mean * 100 else 0.0
        return Pair(position.coerceIn(0.0, 1.0), width)
    }
    
    private fun calculateMACD(prices: List<Double>): Double {
        if (prices.size < 26) return 0.0
        val ema12 = calculateEMA(prices, 12)
        val ema26 = calculateEMA(prices, 26)
        return ema12 - ema26
    }
}
