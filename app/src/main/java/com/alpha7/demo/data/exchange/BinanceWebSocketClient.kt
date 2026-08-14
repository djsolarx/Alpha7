package com.alpha7.demo.data.exchange

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class BinanceWebSocketClient(
    private val scope: CoroutineScope
) {
    companion object {
        private const val BASE_URL = "wss://stream.binance.com:9443/stream?streams="
        private const val MAX_RECONNECT_DELAY_MS = 30_000L
        private const val INITIAL_RECONNECT_DELAY_MS = 1_000L
        private const val PING_INTERVAL_SECONDS = 20L
    }

    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .pingInterval(PING_INTERVAL_SECONDS, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private val isConnected = AtomicBoolean(false)
    private val isReconnecting = AtomicBoolean(false)
    private val reconnectDelay = AtomicLong(INITIAL_RECONNECT_DELAY_MS)

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus

    private val _feedStatus = MutableStateFlow(DataFeedStatus())
    val feedStatus: StateFlow<DataFeedStatus> = _feedStatus

    private val _trades = MutableSharedFlow<TradeEvent>(extraBufferCapacity = 1000)
    val trades: SharedFlow<TradeEvent> = _trades

    private val _orderBookUpdates = MutableSharedFlow<OrderBookState>(extraBufferCapacity = 500)
    val orderBookUpdates: SharedFlow<OrderBookState> = _orderBookUpdates

    private val _klines = MutableSharedFlow<KlineState>(extraBufferCapacity = 500)
    val klines: SharedFlow<KlineState> = _klines

    private val _tickers = MutableSharedFlow<MarketDataEvent>(extraBufferCapacity = 200)
    val tickers: SharedFlow<MarketDataEvent> = _tickers

    private var symbols: List<String> = emptyList()
    private val messageCounter = AtomicLong(0)
    private val processedCounter = AtomicLong(0)
    private val droppedCounter = AtomicLong(0)
    private val lastMessageTime = AtomicLong(0)
    private val latencies = mutableListOf<Long>()

    fun connect(symbols: List<String>) {
        this.symbols = symbols.map { it.lowercase().replace("/", "") }
        _connectionStatus.value = ConnectionStatus.CONNECTING
        buildAndConnect()
    }

    fun disconnect() {
        isConnected.set(false)
        webSocket?.close(1000, "Alpha7 disconnect")
        webSocket = null
        _connectionStatus.value = ConnectionStatus.DISCONNECTED
    }

    private fun buildAndConnect() {
        val streams = mutableListOf<String>()
        for (symbol in symbols) {
            streams.add("$symbol@trade")
            streams.add("$symbol@depth20@100ms")
            streams.add("$symbol@kline_1s")
            streams.add("$symbol@kline_1m")
            streams.add("$symbol@kline_5m")
            streams.add("$symbol@kline_15m")
            streams.add("$symbol@kline_1h")
            streams.add("$symbol@ticker")
        }

        val url = BASE_URL + streams.joinToString("/")
        val request = Request.Builder().url(url).build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isConnected.set(true)
                isReconnecting.set(false)
                reconnectDelay.set(INITIAL_RECONNECT_DELAY_MS)
                _connectionStatus.value = ConnectionStatus.CONNECTED
                _feedStatus.value = _feedStatus.value.copy(
                    connectionStatus = ConnectionStatus.CONNECTED,
                    symbolsTracked = symbols.size
                )
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val receiveTime = System.currentTimeMillis()
                lastMessageTime.set(receiveTime)
                messageCounter.incrementAndGet()
                scope.launch(Dispatchers.Default) {
                    processMessage(text, receiveTime)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isConnected.set(false)
                _connectionStatus.value = ConnectionStatus.ERROR
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected.set(false)
                _connectionStatus.value = ConnectionStatus.DISCONNECTED
                if (code != 1000) scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (isReconnecting.getAndSet(true)) return
        _connectionStatus.value = ConnectionStatus.RECONNECTING
        val delayMs = reconnectDelay.get()
        reconnectDelay.set(minOf(delayMs * 2, MAX_RECONNECT_DELAY_MS))
        scope.launch {
            delay(delayMs)
            isReconnecting.set(false)
            if (!isConnected.get()) buildAndConnect()
        }
    }

    // "btcusdt@depth20@100ms" -> "BTCUSDT"
    private fun symbolFromStream(streamName: String): String {
        return streamName.substringBefore('@').uppercase()
    }

    private fun processMessage(text: String, receiveTime: Long) {
        try {
            val root = JsonParser.parseString(text).asJsonObject
            val streamName = root.get("stream")?.asString ?: ""
            val data = root.getAsJsonObject("data") ?: return
            val streamSymbol = symbolFromStream(streamName)

            val eventType = data.get("e")?.asString

            // FIX: depth20 NIE ma pola "e" ani "s" -> rozpoznajemy po strukturze,
            // symbol bierzemy z nazwy streama.
            if (eventType == null) {
                if (data.has("lastUpdateId") && data.has("bids") && data.has("asks")) {
                    processPartialDepth(data, streamSymbol, receiveTime)
                    processedCounter.incrementAndGet()
                    updateFeedStatus()
                }
                return
            }

            val eventTime = data.get("E")?.asLong ?: receiveTime
            val latency = (receiveTime - eventTime).coerceAtLeast(0)
            synchronized(latencies) {
                latencies.add(latency)
                if (latencies.size > 1000) latencies.removeAt(0)
            }

            when (eventType) {
                "trade" -> processTrade(data, receiveTime)
                "kline" -> processKline(data, receiveTime)
                "24hrTicker" -> processTicker(data, receiveTime)
            }
            processedCounter.incrementAndGet()
            updateFeedStatus()
        } catch (e: Exception) {
            droppedCounter.incrementAndGet()
        }
    }

    private fun processPartialDepth(data: JsonObject, rawSymbol: String, receiveTime: Long) {
        val bidsArr = data.getAsJsonArray("bids") ?: return
        val asksArr = data.getAsJsonArray("asks") ?: return
        val bids = bidsArr.map { level ->
            val a = level.asJsonArray
            OrderBookLevel(a[0].asDouble, a[1].asDouble)
        }
        val asks = asksArr.map { level ->
            val a = level.asJsonArray
            OrderBookLevel(a[0].asDouble, a[1].asDouble)
        }
        if (bids.isEmpty() || asks.isEmpty()) return

        _orderBookUpdates.tryEmit(
            OrderBookState(
                symbol = rawSymbol,
                bids = bids,
                asks = asks,
                lastUpdateId = data.get("lastUpdateId")?.asLong ?: 0L,
                timestamp = receiveTime,
                receiveTimestamp = receiveTime
            )
        )
    }

    private fun processTrade(data: JsonObject, receiveTime: Long) {
        val trade = gson.fromJson(data, BinanceTrade::class.java)
        _trades.tryEmit(
            TradeEvent(
                symbol = trade.symbol,
                tradeId = trade.tradeId,
                price = trade.priceValue,
                quantity = trade.quantityValue,
                isAggressiveBuy = trade.isAggressiveBuy,
                tradeTime = trade.tradeTime,
                receiveTimestamp = receiveTime
            )
        )
    }

    private fun processKline(data: JsonObject, receiveTime: Long) {
        val kline = gson.fromJson(data, BinanceKline::class.java)
        _klines.tryEmit(
            KlineState(
                symbol = kline.symbol,
                interval = kline.klineData.interval,
                openTime = kline.klineData.openTime,
                closeTime = kline.klineData.closeTime,
                open = kline.klineData.openValue,
                high = kline.klineData.highValue,
                low = kline.klineData.lowValue,
                close = kline.klineData.closeValue,
                volume = kline.klineData.volumeValue,
                tradeCount = kline.klineData.tradeCount,
                isClosed = kline.klineData.isClosed,
                takerBuyVolume = kline.klineData.takerBuyVolumeValue,
                receiveTimestamp = receiveTime
            )
        )
    }

    private fun processTicker(data: JsonObject, receiveTime: Long) {
        val ticker = gson.fromJson(data, BinanceTicker::class.java)
        val lastPrice = ticker.lastPrice.toDoubleOrNull() ?: 0.0
        _tickers.tryEmit(
            MarketDataEvent(
                symbol = ticker.symbol,
                price = lastPrice,
                bid = 0.0,
                ask = 0.0,
                mid = lastPrice,
                spread = 0.0,
                spreadPercent = 0.0,
                volume24h = ticker.volume.toDoubleOrNull() ?: 0.0,
                timestamp = ticker.eventTime,
                receiveTimestamp = receiveTime
            )
        )
    }

    private fun updateFeedStatus() {
        val (avg, p95) = synchronized(latencies) {
            if (latencies.isEmpty()) 0.0 to 0.0
            else {
                val sorted = latencies.sorted()
                val a = sorted.average()
                val idx = (sorted.size * 0.95).toInt().coerceAtMost(sorted.size - 1)
                a to sorted[idx].toDouble()
            }
        }
        _feedStatus.value = _feedStatus.value.copy(
            connectionStatus = _connectionStatus.value,
            messagesReceived = messageCounter.get(),
            messagesProcessed = processedCounter.get(),
            messagesDropped = droppedCounter.get(),
            lastMessageTimestamp = lastMessageTime.get(),
            averageLatencyMs = avg,
            p95LatencyMs = p95,
            symbolsTracked = symbols.size
        )
    }
}
