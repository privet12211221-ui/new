package com.example.easytdlib.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.easytdlib.MainActivity
import com.example.easytdlib.engine.TelegramManager
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

/**
 * CallListenerService — runs in foreground at all times.
 * Keeps TelegramManager alive so lookups are instant when a call arrives.
 */
class CallListenerService : Service() {

    companion object {
        private const val TAG = "CallListenerService"
        private const val CHANNEL_ID = "voywho_channel"
        private const val NOTIF_ID = 1001

        const val ACTION_LOOKUP = "com.example.easytdlib.ACTION_LOOKUP"
        const val ACTION_CLEAR_CACHE = "com.example.easytdlib.ACTION_CLEAR_CACHE"
        const val ACTION_CLEAR_CUSTOM_FOLDER = "com.example.easytdlib.ACTION_CLEAR_CUSTOM_FOLDER"
        const val EXTRA_PHONE  = "extra_phone"
        const val EXTRA_RECORD_ID = "extra_record_id"
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service created")
        createNotificationChannel()
        try {
            startForeground(NOTIF_ID, buildNotification())
        } catch (e: Exception) {
            e.printStackTrace()
        }

        TelegramManager.getInstance(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_LOOKUP -> {
                val phone    = intent.getStringExtra(EXTRA_PHONE)    ?: return START_STICKY
                val recordId = intent.getStringExtra(EXTRA_RECORD_ID) ?: return START_STICKY
                performLookup(phone, recordId)
            }
            ACTION_CLEAR_CACHE -> {
                Log.d(TAG, "Received ACTION_CLEAR_CACHE")
                TelegramManager.getInstance(applicationContext).clearCache()
            }
            ACTION_CLEAR_CUSTOM_FOLDER -> {
                Log.d(TAG, "Received ACTION_CLEAR_CUSTOM_FOLDER")
                kotlinx.coroutines.GlobalScope.launch {
                    com.example.easytdlib.engine.CacheScheduler.clearCustomFolder(applicationContext)
                }
            }
        }
        return START_STICKY
    }

    private fun performLookup(phone: String, recordId: String) {
        val mgr = TelegramManager.getInstance(applicationContext)
        mgr.lookupPhoneNumber(phone) { result ->
            // Notify overlay
            val overlayIntent = Intent(this, OverlayService::class.java).apply {
                action = OverlayService.ACTION_SHOW
                putExtra(OverlayService.EXTRA_RECORD_ID,  recordId)
                putExtra(OverlayService.EXTRA_PHONE,      result.phone)
                putExtra(OverlayService.EXTRA_FOUND,      result.found)
                putExtra(OverlayService.EXTRA_FIRST_NAME, result.firstName)
                putExtra(OverlayService.EXTRA_LAST_NAME,  result.lastName)
                putExtra(OverlayService.EXTRA_USERNAME,   result.username)
                putExtra(OverlayService.EXTRA_BIO,        result.bio)
                putExtra(OverlayService.EXTRA_PHOTO_PATH, result.photoPath)
                putExtra(OverlayService.EXTRA_USER_ID,    result.userId)
            }
            startService(overlayIntent)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "VoyWho Active",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps VoyWho running in the background"
            setShowBadge(false)
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val intent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("VoyWho")
            .setContentText("Слушаю входящие звонки…")
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentIntent(intent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
