package com.example.musamer.data.remote

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.example.musamer.R

/**
 * A small foreground service that keeps the app process alive while the app is
 * in the background. Honor/Huawei aggressively kill background processes; a
 * running foreground service prevents that. The service shows a low-priority
 * notification and does no work of its own.
 */
class AppKeepAliveService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val stopRunnable = Runnable { stopSelf() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Reset the 2-minute timer each time the service is (re)started.
        handler.removeCallbacks(stopRunnable)
        handler.postDelayed(stopRunnable, TWO_MINUTES_MS)
        val channelId = "app_keep_alive"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "App running",
                NotificationManager.IMPORTANCE_LOW
            )
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Musamer")
            .setContentText("Running in background")
            .setSmallIcon(R.drawable.ic_add)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        startForeground(1002, notification)
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(stopRunnable)
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    companion object {
        const val TWO_MINUTES_MS = 120_000L

        fun start(context: Context) {
            val intent = Intent(context, AppKeepAliveService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AppKeepAliveService::class.java)
            context.stopService(intent)
        }
    }
}