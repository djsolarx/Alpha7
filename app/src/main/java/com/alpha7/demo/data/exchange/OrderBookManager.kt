package com.alpha7.demo.data.exchange

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * ALPHA7 FAZA A — Order Book Manager
 *
 * Utrzymuje lokalny stan order booka dla każdego symbolu.
 * Binance @depth20@100ms daje nam partial book depth (20 poziomów),
 * więc nie potrzebujemy REST snapshot + incremental updates.
 * Wystarczy aktualizować cały book co 100ms.
 */
class OrderBookManager {

    private val books = ConcurrentHashMap<String, OrderBookState>()
    private val _state = MutableStateFlow<Map<String, OrderBookState>>(emptyMap())
    val state: StateFlow<Map<String, OrderBookState>> = _state

    private val lastUpdateTimes = ConcurrentHashMap<String, Long>()

    fun update(orderBook: OrderBookState) {
        if (orderBook.symbol.isEmpty()) return

        val existing = books[orderBook.symbol]

        // Partial book depth: aktualizujemy cały book
        // (depth20 daje pełny snapshot co 100ms)
        books[orderBook.symbol] = orderBook
        lastUpdateTimes[orderBook.symbol] = orderBook.receiveTimestamp

        _state.value = books.toMap()
    }

    fun getOrderBook(symbol: String): OrderBookState? = books[symbol]

    fun getBestBid(symbol: String): OrderBookLevel? = books[symbol]?.bestBid
    fun getBestAsk(symbol: String): OrderBookLevel? = books[symbol]?.bestAsk
    fun getMidPrice(symbol: String): Double = books[symbol]?.midPrice ?: 0.0
    fun getSpread(symbol: String): Double = books[symbol]?.spread ?: 0.0
    fun getSpreadPercent(symbol: String): Double = books[symbol]?.spreadPercent ?: 0.0

    fun getOBIL1(symbol: String): Double = books[symbol]?.obiL1 ?: 0.0
    fun getOBIL5(symbol: String): Double = books[symbol]?.obiL5 ?: 0.0
    fun getOBIL10(symbol: String): Double = books[symbol]?.obiL10 ?: 0.0

    fun getBidVolumeL1(symbol: String): Double = books[symbol]?.bidVolumeL1 ?: 0.0
    fun getAskVolumeL1(symbol: String): Double = books[symbol]?.askVolumeL1 ?: 0.0
    fun getBidVolumeL5(symbol: String): Double = books[symbol]?.bidVolumeL5 ?: 0.0
    fun getAskVolumeL5(symbol: String): Double = books[symbol]?.askVolumeL5 ?: 0.0
    fun getBidVolumeL10(symbol: String): Double = books[symbol]?.bidVolumeL10 ?: 0.0
    fun getAskVolumeL10(symbol: String): Double = books[symbol]?.askVolumeL10 ?: 0.0

    fun getDataAge(symbol: String): Long {
        val lastUpdate = lastUpdateTimes[symbol] ?: return Long.MAX_VALUE
        return System.currentTimeMillis() - lastUpdate
    }

    fun isFresh(symbol: String, maxAgeMs: Long = 2000): Boolean {
        return getDataAge(symbol) <= maxAgeMs
    }

    fun clear() {
        books.clear()
        lastUpdateTimes.clear()
        _state.value = emptyMap()
    }
}
