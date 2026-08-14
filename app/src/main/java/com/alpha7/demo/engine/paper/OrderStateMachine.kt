package com.alpha7.demo.engine.paper

enum class PaperSide { BUY, SELL }

enum class PaperOrderStatus {
    CREATED, SUBMITTED, ACKNOWLEDGED, PARTIALLY_FILLED, FILLED,
    EXPIRED, CANCELLED, REJECTED, FAILED, RECOVERED
}

data class VirtualOrder(
    val orderId: String,
    val clientOrderId: String,
    val symbol: String,
    val venue: String,
    val side: PaperSide,
    val executionStyle: String,
    val requestedNotional: Double,
    val requestedPrice: Double,
    val routeScore: Int,
    val timingScore: Int,
    val estimatedCostBps: Double,
    val createdAt: Long,
    var status: PaperOrderStatus = PaperOrderStatus.CREATED,
    var acknowledgedAt: Long? = null,
    var firstFillAt: Long? = null,
    var terminalAt: Long? = null,
    var filledNotional: Double = 0.0,
    var avgFillPrice: Double = 0.0,
    var totalFees: Double = 0.0,
    var repriceCount: Int = 0
) {
    val remaining: Double get() = requestedNotional - filledNotional
}

/**
 * FAZA 4 - wirtualna maszyna stanow zlecen.
 * CREATED -> SUBMITTED -> ACKNOWLEDGED -> PARTIALLY_FILLED -> FILLED
 * alternatywnie: EXPIRED / CANCELLED / REJECTED.
 */
class OrderStateMachine(
    private val repriceAfterMs: Long = 450,
    private val maxReprices: Int = 1,
    private val maxLifetimeMs: Long = 2500
) {
    private val orders = mutableListOf<VirtualOrder>()
    private var seq = 0
    private fun terminal() = setOf(PaperOrderStatus.FILLED, PaperOrderStatus.EXPIRED, PaperOrderStatus.CANCELLED, PaperOrderStatus.REJECTED)
    val activeOrders: List<VirtualOrder> get() = orders.filter { it.status !in terminal() }
    fun hasActiveOrder(symbol: String) = activeOrders.any { it.symbol == symbol }

    fun createOrder(symbol: String, side: PaperSide, notional: Double, routeScore: Double, timingScore: Double, estCostBps: Double): VirtualOrder {
        seq++
        val o = VirtualOrder(
            orderId = "A7-${seq.toString(16).uppercase()}",
            clientOrderId = "A7C-${seq.toString(16).uppercase()}",
            symbol = symbol,
            venue = "PAPER",
            side = side,
            executionStyle = "ALGO",
            requestedNotional = notional,
            requestedPrice = 0.0,
            routeScore = routeScore.toInt(),
            timingScore = timingScore.toInt(),
            estimatedCostBps = estCostBps,
            createdAt = System.currentTimeMillis()
        )
        orders.add(o)
        return o
    }

    /** Zwraca fille: Triple(order, fillNotional, fee). */
    fun tick(now: Long, priceFor: (String) -> Double, depthFor: (String) -> Double): List<Triple<VirtualOrder, Double, Double>> {
        val fills = mutableListOf<Triple<VirtualOrder, Double, Double>>()
        for (o in orders.toList()) {
            if (o.status in terminal()) continue
            val px = priceFor(o.symbol)
            when (o.status) {
                PaperOrderStatus.CREATED -> o.status = PaperOrderStatus.SUBMITTED
                PaperOrderStatus.SUBMITTED -> { o.status = PaperOrderStatus.ACKNOWLEDGED; o.acknowledgedAt = now }
                PaperOrderStatus.ACKNOWLEDGED, PaperOrderStatus.PARTIALLY_FILLED -> {
                    if (now - o.createdAt > maxLifetimeMs) { o.status = PaperOrderStatus.EXPIRED; o.terminalAt = now; continue }
                    if (o.status == PaperOrderStatus.ACKNOWLEDGED && o.filledNotional == 0.0 && o.acknowledgedAt != null && now - o.acknowledgedAt!! > repriceAfterMs && o.repriceCount < maxReprices) { o.repriceCount++; continue }
                    val depth = depthFor(o.symbol)
                    val fillProb = ((o.routeScore.toDouble() + o.timingScore.toDouble()) / 200.0 * 0.5 + 0.4 + minOf(1.0, depth / 10000.0) * 0.1).coerceIn(0.0, 0.95)
                    if (Math.random() < fillProb) {
                        val remaining = o.remaining
                        val full = Math.random() > 0.3
                        val fill = if (full) remaining else remaining * (0.3 + Math.random() * 0.5)
                        val fee = fill * (o.estimatedCostBps / 10000.0)
                        o.avgFillPrice = if (o.filledNotional > 0) ((o.avgFillPrice * o.filledNotional + px * fill) / (o.filledNotional + fill)) else px
                        o.filledNotional += fill
                        o.totalFees += fee
                        if (o.firstFillAt == null) o.firstFillAt = now
                        o.status = if (o.filledNotional >= o.requestedNotional - 1e-9) PaperOrderStatus.FILLED else PaperOrderStatus.PARTIALLY_FILLED
                        if (o.status == PaperOrderStatus.FILLED) o.terminalAt = now
                        fills.add(Triple(o, fill, fee))
                    }
                }
                else -> {}
            }
        }
        orders.removeAll { it.status in terminal() && now - (it.terminalAt ?: 0L) > 5000 }
        return fills
    }
}
