package com.alpha7.demo.market

import com.alpha7.demo.data.market.Candle
import com.alpha7.demo.data.market.CandleSource
import com.alpha7.demo.data.market.IndicatorEngine
import com.alpha7.demo.data.market.Timeframe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class IndicatorEngineTest {

    private fun candle(t: Long, o: Double, h: Double, l: Double, c: Double, v: Double) =
        Candle("BINANCE", "BTC/USDT", Timeframe.M1, t, t + 59_999, o, h, l, c, v,
            null, null, null, null, true, CandleSource.EXCHANGE_WEBSOCKET)

    @Test
    fun emaSeries_basic() {
        val e = IndicatorEngine.emaSeries(listOf(1.0, 2.0, 3.0), 2)
        assertEquals(1.0, e[0], 1e-9)
        assertEquals(5.0 / 3.0, e[1], 1e-9)
        assertEquals(23.0 / 9.0, e[2], 1e-9)
    }

    @Test
    fun rsi_allUp_is100() {
        val closes = (1..20).map { it * 1.0 }
        assertEquals(100.0, IndicatorEngine.rsiWilder(closes, 14), 1e-6)
    }

    @Test
    fun atr_constantRange_is2() {
        val cs = (0 until 20).map { i ->
            candle(i * 60_000L, 100.0 + i, 101.0 + i, 99.0 + i, 100.5 + i, 10.0)
        }
        assertEquals(2.0, IndicatorEngine.atrWilder(cs, 14), 1e-6)
    }

    @Test
    fun compute_deterministic_andNotNull() {
        val cs = (0 until 80).map { i ->
            candle(i * 60_000L, 100.0 + (i % 5), 101.0 + (i % 5), 99.0 + (i % 5), 100.0 + (i % 7), 10.0 + i)
        }
        val a = IndicatorEngine.compute(cs)
        val b = IndicatorEngine.compute(cs)
        assertNotNull(a)
        assertEquals(a, b)
    }

    @Test
    fun compute_insufficientHistory_isNull() {
        val cs = (0 until 30).map { i ->
            candle(i * 60_000L, 100.0, 101.0, 99.0, 100.0, 10.0)
        }
        assertEquals(null, IndicatorEngine.compute(cs))
    }

    @Test
    fun compute_rejectsOpenCandles() {
        val cs = (0 until 80).map { i ->
            candle(i * 60_000L, 100.0, 101.0, 99.0, 100.0, 10.0).copy(isClosed = i < 79)
        }
        assertEquals(null, IndicatorEngine.compute(cs))
    }
}
