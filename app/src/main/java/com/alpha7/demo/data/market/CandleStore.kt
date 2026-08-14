package com.alpha7.demo.data.market

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

interface CandleStore {
    suspend fun save(candle: Candle)
    suspend fun saveAll(candles: List<Candle>)
    suspend fun get(key: MarketKey, startTime: Long, endTime: Long): List<Candle>
    suspend fun getLatest(key: MarketKey, limit: Int): List<Candle>
}

class InMemoryCandleStore(private val capacity: Int = 500) : CandleStore {
    private val mutex = Mutex()
    private val buffers = HashMap<MarketKey, ArrayDeque<Candle>>()

    override suspend fun save(candle: Candle) = mutex.withLock { put(candle) }

    override suspend fun saveAll(candles: List<Candle>) = mutex.withLock {
        for (c in candles) put(c)
    }

    private fun put(c: Candle) {
        val buf = buffers.getOrPut(c.key) { ArrayDeque() }
        val tmp = ArrayDeque(buf.filterNot { it.openTime == c.openTime })
        tmp.addLast(c)
        while (tmp.size > capacity) tmp.removeFirst()
        buffers[c.key] = tmp
    }

    override suspend fun get(key: MarketKey, startTime: Long, endTime: Long): List<Candle> = mutex.withLock {
        (buffers[key] ?: ArrayDeque()).filter { it.openTime in startTime..endTime }.sortedBy { it.openTime }
    }

    override suspend fun getLatest(key: MarketKey, limit: Int): List<Candle> = mutex.withLock {
        (buffers[key] ?: ArrayDeque()).sortedBy { it.openTime }.takeLast(limit)
    }
}

class SqliteCandleStore(context: Context) : CandleStore {

    private val helper = object : SQLiteOpenHelper(context.applicationContext, "alpha7_candles.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS candles(" +
                "exchange TEXT NOT NULL, symbol TEXT NOT NULL, timeframe TEXT NOT NULL, " +
                "openTime INTEGER NOT NULL, closeTime INTEGER NOT NULL, " +
                "open REAL NOT NULL, high REAL NOT NULL, low REAL NOT NULL, close REAL NOT NULL, " +
                "volume REAL NOT NULL, quoteVolume REAL, tradeCount INTEGER, " +
                "isClosed INTEGER NOT NULL, source TEXT NOT NULL, " +
                "PRIMARY KEY(exchange, symbol, timeframe, openTime))"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_candles_key ON candles(exchange, symbol, timeframe, openTime)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS candles")
            onCreate(db)
        }
    }

    override suspend fun save(candle: Candle) = withContext(Dispatchers.IO) {
        helper.writableDatabase.insertWithOnConflict("candles", null, toValues(candle), SQLiteDatabase.CONFLICT_REPLACE)
        Unit
    }

    override suspend fun saveAll(candles: List<Candle>) = withContext(Dispatchers.IO) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            for (c in candles) db.insertWithOnConflict("candles", null, toValues(c), SQLiteDatabase.CONFLICT_REPLACE)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override suspend fun get(key: MarketKey, startTime: Long, endTime: Long): List<Candle> = withContext(Dispatchers.IO) {
        query(key, "openTime>=? AND openTime<=?", arrayOf(startTime.toString(), endTime.toString()), null)
    }

    override suspend fun getLatest(key: MarketKey, limit: Int): List<Candle> = withContext(Dispatchers.IO) {
        query(key, null, null, limit.toString())
    }

    private fun query(key: MarketKey, extra: String?, args: Array<String>?, limit: String?): List<Candle> {
        val selection = "exchange=? AND symbol=? AND timeframe=?" + (if (extra != null) " AND $extra" else "")
        val selectionArgs = arrayOf(key.exchange, key.symbol, key.timeframe.name) + (args ?: emptyArray())
        val db = helper.readableDatabase
        val cursor = db.query("candles", null, selection, selectionArgs, null, null, "openTime ASC", limit)
        val out = ArrayList<Candle>()
        cursor.use { c ->
            while (c.moveToNext()) {
                out.add(
                    Candle(
                        exchange = c.getString(c.getColumnIndexOrThrow("exchange")),
                        symbol = c.getString(c.getColumnIndexOrThrow("symbol")),
                        timeframe = Timeframe.valueOf(c.getString(c.getColumnIndexOrThrow("timeframe"))),
                        openTime = c.getLong(c.getColumnIndexOrThrow("openTime")),
                        closeTime = c.getLong(c.getColumnIndexOrThrow("closeTime")),
                        open = c.getDouble(c.getColumnIndexOrThrow("open")),
                        high = c.getDouble(c.getColumnIndexOrThrow("high")),
                        low = c.getDouble(c.getColumnIndexOrThrow("low")),
                        close = c.getDouble(c.getColumnIndexOrThrow("close")),
                        volume = c.getDouble(c.getColumnIndexOrThrow("volume")),
                        quoteVolume = if (c.isNull(c.getColumnIndexOrThrow("quoteVolume"))) null else c.getDouble(c.getColumnIndexOrThrow("quoteVolume")),
                        tradeCount = if (c.isNull(c.getColumnIndexOrThrow("tradeCount"))) null else c.getLong(c.getColumnIndexOrThrow("tradeCount")),
                        isClosed = c.getInt(c.getColumnIndexOrThrow("isClosed")) == 1,
                        source = CandleSource.valueOf(c.getString(c.getColumnIndexOrThrow("source")))
                    )
                )
            }
        }
        return out
    }

    private fun toValues(c: Candle): ContentValues {
        val v = ContentValues()
        v.put("exchange", c.exchange)
        v.put("symbol", c.symbol)
        v.put("timeframe", c.timeframe.name)
        v.put("openTime", c.openTime)
        v.put("closeTime", c.closeTime)
        v.put("open", c.open)
        v.put("high", c.high)
        v.put("low", c.low)
        v.put("close", c.close)
        v.put("volume", c.volume)
        if (c.quoteVolume != null) v.put("quoteVolume", c.quoteVolume)
        if (c.tradeCount != null) v.put("tradeCount", c.tradeCount)
        v.put("isClosed", if (c.isClosed) 1 else 0)
        v.put("source", c.source.name)
        return v
    }
}
