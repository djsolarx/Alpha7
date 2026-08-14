package com.alpha7.demo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat

class Alpha7ForegroundService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private val channelId = "ALPHA7_SERVICE"

    override fun onCreate() {
        super.onCreate()
        createChannel()
        
        val notification = buildNotification("ALPHA7 running...")
        
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(1, notification)
        }
        
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ALPHA7::WakeLock")
        wakeLock?.acquire()
        Log.i("ALPHA7_SVC", "Foreground service started")
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    
    override fun onDestroy() { 
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy() 
    }
    
    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, channelId)
            .setContentTitle("ALPHA7 Trading")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setOngoing(true)
            .build()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(channelId, "ALPHA7 Service", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }
}
