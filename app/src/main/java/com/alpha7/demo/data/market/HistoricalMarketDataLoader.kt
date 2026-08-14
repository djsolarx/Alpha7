package com.alpha7.demo.data.market

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

interface HistoricalMarketDataLoader {
    suspend fun loadCandles(symbolInternal: String, timeframe: Timeframe, startTime: Long, endTime: Long): List<Candle>
    suspend fun getServerTime(): Long?
}

class BinanceHistoricalMarketDataLoader(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) : HistoricalMarketDataLoader {

    override suspend fun loadCandles(
        symbolInternal: String, timeframe: Timeframe, startTime: Long, endTime: Long
    ): List<Candle> = withContext(Dispatchers.IO) {
        val exchangeSymbol = symbolInternal.replace("/", "")
        val out = ArrayList<Candle>()
        var cursor = startTime
        var running = true

        while (running && cursor <= endTime) {
            val url = "https://api.binance.com/api/v3/klines" +
                "?symbol=$exchangeSymbol&interval=${timeframe.binanceCode}" +
                "&startTime=$cursor&endTime=$endTime&limit=1000"
            val request = Request.Builder().url(url).build()
            val text = client.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
            if (text == null) {
                running = false
            } else {
                val arr = JsonParser.parseString(text).asJsonArray
                if (arr.size() == 0) {
                    running = false
                } else {
                    for (el in arr) {
                        val k = el.asJsonArray
                        val openTime = k[0].asLong
                        out.add(
                            Candle(
                                exchange = "BINANCE", symbol = symbolInternal, timeframe = timeframe,
                                openTime = openTime, closeTime = k[6].asLong,
                                open = k[1].asDouble, high = k[2].asDouble,
                                low = k[3].asDouble, close = k[4].asDouble,
                                volume = k[5].asDouble, quoteVolume = k[7].asDouble,
                                tradeCount = k[8].asLong,
                                firstTradeId = k[9].asLong, lastTradeId = k[10].asLong,
                                isClosed = true, source = CandleSource.EXCHANGE_REST
                            )
                        )
                    }
                    val lastOpen = out.last().openTime
                    if (arr.size() < 1000 || lastOpen + timeframe.durationMs > endTime) running = false
                    cursor = lastOpen + timeframe.durationMs
                }
            }
        }
        out
    }

    override suspend fun getServerTime(): Long? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.binance.com/api/v3/time").build()
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val body = resp.body?.string() ?: return@withContext null
            JsonParser.parseString(body).asJsonObject.get("serverTime")?.asLong
        }
    }
}
