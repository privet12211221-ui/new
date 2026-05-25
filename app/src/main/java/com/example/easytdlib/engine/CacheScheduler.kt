package com.example.easytdlib.engine

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import com.example.easytdlib.receiver.CacheReceiver
import java.util.Calendar

object CacheScheduler {
    private const val PREFS_NAME = "cache_prefs"
    private const val KEY_ENABLED = "auto_clear_enabled"
    private const val KEY_HOUR = "auto_clear_hour"
    private const val KEY_MINUTE = "auto_clear_minute"

    private const val KEY_FOLDER_URI = "auto_clear_folder_uri"

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ENABLED, false)
    fun getHour(ctx: Context): Int = prefs(ctx).getInt(KEY_HOUR, 3) // Default 3 AM
    fun getMinute(ctx: Context): Int = prefs(ctx).getInt(KEY_MINUTE, 0)
    fun getFolderUri(ctx: Context): String? = prefs(ctx).getString(KEY_FOLDER_URI, null)

    fun setFolderUri(ctx: Context, uri: String) {
        prefs(ctx).edit().putString(KEY_FOLDER_URI, uri).apply()
    }

    fun setSchedule(ctx: Context, enabled: Boolean, hour: Int, minute: Int) {
        prefs(ctx).edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putInt(KEY_HOUR, hour)
            .putInt(KEY_MINUTE, minute)
            .apply()

        if (enabled) {
            scheduleAlarm(ctx, hour, minute)
        } else {
            cancelAlarm(ctx)
        }
    }

    fun clearCustomFolder(ctx: Context) {
        val uriString = getFolderUri(ctx) ?: return
        Log.d("CacheScheduler", "Starting custom folder cleanup for URI: $uriString")
        try {
            val uri = android.net.Uri.parse(uriString)
            val tree = androidx.documentfile.provider.DocumentFile.fromTreeUri(ctx, uri)
            if (tree != null && tree.isDirectory) {
                var deletedFiles = 0
                for (file in tree.listFiles()) {
                    if (file.delete()) {
                        deletedFiles++
                    }
                }
                Log.d("CacheScheduler", "Successfully deleted $deletedFiles files from custom folder")
            } else {
                Log.e("CacheScheduler", "Folder is null or not a directory")
            }
        } catch (e: Exception) {
            Log.e("CacheScheduler", "Failed to clear custom folder", e)
        }
    }

    fun scheduleAlarm(ctx: Context, hour: Int, minute: Int) {
        val alarmManager = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(ctx, CacheReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            ctx, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val calendar = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
        }

        // If time has already passed today, set for tomorrow
        if (calendar.timeInMillis <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }

        Log.d("CacheScheduler", "Setting cache clear alarm for: ${calendar.time}")

        try {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
        } catch (e: SecurityException) {
            Log.e("CacheScheduler", "Exact alarm permission missing", e)
        }
    }

    private fun cancelAlarm(ctx: Context) {
        val alarmManager = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(ctx, CacheReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            ctx, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pendingIntent)
        Log.d("CacheScheduler", "Cache clear alarm cancelled")
    }
}
