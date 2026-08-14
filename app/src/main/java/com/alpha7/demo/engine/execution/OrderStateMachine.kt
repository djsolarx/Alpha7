package com.alpha7.demo.engine.execution

// FAZA 4 - Order State Machine (wirtualna egzekucja)
// CREATED -> SUBMITTED -> ACKNOWLEDGED -> PARTIALLY_FILLED -> FILLED
// alternatywnie: EXPIRED / CANCELLED / REJECTED / FAILED / RECOVERED

enum class ExecutionOrderStatus {
    CREATED, SUBMITTED, ACKNOWLEDGED, PARTIALLY_FILLED, FILLED,
    EXPIRED, CANCELLED, REJECTED, FAILED, RECOVERED
}

data class ExecutionVirtualOrder(
    val orderId: String,
    val clientOrderId: String,
    val symbol: String,
    val exchange: String,
    val side: String,               // BUY / SELL
    val style: String,              // MARKETABLE_LIMIT / LIMIT / MARKET
    val requestedNotional: Double,
    val requestedPrice: Double,
    val routeScore: Int,
    val timingScore: Int,
    val estimatedCostBps: Double,
    val createdAt: Long,
    var status: ExecutionOrderStatus = ExecutionOrderStatus.CREATED,
    var acknowledgedAt: Long? = null,
    var firstFillAt: Long? = null,
    var terminalAt: Long? = null,
    var filledNotional: Double = 0.0,
    var averageFillPrice: Double = 0.0,
    var totalFees: Double = 0.0,
    var repriceCount: Int = 0
) {
    val remaining: Double get() = requestedNotional - filledNotional
    val isTerminal: Boolean get() = status in setOf(
        ExecutionOrderStatus.FILLED, ExecutionOrderStatus.EXPIRED, ExecutionOrderStatus.CANCELLED,
        ExecutionOrderStatus.REJECTED, ExecutionOrderStatus.FAILED, ExecutionOrderStatus.RECOVERED
    )
}

data class FillEvent(
    val order: ExecutionVirtualOrder,
    val fillNotional: Double,
    val fillPrice: Double,
    val fee: Double,
    val timestamp: Long
)

class OrderExecutionSimulator(
    private val feeBps: Double = 10.0,          // taker fee / strona (model)
    private val repriceAfterMs: Long = 450,
    private val maxReprices: Int = 1,
    private val orderLifetimeMs: Long = 2500
) {
    private val orders = mutableListOf<ExecutionVirtualOrder>()
    private var seq = 0

    fun createOrder(
        symbol: String, exchange: String, side: String, style: String,
        notional: Double, price: Double, routeScore: Int, timingScore: Int,
        estimatedCostBps: Double, now: Long
    ): ExecutionVirtualOrder {
        seq++
        val o = ExecutionVirtualOrder(
            orderId = "A7-${seq.toString().padStart(6, '0')}",
            clientOrderId = "A7C-$seq",
            symbol = symbol, exchange = exchange, side = side, style = style,
            requestedNotional = notional, requestedPrice = price,
            routeScore = routeScore, timingScore = timingScore,
            estimatedCostBps = estimatedCostBps, createdAt = now
        )
        orders.add(o)
        return o
    }

    /** Jeden tick symulacji wykonania. Zwraca fill events do zaksiegowania. */
    fun tick(now: Long, priceFor: (String) -> Double?, fillQuality: (ExecutionVirtualOrder) -> Double): List<FillEvent> {
        val fills = mutableListOf<FillEvent>()
        for (o in orders) {
            if (o.isTerminal) continue
            val px = priceFor(o.symbol) ?: continue
            when (o.status) {
                ExecutionOrderStatus.CREATED -> o.status = ExecutionOrderStatus.SUBMITTED
                ExecutionOrderStatus.SUBMITTED -> { o.status = ExecutionOrderStatus.ACKNOWLEDGED; o.acknowledgedAt = now }
                ExecutionOrderStatus.ACKNOWLEDGED, ExecutionOrderStatus.PARTIALLY_FILLED -> {
                    if (now - o.createdAt > orderLifetimeMs) { o.status = ExecutionOrderStatus.EXPIRED; o.terminalAt = now; continue }
                    if (o.filledNotional == 0.0 && o.acknowledgedAt != null && now - o.acknowledgedAt!! > repriceAfterMs && o.repriceCount < maxReprices) {
                        o.repriceCount++; continue
                    }
                    val q = fillQuality(o).coerceIn(0.0, 1.0)
                    if (kotlin.random.Random.nextDouble() < q) {
                        val full = kotlin.random.Random.nextDouble() > 0.25
                        val fillNotional = if (full) o.remaining else o.remaining * kotlin.random.Random.nextDouble(0.3, 0.7)
                        val slip = (kotlin.random.Random.nextDouble(-0.5, 0.5)) * 0.0001 * px
                        val fillPrice = px + slip
                        val fee = fillNotional * feeBps / 10000.0
                        val prevCost = o.averageFillPrice * o.filledNotional
                        o.filledNotional += fillNotional
                        o.averageFillPrice = (prevCost + fillPrice * fillNotional) / o.filledNotional
                        o.totalFees += fee
                        if (o.firstFillAt == null) o.firstFillAt = now
                        o.status = if (o.remaining <= 1e-9) ExecutionOrderStatus.FILLED else ExecutionOrderStatus.PARTIALLY_FILLED
                        if (o.status == ExecutionOrderStatus.FILLED) o.terminalAt = now
                        fills.add(FillEvent(o, fillNotional, fillPrice, fee, now))
                    }
                }
                else -> {}
            }
        }
        return fills
    }

    fun activeOrders(): List<ExecutionVirtualOrder> = orders.filter { !it.isTerminal }
    fun duplicateActive(symbol: String): Boolean = orders.any { !it.isTerminal && it.symbol == symbol }
    fun recoverAll(now: Long) { orders.filter { !it.isTerminal }.forEach { it.status = ExecutionOrderStatus.RECOVERED; it.terminalAt = now } }
    fun purgeTerminal() { orders.removeAll { it.isTerminal } }
}
