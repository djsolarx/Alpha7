package com.alpha7.demo.data.exchange

import com.google.gson.annotations.SerializedName

// ===== MODELE JSON Z BINANCE =====

data class BinanceTrade(
    @SerializedName("e") val eventType: String,
    @SerializedName("E") val eventTime: Long,
    @SerializedName("s") val symbol: String,
    @SerializedName("t") val tradeId: Long,
    @SerializedName("p") val price: String,
    @SerializedName("q") val quantity: String,
    @SerializedName("b") val buyerOrderId: Long,
    @SerializedName("a") val sellerOrderId: Long,
    @SerializedName("T") val tradeTime: Long,
    @SerializedName("m") val isBuyerMaker: Boolean,
    @SerializedName("M") val ignore: Boolean
) {
    val priceValue: Double get() = price.toDoubleOrNull() ?: 0.0
    val quantityValue: Double get() = quantity.toDoubleOrNull() ?: 0.0
    val isAggressiveBuy: Boolean get() = !isBuyerMaker
}

data class BinanceDepthUpdate(
    @SerializedName("e") val eventType: String,
    @SerializedName("E") val eventTime: Long,
    @SerializedName("s") val symbol: String,
    @SerializedName("U") val firstUpdateId: Long,
    @SerializedName("u") val finalUpdateId: Long,
    @SerializedName("b") val bids: List<List<String>>,
    @SerializedName("a") val asks: List<List<String>>
)

data class BinanceKline(
    @SerializedName("e") val eventType: String,
    @SerializedName("E") val eventTime: Long,
    @SerializedName("s") val symbol: String,
    @SerializedName("k") val klineData: BinanceKlineData
)

data class BinanceKlineData(
    @SerializedName("t") val openTime: Long,
    @SerializedName("T") val closeTime: Long,
    @SerializedName("s") val symbol: String,
    @SerializedName("i") val interval: String,
    @SerializedName("f") val firstTradeId: Long,
    @SerializedName("L") val lastTradeId: Long,
    @SerializedName("o") val open: String,
    @SerializedName("c") val close: String,
    @SerializedName("h") val high: String,
    @SerializedName("l") val low: String,
    @SerializedName("v") val volume: String,
    @SerializedName("n") val tradeCount: Long,
    @SerializedName("x") val isClosed: Boolean,
    @SerializedName("q") val quoteVolume: String,
    @SerializedName("V") val takerBuyVolume: String,
    @SerializedName("Q") val takerBuyQuoteVolume: String,
    @SerializedName("B") val ignore: String
) {
    val openValue: Double get() = open.toDoubleOrNull() ?: 0.0
    val closeValue: Double get() = close.toDoubleOrNull() ?: 0.0
    val highValue: Double get() = high.toDoubleOrNull() ?: 0.0
    val lowValue: Double get() = low.toDoubleOrNull() ?: 0.0
    val volumeValue: Double get() = volume.toDoubleOrNull() ?: 0.0
    val takerBuyVolumeValue: Double get() = takerBuyVolume.toDoubleOrNull() ?: 0.0
}

data class BinanceTicker(
    @SerializedName("e") val eventType: String,
    @SerializedName("E") val eventTime: Long,
    @SerializedName("s") val symbol: String,
    @SerializedName("p") val priceChange: String,
    @SerializedName("P") val priceChangePercent: String,
    @SerializedName("c") val lastPrice: String,
    @SerializedName("o") val openPrice: String,
    @SerializedName("h") val highPrice: String,
    @SerializedName("l") val lowPrice: String,
    @SerializedName("v") val volume: String,
    @SerializedName("q") val quoteVolume: String,
    @SerializedName("O") val openTime: Long,
    @SerializedName("C") val closeTime: Long,
    @SerializedName("F") val firstTradeId: Long,
    @SerializedName("L") val lastTradeId: Long,
    @SerializedName("n") val tradeCount: Long
)

data class BinancePartialBookDepth(
    @SerializedName("lastUpdateId") val lastUpdateId: Long,
    @SerializedName("bids") val bids: List<List<String>>,
    @SerializedName("asks") val asks: List<List<String>>
)

// ===== WEWNĘTRZNE MODELE ALPHA7 =====

data class OrderBookLevel(
    val price: Double,
    val quantity: Double
)

data class OrderBookState(
    val symbol: String,
    val bids: List<OrderBookLevel>,
    val asks: List<OrderBookLevel>,
    val lastUpdateId: Long,
    val timestamp: Long,
    val receiveTimestamp: Long = System.currentTimeMillis()
) {
    val bestBid: OrderBookLevel? get() = bids.firstOrNull()
    val bestAsk: OrderBookLevel? get() = asks.firstOrNull()
    val midPrice: Double get() = ((bestBid?.price ?: 0.0) + (bestAsk?.price ?: 0.0)) / 2.0
    val spread: Double get() = (bestAsk?.price ?: 0.0) - (bestBid?.price ?: 0.0)
    val spreadPercent: Double get() = if (midPrice > 0) (spread / midPrice) * 100 else 0.0

    val bidVolumeL1: Double get() = bestBid?.quantity ?: 0.0
    val askVolumeL1: Double get() = bestAsk?.quantity ?: 0.0
    val bidVolumeL5: Double get() = bids.take(5).sumOf { it.quantity }
    val askVolumeL5: Double get() = asks.take(5).sumOf { it.quantity }
    val bidVolumeL10: Double get() = bids.take(10).sumOf { it.quantity }
    val askVolumeL10: Double get() = asks.take(10).sumOf { it.quantity }

    val obiL1: Double get() {
        val total = bidVolumeL1 + askVolumeL1
        return if (total > 0) (bidVolumeL1 - askVolumeL1) / total else 0.0
    }
    val obiL5: Double get() {
        val total = bidVolumeL5 + askVolumeL5
        return if (total > 0) (bidVolumeL5 - askVolumeL5) / total else 0.0
    }
    val obiL10: Double get() {
        val total = bidVolumeL10 + askVolumeL10
        return if (total > 0) (bidVolumeL10 - askVolumeL10) / total else 0.0
    }
}

data class TradeEvent(
    val symbol: String,
    val tradeId: Long,
    val price: Double,
    val quantity: Double,
    val isAggressiveBuy: Boolean,
    val tradeTime: Long,
    val receiveTimestamp: Long = System.currentTimeMillis()
)

data class KlineState(
    val symbol: String,
    val interval: String,
    val openTime: Long,
    val closeTime: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val tradeCount: Long,
    val isClosed: Boolean,
    val takerBuyVolume: Double,
    val receiveTimestamp: Long = System.currentTimeMillis()
)

data class MarketDataEvent(
    val symbol: String,
    val price: Double,
    val bid: Double,
    val ask: Double,
    val mid: Double,
    val spread: Double,
    val spreadPercent: Double,
    val volume24h: Double,
    val timestamp: Long,
    val receiveTimestamp: Long = System.currentTimeMillis()
)

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR
}

data class DataFeedStatus(
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val messagesReceived: Long = 0,
    val messagesProcessed: Long = 0,
    val messagesDropped: Long = 0,
    val sequenceGaps: Long = 0,
    val lastMessageTimestamp: Long = 0,
    val averageLatencyMs: Double = 0.0,
    val p95LatencyMs: Double = 0.0,
    val uptime: Long = 0,
    val symbolsTracked: Int = 0
)
