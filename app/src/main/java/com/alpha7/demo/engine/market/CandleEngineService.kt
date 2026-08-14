package com.alpha7.demo.engine.market

import android.content.Context
import com.alpha7.demo.data.exchange.BinanceWebSocketClient
import com.alpha7.demo.data.market.Candle
import com.alpha7.demo.data.market.CandleAggregator
import com.alpha7.demo.data.market.CandleEngine
import com.alpha7.demo.data.market.CandleSource
import com.alpha7.demo.data.market.CandleValidator
import com.alpha7.demo.data.market.InMemoryCandleStore
import com.alpha7.demo.data.market.MarketKey
import com.alpha7.demo.data.market.SqliteCandleStore
import com.alpha7.demo.data.market.Timeframe
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import kotlin.math.abs

data class SymbolCandleStatus(
    val symbol: String,
    val m1Bars: Int = 0,
    val m5Bars: Int = 0,
    val completeness: Double = 0.0,
    val gaps: Int = 0,
    val duplicates: Int = 0,
    val reconciliation: String = "PENDING",
    val tradesApplied: Long = 0,
    val candlesClosed: Long = 0,
    val engineDuplicates: Long = 0,
    val outOfOrder: Long = 0
)

data class CandleServiceStatus(
    val started: Boolean = false,
    val symbols: List<SymbolCandleStatus> = emptyList(),
    val lastRefresh: Long = 0L
)

/**
 * PHASE 1B - serwis spinajacy:
 * live trades -> CandleEngine -> CandleStore (memory + SQLite)
 * REST seed -> Validator -> store'y -> agregacja M1->M5 -> reconciliacja z REST M5
 */
class CandleEngineService(context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val wsClient = BinanceWebSocketClient(scope)
    private val httpClient = OkHttpClient()

    val candleEngine = CandleEngine()
    val memoryStore = InMemoryCandleStore(2000)
    val sqliteStore = SqliteCandleStore(context)

    private val _status = MutableStateFlow(CandleServiceStatus())
    val status: StateFlow<CandleServiceStatus> = _status

    companion object {
    val SYMBOLS = listOf("BTC/USDT", "ETH/USDT", "SOL/USDT", "BNB/USDT", "XRP/USDT", "DOGE/USDT", "AVAX/USDT", "LINK/USDT", "ADA/USDT", "DOT/USDT", "LTC/USDT", "ATOM/USDT")
    }

    fun start() {
        if (_status.value.started) return
        _status.value = _status.value.copy(started = true)
        wsClient.connect(SYMBOLS)

        // 1) live trades -> CandleEngine (M1 + M5)
        scope.launch {
            wsClient.trades.collect { t ->
                candleEngine.onTrade(
                    "BINANCE", t.symbol, listOf(Timeframe.M1, Timeframe.M5),
                    t.tradeId, t.price, t.quantity, t.tradeTime
                )
            }
        }

        // 2) zamkniete swiece -> store'y (persistencja = TEST 12)
        scope.launch {
            candleEngine.closed.collect { ev ->
                memoryStore.save(ev.candle)
                sqliteStore.save(ev.candle)
            }
        }

        // 3) seed historii + cykliczna agregacja i reconciliacja
        scope.launch {
            seedHistory()
            while (isActive) {
                refresh()
                delay(15_000)
            }
        }
    }

    fun stop() {
        wsClient.disconnect()
        scope.cancel()
    }

    private suspend fun seedHistory() {
        for (symbol in SYMBOLS) {
            try {
                val ex = symbol.replace("/", "")
                val url = "https://api.binance.com/api/v3/klines?symbol=$ex&interval=1m&limit=500"
                val req = okhttp3.Request.Builder().url(url).build()
                val body = httpClient.newCall(req).execute().use { it.body?.string() } ?: continue
                val arr = JsonParser.parseString(body).asJsonArray
                val candles = arr.map { el ->
                    val k = el.asJsonArray
                    Candle(
                        exchange = "BINANCE", symbol = symbol, timeframe = Timeframe.M1,
                        openTime = k[0].asLong, closeTime = k[6].asLong,
                        open = k[1].asDouble, high = k[2].asDouble,
                        low = k[3].asDouble, close = k[4].asDouble,
                        volume = k[5].asDouble, quoteVolume = k[7].asDouble,
                        tradeCount = k[8].asLong,
                        isClosed = true, source = CandleSource.EXCHANGE_REST
                    )
                }
                val report = CandleValidator.analyze(candles, Timeframe.M1)
                memoryStore.saveAll(report.cleaned)
                sqliteStore.saveAll(report.cleaned)
                memoryStore.saveAll(CandleAggregator.aggregate(report.cleaned, Timeframe.M5))
            } catch (e: Exception) { /* ponowi sie przy refresh */ }
        }
    }

    private suspend fun refresh() {
        val list = mutableListOf<SymbolCandleStatus>()
        for (symbol in SYMBOLS) {
            val key1 = MarketKey("BINANCE", symbol, Timeframe.M1)
            val key5 = MarketKey("BINANCE", symbol, Timeframe.M5)

            val m1 = memoryStore.getLatest(key1, 2000)
            val derived = CandleAggregator.aggregate(m1, Timeframe.M5)
            memoryStore.saveAll(derived)
            val m5 = memoryStore.getLatest(key5, 1000)

            val rep = CandleValidator.analyze(m1, Timeframe.M1)
            val recon = reconcile(symbol, derived.filter { it.isClosed })
            val st = candleEngine.stats(key1)

            list.add(
                SymbolCandleStatus(
                    symbol = symbol,
                    m1Bars = m1.size,
                    m5Bars = m5.size,
                    completeness = rep.quality.completenessPct,
                    gaps = rep.quality.missingBars,
                    duplicates = rep.quality.duplicateBars,
                    reconciliation = recon,
                    tradesApplied = st.tradesApplied,
                    candlesClosed = st.candlesClosed,
                    engineDuplicates = st.duplicates,
                    outOfOrder = st.outOfOrder
                )
            )
        }
        _status.value = CandleServiceStatus(true, list, System.currentTimeMillis())
    }

    // TEST 14: lokalne M1->M5 vs REST M5
    private suspend fun reconcile(symbol: String, derivedM5: List<Candle>): String {
        if (derivedM5.size < 5) return "WAITING"
        return try {
            val ex = symbol.replace("/", "")
            val url = "https://api.binance.com/api/v3/klines?symbol=$ex&interval=5m&limit=200"
            val req = okhttp3.Request.Builder().url(url).build()
            val body = httpClient.newCall(req).execute().use { it.body?.string() } ?: return "ERROR"
            val arr = JsonParser.parseString(body).asJsonArray
            val remote = arr.associate { el ->
                val k = el.asJsonArray
                k[0].asLong to k
            }
            var compared = 0
            var match = 0
            for (d in derivedM5) {
                val r = remote[d.openTime] ?: continue
                compared++
                val tol = 1e-6
                val ok = abs(r[1].asDouble - d.open) <= r[1].asDouble * tol &&
                        abs(r[2].asDouble - d.high) <= r[2].asDouble * tol &&
                        abs(r[3].asDouble - d.low) <= r[3].asDouble * tol &&
                        abs(r[4].asDouble - d.close) <= r[4].asDouble * tol
                if (ok) match++
            }
            when {
                compared == 0 -> "WAITING"
                match == compared -> "MATCH"
                else -> "MISMATCH($match/$compared)"
            }
        } catch (e: Exception) {
            "ERROR"
        }
    }
}
