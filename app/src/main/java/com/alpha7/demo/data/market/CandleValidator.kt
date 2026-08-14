package com.alpha7.demo.data.market

data class HistoryQuality(
    val totalBars: Int,
    val validBars: Int,
    val missingBars: Int,
    val duplicateBars: Int,
    val outOfOrderBars: Int,
    val completenessPct: Double
)

data class HistoryReport(
    val quality: HistoryQuality,
    val cleaned: List<Candle>,
    val gapOpenTimes: List<Long>,
    val issues: List<String>
)

object CandleValidator {

    fun isValidOhlc(c: Candle): Boolean =
        c.open > 0.0 && c.close > 0.0 &&
        c.high >= c.low && c.high >= c.open && c.high >= c.close &&
        c.low <= c.open && c.low <= c.close &&
        c.volume >= 0.0 && c.closeTime >= c.openTime

    /**
     * Sort -> dedup -> walidacja OHLC -> detekcja gapow -> completeness.
     * NIGDY nie uzupelniamy gapow sztucznymi swiecami.
     */
    fun analyze(raw: List<Candle>, timeframe: Timeframe): HistoryReport {
        val issues = mutableListOf<String>()

        var outOfOrder = 0
        for (i in 1 until raw.size) if (raw[i].openTime < raw[i - 1].openTime) outOfOrder++

        val sorted = raw.sortedBy { it.openTime }
        val seen = HashSet<Long>()
        var duplicates = 0
        val deduped = ArrayList<Candle>(sorted.size)
        for (c in sorted) {
            if (!seen.add(c.openTime)) duplicates++ else deduped.add(c)
        }

        val valid = deduped.filter { isValidOhlc(it) }
        val invalid = deduped.size - valid.size
        if (invalid > 0) issues.add("INVALID_OHLC=$invalid")

        val gaps = mutableListOf<Long>()
        if (valid.size >= 2) {
            val present = valid.map { it.openTime }.toHashSet()
            var t = valid.first().openTime
            val last = valid.last().openTime
            while (t <= last) {
                if (!present.contains(t)) gaps.add(t)
                t += timeframe.durationMs
            }
        }

        val expectedBars = if (valid.size >= 2)
            ((valid.last().openTime - valid.first().openTime) / timeframe.durationMs + 1).toInt()
        else valid.size
        val completeness = if (expectedBars > 0) valid.size.toDouble() / expectedBars * 100.0 else 100.0

        return HistoryReport(
            quality = HistoryQuality(raw.size, valid.size, gaps.size, duplicates, outOfOrder, completeness),
            cleaned = valid,
            gapOpenTimes = gaps,
            issues = issues
        )
    }
}
