package com.example.easytdlib.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.easytdlib.engine.CacheScheduler
import com.example.easytdlib.service.CallListenerService

class CacheReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Log.d("CacheReceiver", "Cache clear alarm triggered!")

        // Reschedule for next day if enabled
        if (CacheScheduler.isEnabled(context)) {
            val hour = CacheScheduler.getHour(context)
            val minute = CacheScheduler.getMinute(context)
            CacheScheduler.scheduleAlarm(context, hour, minute)
        }

        // Send command to CallListenerService to clear cache
        val serviceIntent = Intent(context, CallListenerService::class.java).apply {
            action = CallListenerService.ACTION_CLEAR_CUSTOM_FOLDER
        }
        try {
            androidx.core.content.ContextCompat.startForegroundService(context, serviceIntent)
        } catch (e: Exception) {
            Log.e("CacheReceiver", "Failed to start service", e)
        }
    }
}
