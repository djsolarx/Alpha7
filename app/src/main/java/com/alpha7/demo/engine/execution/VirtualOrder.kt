package com.alpha7.demo.engine.execution

enum class OrderStatus {
    CREATED, SUBMITTED, ACKNOWLEDGED, PARTIALLY_FILLED, FILLED,
    EXPIRED, CANCELLED, REJECTED, FAILED, RECOVERED
}

data class VirtualOrder(
    val orderId: String = "",
    val clientOrderId: String = "",
    val symbol: String = "",
    val exchange: String = "",
    val venue: String = "",
    val name: String = "",
    val nativeSymbol: String = "",
    val side: String = "",
    val executionStyle: String = "",
    val style: String = "",
    val requestedNotional: Double = 0.0,
    val requestedPrice: Double = 0.0,
    val routeScore: Int = 0,
    val timingScore: Int = 0,
    val estimatedCost: Double = 0.0,
    val estimatedCostBps: Double = 0.0,
    val createdAt: Long = 0L,
    val acknowledgedAt: Long? = null,
    val firstFillAt: Long? = null,
    val terminalAt: Long? = null,
    val filledNotional: Double = 0.0,
    val averageFillPrice: Double = 0.0,
    val totalFees: Double = 0.0,
    val fees: Double = 0.0,
    val repriceCount: Int = 0,
    val status: OrderStatus = OrderStatus.CREATED
)
