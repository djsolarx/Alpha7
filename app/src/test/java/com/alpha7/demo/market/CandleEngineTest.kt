package com.alpha7.demo.market

import com.alpha7.demo.data.market.Candle
import com.alpha7.demo.data.market.CandleAggregator
import com.alpha7.demo.data.market.CandleEngine
import com.alpha7.demo.data.market.CandleQuality
import com.alpha7.demo.data.market.CandleSource
import com.alpha7.demo.data.market.CandleValidator
import com.alpha7.demo.data.market.MarketKey
import com.alpha7.demo.data.market.Timeframe
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CandleEngineTest {

    private val key = MarketKey("BINANCE", "BTC/USDT", Timeframe.M1)

    private fun CandleEngine.trade(id: Long, price: Double, qty: Double, t: Long) {
        runBlocking { onTrade("BINANCE", "BTC/USDT", listOf(Timeframe.M1), id, price, qty, t) }
    }

    private fun m1(openTime: Long, o: Double, h: Double, l: Double, c: Double, v: Double) = Candle(
        exchange = "BINANCE", symbol = "BTC/USDT", timeframe = Timeframe.M1,
        openTime = openTime, closeTime = openTime + 59_999L,
        open = o, high = h, low = l, close = c, volume = v,
        isClosed = true, source = CandleSource.EXCHANGE_REST
    )

    @Test
    fun ohlcAndVolumeAggregation() {
        val e = CandleEngine()
        e.trade(1, 100.0, 2.0, 60_000L)
        e.trade(2, 105.0, 3.0, 60_010L)
        e.trade(3, 98.0, 5.0, 60_020L)
        e.trade(4, 103.0, 1.0, 60_030L)
        val snap = runBlocking { e.snapshot(key) }!!
        assertEquals(100.0, snap.open, 1e-9)
        assertEquals(105.0, snap.high, 1e-9)
        assertEquals(98.0, snap.low, 1e-9)
        assertEquals(103.0, snap.close, 1e-9)
        assertEquals(11.0, snap.volume, 1e-9)
    }

    @Test
    fun rolloverBoundary() {
        val e = CandleEngine()
        e.trade(1, 100.0, 1.0, 59_999L)   // naleza do swiecy 0
        e.trade(2, 101.0, 1.0, 60_000L) // naleza do swiecy 60_000
        val snap = runBlocking { e.snapshot(key) }!!
        assertEquals(60_000L, snap.openTime)
        val st = runBlocking { e.stats(key) }
        assertEquals(1L, st.candlesClosed)
    }

    @Test
    fun duplicateTradeIgnored() {
        val e = CandleEngine()
        e.trade(7, 100.0, 2.0, 60_000L)
        e.trade(7, 100.0, 2.0, 60_000L)
        val snap = runBlocking { e.snapshot(key) }!!
        assertEquals(2.0, snap.volume, 1e-9)
        val st = runBlocking { e.stats(key) }
        assertEquals(1L, st.duplicates)
    }

    @Test
    fun m1ToM5Aggregation() {
        val m1s = listOf(
            m1(0L, 100.0, 105.0, 99.0, 101.0, 10.0),
            m1(60_000L, 101.0, 106.0, 100.0, 102.0, 10.0),
            m1(120_000L, 102.0, 107.0, 101.0, 103.0, 10.0),
            m1(180_000L, 103.0, 108.0, 102.0, 104.0, 10.0),
            m1(240_000L, 104.0, 109.0, 103.0, 108.0, 10.0)
        )
        val m5 = CandleAggregator.aggregate(m1s, Timeframe.M5)
        assertEquals(1, m5.size)
        val c = m5[0]
        assertEquals(100.0, c.open, 1e-9)
        assertEquals(109.0, c.high, 1e-9)
        assertEquals(99.0, c.low, 1e-9)
        assertEquals(108.0, c.close, 1e-9)
        assertEquals(50.0, c.volume, 1e-9)
        assertTrue(c.isClosed)
        assertEquals(CandleSource.DERIVED, c.source)
    }

    @Test
    fun gapDetection() {
        val candles = listOf(m1(0L, 100.0, 101.0, 99.0, 100.5, 5.0), m1(60_000L, 100.5, 101.5, 99.5, 101.0, 5.0), m1(180_000L, 101.0, 102.0, 100.0, 101.5, 5.0))
        val report = CandleValidator.analyze(candles, Timeframe.M1)
        assertEquals(1, report.quality.missingBars)
        assertEquals(120_000L, report.gapOpenTimes[0])
        assertTrue(report.quality.completenessPct < 100.0)
    }
}
