package com.alpha7.demo.data.market

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * PHASE 1B - CandleEngine
 * Buduje swiece z trade'ow (LIVE / PAPER / REPLAY - ten sam silnik).
 * Zasady:
 *  - trade 12:00:59 nalezy do swiecy 12:00; trade 12:01:00 do 12:01
 *  - duplikaty (tradeId) sa odrzucane
 *  - eventy out-of-order sa liczone, ale nie psuja otwartej swiecy
 *  - przy rollover NIE tworzymy pustych swiec (gap = gap, wykrywa to validator)
 *  - deterministycznie: te same trady => te same swiece
 */
class CandleEngine {

    data class EngineStats(
        var tradesApplied: Long = 0L,
        var duplicates: Long = 0L,
        var outOfOrder: Long = 0L,
        var candlesClosed: Long = 0L,
        var gapRollovers: Long = 0L
    )

    private class OpenState(
        var openTime: Long,
        var open: Double,
        var high: Double,
        var low: Double,
        var close: Double,
        var volume: Double,
        var quoteVolume: Double,
        var tradeCount: Long,
        var firstTradeId: Long?,
        var lastTradeId: Long?
    )

    private val mutex = Mutex()
    private val openStates = HashMap<MarketKey, OpenState>()
    private val seenTrades = HashMap<MarketKey, ArrayDeque<Long>>()
    private val statsMap = HashMap<MarketKey, EngineStats>()

    private val _updated = MutableSharedFlow<CandleUpdatedEvent>(extraBufferCapacity = 8192)
    val updated: SharedFlow<CandleUpdatedEvent> = _updated
    private val _closed = MutableSharedFlow<CandleClosedEvent>(extraBufferCapacity = 8192)
    val closed: SharedFlow<CandleClosedEvent> = _closed

    suspend fun onTrade(
        exchange: String,
        symbol: String,
        timeframes: List<Timeframe>,
        tradeId: Long?,
        price: Double,
        quantity: Double,
        eventTime: Long
    ) {
        if (price <= 0.0 || quantity < 0.0 || eventTime <= 0L) return
        for (tf in timeframes) {
            applyTrade(MarketKey(exchange, symbol, tf), tradeId, price, quantity, eventTime)
        }
    }

    private suspend fun applyTrade(
        key: MarketKey, tradeId: Long?, price: Double, qty: Double, eventTime: Long
    ) = mutex.withLock {
        val st = statsMap.getOrPut(key) { EngineStats() }

        if (tradeId != null) {
            val seen = seenTrades.getOrPut(key) { ArrayDeque() }
            if (seen.contains(tradeId)) { st.duplicates++; return@withLock }
            seen.addLast(tradeId)
            while (seen.size > 20_000) seen.removeFirst()
        }

        val tf = key.timeframe
        val bucket = tf.bucketStart(eventTime)
        val state = openStates[key]

        when {
            state == null -> {
                openStates[key] = OpenState(bucket, price, price, price, price, qty, price * qty, 1L, tradeId, tradeId)
            }
            bucket < state.openTime -> {
                st.outOfOrder++
                return@withLock
            }
            bucket > state.openTime -> {
                if (bucket - state.openTime > tf.durationMs) st.gapRollovers++
                _closed.tryEmit(CandleClosedEvent(toCandle(key, state, isClosed = true)))
                st.candlesClosed++
                openStates[key] = OpenState(bucket, price, price, price, price, qty, price * qty, 1L, tradeId, tradeId)
            }
            else -> {
                state.high = maxOf(state.high, price)
                state.low = minOf(state.low, price)
                state.close = price
                state.volume += qty
                state.quoteVolume += price * qty
                state.tradeCount++
                if (tradeId != null) state.lastTradeId = tradeId
            }
        }

        st.tradesApplied++
        val s = openStates[key]!!
        _updated.tryEmit(CandleUpdatedEvent(toCandle(key, s, isClosed = false)))
    }

    private fun toCandle(key: MarketKey, s: OpenState, isClosed: Boolean): Candle = Candle(
        exchange = key.exchange,
        symbol = key.symbol,
        timeframe = key.timeframe,
        openTime = s.openTime,
        closeTime = key.timeframe.bucketEnd(s.openTime),
        open = s.open, high = s.high, low = s.low, close = s.close,
        volume = s.volume, quoteVolume = s.quoteVolume, tradeCount = s.tradeCount,
        firstTradeId = s.firstTradeId, lastTradeId = s.lastTradeId,
        isClosed = isClosed,
        source = CandleSource.EXCHANGE_WEBSOCKET
    )

    suspend fun snapshot(key: MarketKey): Candle? = mutex.withLock {
        openStates[key]?.let { toCandle(key, it, isClosed = false) }
    }

    suspend fun stats(key: MarketKey): EngineStats = mutex.withLock {
        statsMap[key]?.copy() ?: EngineStats()
    }
}
