package com.alpha7.demo

import android.content.Context
import com.alpha7.demo.engine.market.CandleEngineService

/**
 * Wspoldzielony serwis swiec (jeden WebSocket dla UI i ViewModel).
 * Inicjalizowany raz w MainActivity; zyje przez czas procesu.
 */
object Alpha7Services {
    private var candle: CandleEngineService? = null

    fun init(context: Context) {
        if (candle == null) {
            candle = CandleEngineService(context.applicationContext).also { it.start() }
        }
    }

    fun candleService(): CandleEngineService? = candle
}
