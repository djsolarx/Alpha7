package com.alpha7.demo.engine.paper

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class PaperTradingPerformanceDatabase(context: Context) {
    private val helper = object : SQLiteOpenHelper(context.applicationContext, "alpha7_paper_performance.db", null, 3) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS sessions(session_id TEXT PRIMARY KEY, started_at INTEGER, ended_at INTEGER, status TEXT, starting_equity REAL, ending_equity REAL, session_pnl REAL, session_roi REAL, peak_equity REAL, max_drawdown REAL, ticks INTEGER DEFAULT 0, markets_scanned INTEGER DEFAULT 0, opportunities INTEGER DEFAULT 0, orders_created INTEGER DEFAULT 0, orders_filled INTEGER DEFAULT 0, partial_fills INTEGER DEFAULT 0, completed_trades INTEGER DEFAULT 0, winning_trades INTEGER DEFAULT 0, losing_trades INTEGER DEFAULT 0, total_fees REAL DEFAULT 0, error_count INTEGER DEFAULT 0)")
            db.execSQL("CREATE TABLE IF NOT EXISTS session_ticks(session_id TEXT, ts INTEGER, equity REAL, cash REAL, invested REAL, realized REAL, unrealized REAL, fees REAL, drawdown REAL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS orders(order_id TEXT PRIMARY KEY, client_order_id TEXT, session_id TEXT, symbol TEXT, exchange TEXT, side TEXT, style TEXT, requested_notional REAL, requested_price REAL, estimated_cost_bps REAL, route_score INTEGER, timing_score INTEGER, status TEXT, created_at INTEGER, acknowledged_at INTEGER, first_fill_at INTEGER, terminal_at INTEGER, filled_notional REAL, average_fill_price REAL, fees REAL, reprice_count INTEGER)")
            db.execSQL("CREATE TABLE IF NOT EXISTS order_events(ts INTEGER, order_id TEXT, status TEXT, symbol TEXT, fill_notional REAL, fill_price REAL, fee REAL, message TEXT)")
            db.execSQL("CREATE TABLE IF NOT EXISTS closed_trades(trade_id INTEGER PRIMARY KEY AUTOINCREMENT, session_id TEXT, symbol TEXT, entry_price REAL, exit_price REAL, quantity REAL, invested_amount REAL, exit_value REAL, entry_fee REAL, exit_fee REAL, net_pnl REAL, holding_ms INTEGER, exit_reason TEXT, entry_alpha_score INTEGER, entry_ev_bps REAL, closed_at INTEGER)")
            db.execSQL("CREATE TABLE IF NOT EXISTS positions(session_id TEXT, symbol TEXT, entry_price REAL, quantity REAL, invested_amount REAL, entry_fee REAL, peak_price REAL, current_price REAL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS account_state(session_id TEXT PRIMARY KEY, initial_capital REAL, cash REAL, reserved REAL, invested REAL, realized REAL, unrealized REAL, fees REAL, equity REAL, peak_equity REAL, drawdown REAL, roi REAL, deposits REAL, withdrawals REAL)")
            db.execSQL("CREATE TABLE IF NOT EXISTS session_errors(ts INTEGER, session_id TEXT, message TEXT)")
            db.execSQL("CREATE TABLE IF NOT EXISTS experiment_runs(run_id TEXT PRIMARY KEY, name TEXT, status TEXT, started_at INTEGER, ended_at INTEGER, note TEXT)")
            db.execSQL("CREATE TABLE IF NOT EXISTS experiment_arms(arm_id TEXT PRIMARY KEY, run_id TEXT, name TEXT, min_score INTEGER, min_ev_bps REAL, min_timing INTEGER, max_cost_bps REAL, observations INTEGER DEFAULT 0, accepted INTEGER DEFAULT 0, outcomes INTEGER DEFAULT 0, wins INTEGER DEFAULT 0, net_pnl REAL DEFAULT 0)")
            db.execSQL("CREATE TABLE IF NOT EXISTS experiment_observations(obs_id INTEGER PRIMARY KEY AUTOINCREMENT, run_id TEXT, arm_id TEXT, tick INTEGER, ts INTEGER, symbol TEXT, opportunity_score INTEGER, net_ev_bps REAL, probability REAL, timing_score INTEGER, cost_bps REAL, route_score INTEGER, gate_status TEXT, accepted INTEGER, reason TEXT, outcome_pnl REAL, outcome_holding_ms INTEGER, outcome_trade_id INTEGER, outcome_ts INTEGER)")
        }
        override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {
            listOf("sessions","session_ticks","orders","order_events","closed_trades","positions","account_state","session_errors","experiment_runs","experiment_arms","experiment_observations").forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
            onCreate(db)
        }
    }

    private fun cv(vararg pairs: Pair<String, Any?>): ContentValues {
        val v = ContentValues()
        pairs.forEach { (k, v2) ->
            when (v2) { null -> v.putNull(k); is Int -> v.put(k, v2); is Long -> v.put(k, v2); is Double -> v.put(k, v2); else -> v.put(k, v2.toString()) }
        }
        return v
    }

    fun insertSession(id: String, startedAt: Long, startingEquity: Double) = helper.writableDatabase.insertWithOnConflict("sessions", null, cv("session_id" to id, "started_at" to startedAt, "status" to "RUNNING", "starting_equity" to startingEquity), SQLiteDatabase.CONFLICT_REPLACE)
    fun insertTick(sessionId: String, ts: Long, equity: Double, cash: Double, invested: Double, realized: Double, unrealized: Double, fees: Double, dd: Double) = helper.writableDatabase.insert("session_ticks", null, cv("session_id" to sessionId, "ts" to ts, "equity" to equity, "cash" to cash, "invested" to invested, "realized" to realized, "unrealized" to unrealized, "fees" to fees, "drawdown" to dd))
    fun insertOrder(sessionId: String, o: com.alpha7.demo.engine.execution.VirtualOrder) = helper.writableDatabase.insertWithOnConflict("orders", null, cv("order_id" to o.orderId, "client_order_id" to o.clientOrderId, "session_id" to sessionId, "symbol" to o.symbol, "exchange" to o.venue, "side" to o.side, "style" to o.executionStyle, "requested_notional" to o.requestedNotional, "requested_price" to o.requestedPrice, "estimated_cost_bps" to o.estimatedCostBps, "route_score" to o.routeScore, "status" to o.status.name, "created_at" to o.createdAt, "acknowledged_at" to o.acknowledgedAt, "first_fill_at" to o.firstFillAt, "terminal_at" to o.terminalAt, "filled_notional" to o.filledNotional, "average_fill_price" to o.averageFillPrice, "fees" to o.fees, "reprice_count" to o.repriceCount), SQLiteDatabase.CONFLICT_REPLACE)
    fun insertOrderEvent(orderId: String, e: com.alpha7.demo.engine.execution.OrderEvent) = helper.writableDatabase.insert("order_events", null, cv("ts" to e.timestamp, "order_id" to orderId, "status" to e.status.name, "fill_notional" to e.fillNotional, "fill_price" to e.fillPrice, "fee" to e.fee, "message" to e.message))
    fun insertClosedTrade(sessionId: String, t: LedgerClosedTrade, alphaScore: Int, evBps: Double) = helper.writableDatabase.insert("closed_trades", null, cv("session_id" to sessionId, "symbol" to t.symbol, "entry_price" to t.entryPrice, "exit_price" to t.exitPrice, "quantity" to t.quantity, "invested_amount" to t.investedAmount, "exit_value" to t.exitValue, "entry_fee" to t.entryFeePortion, "exit_fee" to t.exitFee, "net_pnl" to t.netPnl, "holding_ms" to t.holdingMs, "exit_reason" to t.exitReason, "entry_alpha_score" to alphaScore, "entry_ev_bps" to evBps, "closed_at" to t.closedAt))
    fun upsertAccountState(sessionId: String, a: PaperAccount, unrealized: Double, peak: Double, dd: Double, roi: Double) = helper.writableDatabase.insertWithOnConflict("account_state", null, cv("session_id" to sessionId, "initial_capital" to a.initialCapital, "cash" to a.cash, "reserved" to a.reserved, "invested" to a.invested, "realized" to a.realizedPnl, "unrealized" to unrealized, "fees" to a.fees, "equity" to a.equity, "peak_equity" to peak, "drawdown" to dd, "roi" to roi, "deposits" to a.deposits, "withdrawals" to a.withdrawals), SQLiteDatabase.CONFLICT_REPLACE)
    fun insertError(sessionId: String, msg: String) = helper.writableDatabase.insert("session_errors", null, cv("ts" to System.currentTimeMillis(), "session_id" to sessionId, "message" to msg))
    fun insertExperiment(runId: String, arms: List<com.alpha7.demo.engine.paper.ExperimentArmConfig>) {
        helper.writableDatabase.insertWithOnConflict("experiment_runs", null, cv("run_id" to runId, "name" to "ALPHA7 Default A/B Strategy Lab", "status" to "RUNNING", "started_at" to System.currentTimeMillis()), SQLiteDatabase.CONFLICT_REPLACE)
        arms.forEach { a -> helper.writableDatabase.insertWithOnConflict("experiment_arms", null, cv("arm_id" to a.armId, "run_id" to runId, "name" to a.name, "min_score" to a.minScore, "min_ev_bps" to a.minEvBps, "min_timing" to a.minTiming, "max_cost_bps" to a.maxCostBps), SQLiteDatabase.CONFLICT_REPLACE) }
    }
    fun insertObservation(runId: String, armId: String, tick: Int, symbol: String, score: Int, netEvBps: Double, prob: Double, timing: Int, costBps: Double, routeScore: Int, gate: String, accepted: Boolean, reason: String) = helper.writableDatabase.insert("experiment_observations", null, cv("run_id" to runId, "arm_id" to armId, "tick" to tick, "ts" to System.currentTimeMillis(), "symbol" to symbol, "opportunity_score" to score, "net_ev_bps" to netEvBps, "probability" to prob, "timing_score" to timing, "cost_bps" to costBps, "route_score" to routeScore, "gate_status" to gate, "accepted" to if (accepted) 1 else 0, "reason" to reason))
    fun latestSessionEquity(): Double? {
        val c = helper.readableDatabase.rawQuery("SELECT ending_equity FROM sessions ORDER BY started_at DESC LIMIT 1", null)
        return c.use { if (it.moveToFirst()) it.getDouble(0) else null }
    }
}
