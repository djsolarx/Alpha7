package com.alpha7.demo.engine.patterns

import com.alpha7.demo.data.FeatureVector
import com.alpha7.demo.data.market.Candle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class CandlePatternEngine {
    data class CandleAnatomy(
        val body: Double, val range: Double,
        val upperWick: Double, val lowerWick: Double,
        val bodyRatio: Double, val upperWickRatio: Double, val lowerWickRatio: Double,
        val closePosition: Double, val isBullish: Boolean
    ) {
        companion object {
            fun analyze(c: Candle): CandleAnatomy {
                val body = abs(c.close - c.open)
                val range = if (c.high - c.low > 1e-9) c.high - c.low else 1e-9
                val uw = c.high - max(c.open, c.close)
                val lw = min(c.open, c.close) - c.low
                return CandleAnatomy(body, range, uw, lw, body/range, uw/range, lw/range, (c.close - c.low)/range, c.close > c.open)
            }
        }
    }

    enum class PatternClass { REVERSAL, CONTINUATION, BREAKOUT, BREAKDOWN, EXHAUSTION, INDECISION }
    enum class PatternDirection { BULLISH, BEARISH, NEUTRAL }
    enum class PatternTier { S, A, B, C }
    enum class SignalLevel { PATTERN, SETUP, TRADE }

    data class PatternContext(
        val trend: String, val atSupport: Boolean, val atResistance: Boolean,
        val volumeConfirmed: Boolean, val atrRatio: Double,
        val htfAligned: Boolean, val liquiditySweep: Boolean,
        val spreadBps: Double, val rvol: Double
    )

    data class DetectedPattern(
        val name: String, val tier: PatternTier, val patternClass: PatternClass,
        val direction: PatternDirection, val baseStrength: Double,
        val qualityScore: Int, val antiFakePenalties: List<String>,
        val signalLevel: SignalLevel
    )

    data class AnalysisResult(
        val patterns: List<DetectedPattern>,
        val bestPattern: DetectedPattern?,
        val candleScore: Int,
        val signalDirection: PatternDirection,
        val hasStrongSignal: Boolean,
        val patternSummary: String
    )

    fun analyze(candles: List<Candle>, context: PatternContext): AnalysisResult {
        if (candles.size < 5) return AnalysisResult(emptyList(), null, 0, PatternDirection.NEUTRAL, false, "INSUFFICIENT_DATA")
        val patterns = mutableListOf<DetectedPattern>()
        val a = candles.map { CandleAnatomy.analyze(it) }
        val i = a.size - 1

        // ===== TIER S (14 patterns) =====
        if (!a[i-1].isBullish && a[i].isBullish && a[i].body > a[i-1].body * 1.1 && a[i].bodyRatio > 0.55)
            patterns.add(build("Bullish Engulfing", PatternTier.S, PatternClass.REVERSAL, PatternDirection.BULLISH, 85.0, context))
        if (a[i-1].isBullish && !a[i].isBullish && a[i].body > a[i-1].body * 1.1 && a[i].bodyRatio > 0.55)
            patterns.add(build("Bearish Engulfing", PatternTier.S, PatternClass.REVERSAL, PatternDirection.BEARISH, 85.0, context))
        if (a[i].lowerWickRatio >= 0.55 && a[i].upperWickRatio < 0.2 && a[i].bodyRatio < 0.35 && a[i].closePosition > 0.6 && (context.trend.contains("DOWN") || context.atSupport || context.liquiditySweep))
            patterns.add(build("Hammer", PatternTier.S, PatternClass.REVERSAL, PatternDirection.BULLISH, 78.0, context))
        if (a[i].upperWickRatio >= 0.55 && a[i].lowerWickRatio < 0.2 && a[i].bodyRatio < 0.35 && a[i].closePosition < 0.4 && (context.trend.contains("UP") || context.atResistance || context.liquiditySweep))
            patterns.add(build("Shooting Star", PatternTier.S, PatternClass.REVERSAL, PatternDirection.BEARISH, 78.0, context))
        if (!a[i-2].isBullish && a[i-2].bodyRatio > 0.5 && a[i-1].bodyRatio < 0.35 && a[i].isBullish && a[i].bodyRatio > 0.55 && a[i].body > a[i-2].body * 0.6)
            patterns.add(build("Morning Star", PatternTier.S, PatternClass.REVERSAL, PatternDirection.BULLISH, 90.0, context))
        if (a[i-2].isBullish && a[i-2].bodyRatio > 0.5 && a[i-1].bodyRatio < 0.35 && !a[i].isBullish && a[i].bodyRatio > 0.55 && a[i].body > a[i-2].body * 0.6)
            patterns.add(build("Evening Star", PatternTier.S, PatternClass.REVERSAL, PatternDirection.BEARISH, 90.0, context))
        if (a[i].isBullish && candles[i].high > candles[i-1].high && candles[i].low < candles[i-1].low && a[i].bodyRatio > 0.5)
            patterns.add(build("Bullish Outside Bar", PatternTier.S, PatternClass.BREAKOUT, PatternDirection.BULLISH, 80.0, context))
        if (!a[i].isBullish && candles[i].high > candles[i-1].high && candles[i].low < candles[i-1].low && a[i].bodyRatio > 0.5)
            patterns.add(build("Bearish Outside Bar", PatternTier.S, PatternClass.BREAKDOWN, PatternDirection.BEARISH, 80.0, context))
        if (candles[i].low < candles[i-1].low && a[i].isBullish && a[i].bodyRatio > 0.5 && a[i].closePosition > 0.7 && context.atSupport)
            patterns.add(build("Key Reversal Bullish", PatternTier.S, PatternClass.REVERSAL, PatternDirection.BULLISH, 88.0, context))
        if (candles[i].high > candles[i-1].high && !a[i].isBullish && a[i].bodyRatio > 0.5 && a[i].closePosition < 0.3 && context.atResistance)
            patterns.add(build("Key Reversal Bearish", PatternTier.S, PatternClass.REVERSAL, PatternDirection.BEARISH, 88.0, context))
        if (candles[i].low < candles[i-1].low * 0.999 && a[i].isBullish && a[i].closePosition > 0.7 && a[i].lowerWickRatio > 0.3)
            patterns.add(build("Liquidity Sweep Bullish", PatternTier.S, PatternClass.REVERSAL, PatternDirection.BULLISH, 85.0, context))
        if (candles[i].high > candles[i-1].high * 1.001 && !a[i].isBullish && a[i].closePosition < 0.3 && a[i].upperWickRatio > 0.3)
            patterns.add(build("Liquidity Sweep Bearish", PatternTier.S, PatternClass.REVERSAL, PatternDirection.BEARISH, 85.0, context))
        if (candles[i].high > candles[i-1].high && !a[i].isBullish && candles[i].close < candles[i-1].high)
            patterns.add(build("Failed Breakout Bearish", PatternTier.S, PatternClass.EXHAUSTION, PatternDirection.BEARISH, 82.0, context))
        if (candles[i].low < candles[i-1].low && a[i].isBullish && candles[i].close > candles[i-1].low)
            patterns.add(build("Failed Breakout Bullish", PatternTier.S, PatternClass.EXHAUSTION, PatternDirection.BULLISH, 82.0, context))

        // ===== TIER A (8 patterns) =====
        if (!a[i-1].isBullish && a[i].isBullish && candles[i].open < candles[i-1].low && candles[i].close > (candles[i-1].open + candles[i-1].close)/2 && a[i].bodyRatio > 0.5)
            patterns.add(build("Piercing Pattern", PatternTier.A, PatternClass.REVERSAL, PatternDirection.BULLISH, 72.0, context))
        if (a[i-1].isBullish && !a[i].isBullish && candles[i].open > candles[i-1].high && candles[i].close < (candles[i-1].open + candles[i-1].close)/2 && a[i].bodyRatio > 0.5)
            patterns.add(build("Dark Cloud Cover", PatternTier.A, PatternClass.REVERSAL, PatternDirection.BEARISH, 72.0, context))
        if (!a[i-1].isBullish && a[i].isBullish && a[i].bodyRatio < 0.4 && candles[i].high < candles[i-1].high && candles[i].low > candles[i-1].low && a[i-1].bodyRatio > 0.6)
            patterns.add(build("Bullish Harami", PatternTier.A, PatternClass.INDECISION, PatternDirection.BULLISH, 60.0, context))
        if (a[i-1].isBullish && !a[i].isBullish && a[i].bodyRatio < 0.4 && candles[i].high < candles[i-1].high && candles[i].low > candles[i-1].low && a[i-1].bodyRatio > 0.6)
            patterns.add(build("Bearish Harami", PatternTier.A, PatternClass.INDECISION, PatternDirection.BEARISH, 60.0, context))
        if (a[i-2].isBullish && a[i-1].isBullish && a[i].isBullish && a[i-2].bodyRatio > 0.5 && a[i-1].bodyRatio > 0.5 && a[i].bodyRatio > 0.5 && candles[i].close > candles[i-1].close && candles[i-1].close > candles[i-2].close)
            patterns.add(build("Three White Soldiers", PatternTier.A, PatternClass.CONTINUATION, PatternDirection.BULLISH, 75.0, context))
        if (!a[i-2].isBullish && !a[i-1].isBullish && !a[i].isBullish && a[i-2].bodyRatio > 0.5 && a[i-1].bodyRatio > 0.5 && a[i].bodyRatio > 0.5 && candles[i].close < candles[i-1].close && candles[i-1].close < candles[i-2].close)
            patterns.add(build("Three Black Crows", PatternTier.A, PatternClass.CONTINUATION, PatternDirection.BEARISH, 75.0, context))
        if (a[i].isBullish && a[i].bodyRatio > 0.85 && a[i].upperWickRatio < 0.08 && a[i].lowerWickRatio < 0.08)
            patterns.add(build("Bullish Marubozu", PatternTier.A, PatternClass.CONTINUATION, PatternDirection.BULLISH, 70.0, context))
        if (!a[i].isBullish && a[i].bodyRatio > 0.85 && a[i].upperWickRatio < 0.08 && a[i].lowerWickRatio < 0.08)
            patterns.add(build("Bearish Marubozu", PatternTier.A, PatternClass.CONTINUATION, PatternDirection.BEARISH, 70.0, context))

        // ===== TIER B (3 patterns) =====
        if (a[i].bodyRatio < 0.1 && a[i].range > 0)
            patterns.add(build("Doji", PatternTier.B, PatternClass.INDECISION, PatternDirection.NEUTRAL, 45.0, context))
        if (candles[i].high < candles[i-1].high && candles[i].low > candles[i-1].low)
            patterns.add(build("Inside Bar", PatternTier.B, PatternClass.INDECISION, PatternDirection.NEUTRAL, 50.0, context))
        if (context.atrRatio > 2.0 && (a[i].upperWickRatio > 0.4 || a[i].lowerWickRatio > 0.4) && a[i].bodyRatio < 0.35) {
            val dir = if (a[i].upperWickRatio > 0.4) PatternDirection.BEARISH else PatternDirection.BULLISH
            patterns.add(build("Exhaustion Candle", PatternTier.B, PatternClass.EXHAUSTION, dir, 65.0, context))
        }

        val ranked = patterns.sortedByDescending { it.qualityScore }
        val best = ranked.firstOrNull()
        val candleScore = best?.qualityScore ?: 0
        val hasStrong = candleScore >= 70
        val summary = if (best != null) "${best.name}(${best.tier}) score=$candleScore dir=${best.direction}" else "NO_PATTERN"
        android.util.Log.d("ALPHA7_CANDLE", "Analyzed ${candles.size} candles: $summary")
        return AnalysisResult(ranked, best, candleScore, best?.direction ?: PatternDirection.NEUTRAL, hasStrong, summary)
    }

    private fun build(name: String, tier: PatternTier, cls: PatternClass, dir: PatternDirection, base: Double, ctx: PatternContext): DetectedPattern {
        var score = base.toInt()
        val penalties = mutableListOf<String>()

        // ===== BONUSES =====
        if (dir == PatternDirection.BULLISH && ctx.atSupport) score += 15
        if (dir == PatternDirection.BEARISH && ctx.atResistance) score += 15
        if (ctx.volumeConfirmed && ctx.rvol > 1.5) score += 10
        else if (ctx.rvol > 1.2) score += 5
        if (ctx.atrRatio > 1.0) score += 8
        else if (ctx.atrRatio > 0.7) score += 4
        if (ctx.htfAligned) score += 12
        if (ctx.liquiditySweep) score += 12

        // ===== ANTI-FAKE PENALTIES =====
        // AF#1: Trend conflict
        if (cls == PatternClass.REVERSAL) {
            if (dir == PatternDirection.BULLISH && ctx.trend == "STRONG_DOWNTREND") { score -= 25; penalties.add("TREND_CONFLICT") }
            if (dir == PatternDirection.BEARISH && ctx.trend == "STRONG_UPTREND") { score -= 25; penalties.add("TREND_CONFLICT") }
        }
        // AF#3: No volume confirmation for reversal
        if (cls == PatternClass.REVERSAL && !ctx.volumeConfirmed) { score -= 12; penalties.add("NO_VOLUME_CONFIRM") }
        // AF#5: Candle too small relative to ATR
        if (ctx.atrRatio < 0.3) { score -= 10; penalties.add("SMALL_CANDLE") }
        // AF#14: Spread too wide
        if (ctx.spreadBps > 10.0) { score -= 20; penalties.add("WIDE_SPREAD") }
        else if (ctx.spreadBps > 5.0) { score -= 8; penalties.add("MODERATE_SPREAD") }
        // AF#12: HTF conflict for continuation
        if (cls == PatternClass.CONTINUATION && !ctx.htfAligned) { score -= 15; penalties.add("HTF_CONFLICT") }
        // AF#16: Cost check
        val totalCostBps = ctx.spreadBps + 20.0
        if (totalCostBps > 30.0) { score -= 15; penalties.add("HIGH_COST") }

        score = score.coerceIn(0, 100)

        // Signal level: Pattern -> Setup -> Trade
        val level = when {
            score >= 75 && ctx.volumeConfirmed && penalties.isEmpty() -> SignalLevel.TRADE
            score >= 60 && penalties.size <= 1 -> SignalLevel.SETUP
            else -> SignalLevel.PATTERN
        }

        return DetectedPattern(name, tier, cls, dir, base, score, penalties, level)
    }

    // ===== UPROSZCZONA ANALIZA Z FEATURES (bez surowych świec) =====
    data class FeaturePatternResult(
        val patternName: String,
        val patternTier: String,
        val direction: String,
        val qualityScore: Int,
        val signalLevel: String
    )

    fun analyzeFromFeatures(features: FeatureVector): FeaturePatternResult {
        val momentum = features.momentum5m
        val rvol = features.volumeRatio
        val atrPct = features.atr1mPercent
        val mtfAlignment = features.mtfAlignment
        val emaAlign = features.emaAlignment
        val trendStrength = features.trendStrength

        android.util.Log.d("ALPHA7_CANDLE_DEBUG", "features: m5m=${"%.3f".format(momentum)}, rvol=${"%.2f".format(rvol)}, atr=${"%.3f".format(atrPct)}, mtf=${"%.2f".format(mtfAlignment)}")

        val patterns = mutableListOf<FeaturePatternResult>()

        // ===== TIER S PATTERNS (Most Important) =====

        // Bullish Engulfing proxy (silny momentum + volume + HTF alignment)
        if (momentum > 0.02 && rvol > 1.2 && mtfAlignment > 0.3) {
            var score = 85
            // Anti-Fake #1: Trend conflict
            if (trendStrength < -0.5) score -= 25
            // Anti-Fake #3: Volume confirmation
            if (rvol < 1.5) score -= 10
            // Anti-Fake #5: ATR confirmation
            if (atrPct < 0.02) score -= 10
            patterns.add(FeaturePatternResult("Bullish Engulfing", "S", "BULLISH", score.coerceIn(0, 100), "SETUP"))
            android.util.Log.d("ALPHA7_CANDLE_DEBUG", "DETECTED: Bullish Engulfing score=$score")
        }

        // Bearish Engulfing proxy
        if (momentum < -0.02 && rvol > 1.2 && mtfAlignment < -0.3) {
            var score = 85
            if (trendStrength > 0.5) score -= 25
            if (rvol < 1.5) score -= 10
            if (atrPct < 0.02) score -= 10
            patterns.add(FeaturePatternResult("Bearish Engulfing", "S", "BEARISH", score.coerceIn(0, 100), "SETUP"))
            android.util.Log.d("ALPHA7_CANDLE_DEBUG", "DETECTED: Bearish Engulfing score=$score")
        }

        // Hammer proxy (reversal at support - downtrend + volatility)
        if (momentum < -0.01 && momentum > -0.1 && atrPct > 0.02 && mtfAlignment < -0.2) {
            var score = 75
            // Anti-Fake #2: Support/Resistance
            if (mtfAlignment < -0.5) score += 10
            // Anti-Fake #3: Volume
            if (rvol > 1.5) score += 10
            patterns.add(FeaturePatternResult("Hammer", "S", "BULLISH", score.coerceIn(0, 100), "SETUP"))
            android.util.Log.d("ALPHA7_CANDLE_DEBUG", "DETECTED: Hammer score=$score")
        }

        // Shooting Star proxy (reversal at resistance - uptrend + volatility)
        if (momentum > 0.01 && momentum < 0.1 && atrPct > 0.02 && mtfAlignment > 0.2) {
            var score = 75
            if (mtfAlignment > 0.5) score += 10
            if (rvol > 1.5) score += 10
            patterns.add(FeaturePatternResult("Shooting Star", "S", "BEARISH", score.coerceIn(0, 100), "SETUP"))
            android.util.Log.d("ALPHA7_CANDLE_DEBUG", "DETECTED: Shooting Star score=$score")
        }

        // ===== TIER A PATTERNS =====

        // Marubozu proxy (strong momentum + low volatility)
        if (momentum > 0.03 && atrPct < 0.03 && rvol > 1.0) {
            patterns.add(FeaturePatternResult("Bullish Marubozu", "A", "BULLISH", 70, "SETUP"))
            android.util.Log.d("ALPHA7_CANDLE_DEBUG", "DETECTED: Bullish Marubozu")
        }
        if (momentum < -0.03 && atrPct < 0.03 && rvol > 1.0) {
            patterns.add(FeaturePatternResult("Bearish Marubozu", "A", "BEARISH", 70, "SETUP"))
            android.util.Log.d("ALPHA7_CANDLE_DEBUG", "DETECTED: Bearish Marubozu")
        }

        // Three White Soldiers proxy (sustained uptrend)
        if (momentum > 0.025 && features.momentum12 > 0.02 && emaAlign > 0.3) {
            patterns.add(FeaturePatternResult("Three White Soldiers", "A", "BULLISH", 75, "SETUP"))
            android.util.Log.d("ALPHA7_CANDLE_DEBUG", "DETECTED: Three White Soldiers")
        }

        // Three Black Crows proxy
        if (momentum < -0.025 && features.momentum12 < -0.02 && emaAlign < -0.3) {
            patterns.add(FeaturePatternResult("Three Black Crows", "A", "BEARISH", 75, "SETUP"))
            android.util.Log.d("ALPHA7_CANDLE_DEBUG", "DETECTED: Three Black Crows")
        }

        // ===== TIER B PATTERNS =====

        // Doji proxy (indecision - low momentum + low volatility)
        if (Math.abs(momentum) < 0.005 && atrPct < 0.02) {
            patterns.add(FeaturePatternResult("Doji", "B", "NEUTRAL", 45, "PATTERN"))
            android.util.Log.d("ALPHA7_CANDLE_DEBUG", "DETECTED: Doji")
        }

        // Inside Bar proxy (compression - low volatility)
        if (atrPct < 0.015 && Math.abs(momentum) < 0.01) {
            patterns.add(FeaturePatternResult("Inside Bar", "B", "NEUTRAL", 50, "PATTERN"))
            android.util.Log.d("ALPHA7_CANDLE_DEBUG", "DETECTED: Inside Bar")
        }

        val best = patterns.maxByOrNull { it.qualityScore }
        val result = best ?: FeaturePatternResult("NONE", "NONE", "NEUTRAL", 0, "NONE")
        android.util.Log.d("ALPHA7_CANDLE_DEBUG", "RESULT: ${result.patternName} score=${result.qualityScore}")
        return result
    }
}
