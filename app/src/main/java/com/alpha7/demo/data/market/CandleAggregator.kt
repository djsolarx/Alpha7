package com.alpha7.demo.data.market

/**
 * Agregacja M1 -> wyzszy timeframe (DERIVED).
 * Grupa jest COMPLETE tylko gdy zawiera wszystkie oczekiwane swiece M1.
 * Niekompletna grupa => isClosed=false, quality=PARTIAL.
 */
object CandleAggregator {

    fun aggregate(closedM1: List<Candle>, target: Timeframe): List<Candle> {
        require(target.durationMs > Timeframe.M1.durationMs) { "target must be > M1" }
        val m1Step = Timeframe.M1.durationMs
        val perBucket = (target.durationMs / m1Step).toInt()

        val byBucket = LinkedHashMap<Long, MutableList<Candle>>()
        for (c in closedM1) {
            if (!c.isClosed) continue
            byBucket.getOrPut(target.bucketStart(c.openTime)) { mutableListOf() }.add(c)
        }

        val out = ArrayList<Candle>(byBucket.size)
        for ((bucket, list) in byBucket) {
            if (list.isEmpty()) continue
            val present = list.map { it.openTime }.toHashSet()
            var complete = true
            var t = bucket
            repeat(perBucket) {
                if (!present.contains(t)) complete = false
                t += m1Step
            }
            val first = list.minBy { it.openTime }
            val last = list.maxBy { it.openTime }
            out.add(
                Candle(
                    exchange = first.exchange, symbol = first.symbol, timeframe = target,
                    openTime = bucket, closeTime = target.bucketEnd(bucket),
                    open = first.open,
                    high = list.maxOf { it.high },
                    low = list.minOf { it.low },
                    close = last.close,
                    volume = list.sumOf { it.volume },
                    quoteVolume = list.sumOf { it.quoteVolume ?: 0.0 },
                    tradeCount = list.sumOf { it.tradeCount ?: 0L },
                    firstTradeId = first.firstTradeId, lastTradeId = last.lastTradeId,
                    isClosed = complete,
                    source = CandleSource.DERIVED,
                    quality = if (complete) CandleQuality.VALID else CandleQuality.PARTIAL
                )
            )
        }
        return out.sortedBy { it.openTime }
    }
}
