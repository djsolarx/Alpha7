package com.alpha7.demo.engine.execution

import java.util.UUID
import kotlin.math.min

enum class SimOrderStatus { CREATED, SUBMITTED, ACKNOWLEDGED, PARTIALLY_FILLED, FILLED, EXPIRED, CANCELLED, REJECTED, FAILED, RECOVERED }

data class OrderEvent(val timestamp: Long, val status: SimOrderStatus, val fillNotional: Double, val fillPrice: Double, val fee: Double, val message: String)

data class SimVirtualOrder(
    val orderId: String, val clientOrderId: String, val symbol: String, val venue: String,
    val side: String, val executionStyle: String, val requestedNotional: Double,
    val requestedPrice: Double, val routeScore: Int, val estimatedCostBps: Double, val createdAt: Long,
    var status: SimOrderStatus = SimOrderStatus.CREATED,
    var acknowledgedAt: Long? = null, var firstFillAt: Long? = null, var terminalAt: Long? = null,
    var filledNotional: Double = 0.0, var fees: Double = 0.0,
    var averageFillPrice: Double = 0.0, var repriceCount: Int = 0,
    val events: MutableList<OrderEvent> = mutableListOf()
) { val remaining get() = requestedNotional - filledNotional }

class OrderStateMachineExecutionSimulator {
    companion object {
        const val REPRICE_AFTER_MS = 450L
        const val MAX_REPRICES = 1
        const val ORDER_LIFETIME_MS = 2500L
    }
    private val terminalSet = setOf(SimOrderStatus.FILLED, SimOrderStatus.EXPIRED, SimOrderStatus.CANCELLED, SimOrderStatus.REJECTED, SimOrderStatus.FAILED, SimOrderStatus.RECOVERED)
    private val active = mutableListOf<SimVirtualOrder>()
    val activeOrders: List<SimVirtualOrder> get() = active.toList()

    fun createOrder(symbol: String, venue: String, side: String, style: String, notional: Double, price: Double, routeScore: Int, estCostBps: Double, now: Long): SimVirtualOrder? {
        if (active.any { it.symbol == symbol && it.status !in terminalSet }) return null
        val o = SimVirtualOrder("ORD-" + UUID.randomUUID().toString().take(8), "A7-" + UUID.randomUUID().toString().take(8),
            symbol, venue, side, style, notional, price, routeScore, estCostBps, now)
        o.events.add(OrderEvent(now, SimOrderStatus.CREATED, 0.0, price, 0.0, "created"))
        active.add(o)
        return o
    }

    fun tick(now: Long, priceFor: (String) -> Double?, timingScore: Int, fillQuality: Double) {
        for (o in active.toList()) {
            if (o.status in terminalSet) continue
            val px = priceFor(o.symbol) ?: continue
            when (o.status) {
                SimOrderStatus.CREATED -> { o.status = SimOrderStatus.SUBMITTED; o.events.add(OrderEvent(now, SimOrderStatus.SUBMITTED, 0.0, px, 0.0, "submitted")) }
                SimOrderStatus.SUBMITTED -> { o.status = SimOrderStatus.ACKNOWLEDGED; o.acknowledgedAt = now; o.events.add(OrderEvent(now, SimOrderStatus.ACKNOWLEDGED, 0.0, px, 0.0, "ack")) }
                SimOrderStatus.ACKNOWLEDGED, SimOrderStatus.PARTIALLY_FILLED -> {
                    if (now - o.createdAt > ORDER_LIFETIME_MS) { terminal(o, SimOrderStatus.EXPIRED, now, px, "expired"); continue }
                    val age = now - (o.acknowledgedAt ?: now)
                    val fillProb = ((o.routeScore / 100.0) * 0.6 + (timingScore / 100.0) * 0.25 + fillQuality * 0.15).coerceIn(0.05, 0.98)
                    if (Math.random() < fillProb) {
                        val fraction = if (Math.random() < 0.35) 0.4 + Math.random() * 0.4 else 1.0
                        applyFill(o, min(o.remaining, o.remaining * fraction), px, now)
                    } else if (age > REPRICE_AFTER_MS && o.repriceCount < MAX_REPRICES) {
                        o.repriceCount++
                        o.events.add(OrderEvent(now, o.status, 0.0, px, 0.0, "repriced"))
                    }
                }
                else -> {}
            }
        }
        active.removeAll { it.status in terminalSet && (now - (it.terminalAt ?: now) > 60_000) }
    }

    private fun applyFill(o: SimVirtualOrder, notional: Double, px: Double, now: Long) {
        val fee = notional * (o.estimatedCostBps / 10000.0)
        val prevCost = o.averageFillPrice * o.filledNotional
        o.filledNotional += notional
        o.fees += fee
        o.averageFillPrice = (prevCost + px * notional) / o.filledNotional
        if (o.firstFillAt == null) o.firstFillAt = now
        o.status = if (o.remaining <= 1e-9) SimOrderStatus.FILLED else SimOrderStatus.PARTIALLY_FILLED
        o.events.add(OrderEvent(now, o.status, notional, px, fee, if (o.status == SimOrderStatus.FILLED) "filled" else "partial"))
        if (o.status == SimOrderStatus.FILLED) terminal(o, SimOrderStatus.FILLED, now, px, "terminal")
    }

    private fun terminal(o: SimVirtualOrder, s: SimOrderStatus, now: Long, px: Double, msg: String) {
        o.status = s; o.terminalAt = now
        o.events.add(OrderEvent(now, s, 0.0, px, 0.0, msg))
    }

    fun recoverInterrupted(now: Long): List<SimVirtualOrder> {
        val interrupted = active.filter { it.status !in terminalSet }
        interrupted.forEach { terminal(it, SimOrderStatus.RECOVERED, now, 0.0, "process recovery") }
        return interrupted
    }

    fun drainTerminal(): List<SimVirtualOrder> {
        val t = active.filter { it.status in terminalSet }
        active.removeAll { it.status in terminalSet }
        return t
    }
}
