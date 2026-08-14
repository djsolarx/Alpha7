package com.alpha7.demo.data.market

enum class Timeframe(val durationMs: Long, val binanceCode: String) {
    S1(1_000L, "1s"),
    S5(5_000L, "5s"),
    S15(15_000L, "15s"),
    S30(30_000L, "30s"),
    M1(60_000L, "1m"),
    M3(180_000L, "3m"),
    M5(300_000L, "5m"),
    M15(900_000L, "15m"),
    M30(1_800_000L, "30m"),
    H1(3_600_000L, "1h"),
    H4(14_400_000L, "4h"),
    D1(86_400_000L, "1d");

    fun bucketStart(eventTimeMs: Long): Long = (eventTimeMs / durationMs) * durationMs
    fun bucketEnd(openTimeMs: Long): Long = openTimeMs + durationMs - 1
}
