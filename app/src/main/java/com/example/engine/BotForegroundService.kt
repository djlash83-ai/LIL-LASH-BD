package com.example.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

/**
 * Play-compliant dataSync foreground service providing persistent visibility while
 * Titan X Bot actively monitors live quotes and executes 0.68 Golden Retracement setups.
 */
class BotForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val symbol = intent?.getStringExtra(EXTRA_SYMBOL) ?: "XAUUSD"
        val mode = intent?.getStringExtra(EXTRA_MODE) ?: "0.68 Golden"
        ensureChannel()
        val notification = buildNotification(symbol, mode)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Titan X Engine Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active automated market scanner status"
            }
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(symbol: String, mode: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Titan X Bot • Engine Live")
            .setContentText("Scanning $symbol ($mode)")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "titanx_engine_channel"
        private const val NOTIFICATION_ID = 4068
        private const val ACTION_STOP = "com.example.engine.STOP"
        private const val EXTRA_SYMBOL = "symbol"
        private const val EXTRA_MODE = "mode"

        fun start(context: Context, symbol: String, mode: String) {
            val intent = Intent(context, BotForegroundService::class.java).apply {
                putExtra(EXTRA_SYMBOL, symbol)
                putExtra(EXTRA_MODE, mode)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                // Ignore if background restriction prevents FGS start on restricted OEMs
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BotForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                // Ignore if service not running
            }
        }
    }
}
