package com.alpha7.demo.data.market

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * PHASE 2 - IndicatorEngine
 * Deterministyczne wskazniki liczone WYLACZNIE na zamknietych swiecach.
 * Zero look-ahead: snapshot opisuje stan na closeTime ostatniej zamknietej swiecy.
 * Ten sam kod dla LIVE / PAPER / REPLAY.
 */
data class IndicatorSnapshot(
    val closeTime: Long, val close: Double,
    val ema9: Double, val ema21: Double, val ema50: Double,
    val emaSpreadPct: Double, val emaSlopePct: Double, val emaAlignment: Double,
    val rsi14: Double,
    val atr: Double, val atrPct: Double,
    val bbPosition: Double, val bbWidthPct: Double,
    val macdHist: Double, val macdHistSlope: Double,
    val vwap: Double, val vwapDistancePct: Double,
    val realizedVolPct: Double, val volRatio: Double,
    val rvol: Double, val volumeAcceleration: Double,
    val m1: Double, val m5: Double, val m15: Double
)

object IndicatorEngine {

    fun emaSeries(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty() || period <= 0) return emptyList()
        val alpha = 2.0 / (period + 1)
        val out = ArrayList<Double>(values.size)
        var prev = values[0]
        out.add(prev)
        for (i in 1 until values.size) {
            prev = alpha * values[i] + (1 - alpha) * prev
            out.add(prev)
        }
        return out
    }

    fun rsiWilder(closes: List<Double>, period: Int = 14): Double {
        if (closes.size < period + 1) return 50.0
        var gain = 0.0
        var loss = 0.0
        for (i in 1..period) {
            val d = closes[i] - closes[i - 1]
            if (d > 0) gain += d else loss -= d
        }
        var avgGain = gain / period
        var avgLoss = loss / period
        for (i in period + 1 until closes.size) {
            val d = closes[i] - closes[i - 1]
            avgGain = (avgGain * (period - 1) + maxOf(d, 0.0)) / period
            avgLoss = (avgLoss * (period - 1) + maxOf(-d, 0.0)) / period
        }
        return if (avgLoss == 0.0) 100.0 else 100.0 - 100.0 / (1.0 + avgGain / avgLoss)
    }

    fun atrWilder(candles: List<Candle>, period: Int = 14): Double {
        if (candles.size < 2) return 0.0
        val trs = ArrayList<Double>(candles.size)
        trs.add(candles[0].high - candles[0].low)
        for (i in 1 until candles.size) {
            val c = candles[i]
            val pc = candles[i - 1].close
            trs.add(maxOf(c.high - c.low, abs(c.high - pc), abs(c.low - pc)))
        }
        if (trs.size < period) return trs.average()
        var atr = trs.subList(0, period).average()
        for (i in period until trs.size) atr = (atr * (period - 1) + trs[i]) / period
        return atr
    }

    fun stdev(values: List<Double>): Double {
        if (values.size < 2) return 0.0
        val mean = values.average()
        val variance = values.map { (it - mean) * (it - mean) }.average()
        return sqrt(variance)
    }

    /** Wymaga >= 60 zamknietych swiec, inaczej null (insufficient history). */
    fun compute(candles: List<Candle>): IndicatorSnapshot? {
        if (candles.size < 60) return null
        if (candles.any { !it.isClosed }) return null

        val closes = candles.map { it.close }
        val last = closes.last()

        val e9 = emaSeries(closes, 9)
        val e21 = emaSeries(closes, 21)
        val e50 = emaSeries(closes, 50)
        val ema9 = e9.last()
        val ema21 = e21.last()
        val ema50 = e50.last()
        val emaSpreadPct = (ema9 - ema21) / last * 100.0
        val emaSlopePct = if (e9.size > 5) (e9.last() - e9[e9.size - 6]) / last * 100.0 else 0.0
        val align = (if (ema9 > ema21) 1.0 else -1.0) +
            (if (ema21 > ema50) 1.0 else -1.0) +
            (if (last > ema50) 1.0 else -1.0)
        val emaAlignment = align / 3.0

        val rsi14 = rsiWilder(closes, 14)

        val atr = atrWilder(candles, 14)
        val atrPct = if (last > 0) atr / last * 100.0 else 0.0

        val win20 = closes.takeLast(20)
        val mid = win20.average()
        val sd20 = stdev(win20)
        val upper = mid + 2.0 * sd20
        val lower = mid - 2.0 * sd20
        val bbPosition = if (upper > lower) ((last - lower) / (upper - lower)).coerceIn(0.0, 1.0) else 0.5
        val bbWidthPct = if (mid > 0) (upper - lower) / mid * 100.0 else 0.0

        val e12 = emaSeries(closes, 12)
        val e26 = emaSeries(closes, 26)
        val macdLine = e12.zip(e26).map { it.first - it.second }
        val signalLine = emaSeries(macdLine, 9)
        val hist = macdLine.zip(signalLine).map { it.first - it.second }
        val macdHist = hist.last()
        val macdHistSlope = if (hist.size > 3) hist.last() - hist[hist.size - 4] else 0.0

        val win60 = candles.takeLast(60)
        var pv = 0.0
        var vv = 0.0
        for (k in win60) {
            val tp = (k.high + k.low + k.close) / 3.0
            pv += tp * k.volume
            vv += k.volume
        }
        val vwap = if (vv > 0) pv / vv else last
        val vwapDistancePct = if (vwap > 0) (last - vwap) / vwap * 100.0 else 0.0

        val n = closes.size
        val rets30 = (n - 30 until n).map { ln(closes[it] / closes[it - 1]) }
        val realizedVolPct = stdev(rets30) * 100.0
        val retsBase = (n - 90 until n - 30).map { ln(closes[it] / closes[it - 1]) }
        val baseVol = stdev(retsBase)
        val volRatio = if (baseVol > 0) (stdev(rets30) / baseVol).coerceIn(0.0, 10.0) else 1.0

        val vols = candles.map { it.volume }
        val avgVol20 = vols.takeLast(21).dropLast(1).average()
        val rvol = if (avgVol20 > 0) (vols.last() / avgVol20).coerceIn(0.0, 50.0) else 1.0
        val volumeAcceleration = if (vols.size >= 10) {
            val recent = vols.takeLast(5).average()
            val before = vols.takeLast(10).dropLast(5).average()
            if (before > 0) (recent / before).coerceIn(0.0, 20.0) else 1.0
        } else 1.0

        val m1 = (last / closes[n - 2] - 1.0) * 100.0
        val m5 = (last / closes[n - 6] - 1.0) * 100.0
        val m15 = (last / closes[n - 16] - 1.0) * 100.0

        return IndicatorSnapshot(
            closeTime = candles.last().closeTime, close = last,
            ema9 = ema9, ema21 = ema21, ema50 = ema50,
            emaSpreadPct = emaSpreadPct, emaSlopePct = emaSlopePct, emaAlignment = emaAlignment,
            rsi14 = rsi14,
            atr = atr, atrPct = atrPct,
            bbPosition = bbPosition, bbWidthPct = bbWidthPct,
            macdHist = macdHist, macdHistSlope = macdHistSlope,
            vwap = vwap, vwapDistancePct = vwapDistancePct,
            realizedVolPct = realizedVolPct, volRatio = volRatio,
            rvol = rvol, volumeAcceleration = volumeAcceleration,
            m1 = m1, m5 = m5, m15 = m15
        )
    }
}
