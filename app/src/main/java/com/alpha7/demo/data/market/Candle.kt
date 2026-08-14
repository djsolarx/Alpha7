package com.alpha7.demo.data.market

enum class CandleSource { EXCHANGE_REST, EXCHANGE_WEBSOCKET, DERIVED }

enum class CandleQuality { VALID, MISSING, DUPLICATE, INVALID, OUT_OF_ORDER, PARTIAL }

data class MarketKey(val exchange: String, val symbol: String, val timeframe: Timeframe)

data class Candle(
    val exchange: String,
    val symbol: String,
    val timeframe: Timeframe,
    val openTime: Long,
    val closeTime: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val quoteVolume: Double? = null,
    val tradeCount: Long? = null,
    val firstTradeId: Long? = null,
    val lastTradeId: Long? = null,
    val isClosed: Boolean,
    val source: CandleSource,
    val quality: CandleQuality = CandleQuality.VALID
) {
    val key: MarketKey get() = MarketKey(exchange, symbol, timeframe)
}

data class CandleUpdatedEvent(val candle: Candle)
data class CandleClosedEvent(val candle: Candle)

interface MarketClock { fun now(): Long }

class RealClock : MarketClock { override fun now(): Long = System.currentTimeMillis() }

class ReplayClock(startMs: Long) : MarketClock {
    private var current: Long = startMs
    override fun now(): Long = current
    fun advanceTo(ts: Long) { if (ts >= current) current = ts }
}
