package com.example.easytdlib.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stores call history in SharedPreferences as JSON.
 */
object CallHistoryStore {

    private const val PREFS_NAME = "call_history"
    private const val KEY_RECORDS = "records"
    private const val MAX_RECORDS = 200

    data class CallRecord(
        val id: String,
        val phone: String,
        val timestamp: Long,
        // Telegram info (empty = not found)
        val found: Boolean,
        val firstName: String,
        val lastName: String,
        val username: String,
        val bio: String,
        val photoPath: String,
        val userId: Long,
        // Source: "call" or "manual"
        val source: String = "call",
        val totalDuration: Long = 0L,
        val incomingCount: Int = 0,
        val outgoingCount: Int = 0,
        val lastCallType: Int = -1
    ) {
        val displayName: String
            get() = "$firstName $lastName".trim().ifEmpty { phone }
    }

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getAll(ctx: Context): List<CallRecord> {
        val json = prefs(ctx).getString(KEY_RECORDS, "[]") ?: "[]"
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i -> arr.getJSONObject(i).toRecord() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun save(ctx: Context, record: CallRecord) {
        val all = getAll(ctx).toMutableList()
        // Remove duplicate with same id
        all.removeAll { it.id == record.id }
        all.add(0, record)
        // Trim to max
        val trimmed = if (all.size > MAX_RECORDS) all.take(MAX_RECORDS) else all
        val arr = JSONArray(trimmed.map { it.toJson() })
        prefs(ctx).edit().putString(KEY_RECORDS, arr.toString()).apply()
    }

    fun updateRecord(ctx: Context, id: String, block: CallRecord.() -> CallRecord) {
        val all = getAll(ctx).toMutableList()
        val idx = all.indexOfFirst { it.id == id }
        if (idx >= 0) {
            all[idx] = all[idx].block()
            val arr = JSONArray(all.map { it.toJson() })
            prefs(ctx).edit().putString(KEY_RECORDS, arr.toString()).apply()
        }
    }

    fun delete(ctx: Context, id: String) {
        val all = getAll(ctx).filter { it.id != id }
        val arr = JSONArray(all.map { it.toJson() })
        prefs(ctx).edit().putString(KEY_RECORDS, arr.toString()).apply()
    }

    fun clear(ctx: Context) {
        prefs(ctx).edit().remove(KEY_RECORDS).apply()
    }

    private fun CallRecord.toJson(): JSONObject = JSONObject().apply {
        put("id",        id)
        put("phone",     phone)
        put("timestamp", timestamp)
        put("found",     found)
        put("firstName", firstName)
        put("lastName",  lastName)
        put("username",  username)
        put("bio",       bio)
        put("photoPath", photoPath)
        put("userId",    userId)
        put("source",    source)
        put("totalDuration", totalDuration)
        put("incomingCount", incomingCount)
        put("outgoingCount", outgoingCount)
        put("lastCallType", lastCallType)
    }

    private fun JSONObject.toRecord() = CallRecord(
        id        = optString("id",        ""),
        phone     = optString("phone",     ""),
        timestamp = optLong("timestamp",   0L),
        found     = optBoolean("found",    false),
        firstName = optString("firstName", ""),
        lastName  = optString("lastName",  ""),
        username  = optString("username",  ""),
        bio       = optString("bio",       ""),
        photoPath = optString("photoPath", ""),
        userId    = optLong("userId",      0L),
        source    = optString("source",    "call"),
        totalDuration = optLong("totalDuration", 0L),
        incomingCount = optInt("incomingCount", 0),
        outgoingCount = optInt("outgoingCount", 0),
        lastCallType  = optInt("lastCallType", -1)
    )

    data class CallLogInfo(val phone: String, val date: Long, val totalDuration: Long, val incomingCount: Int, val outgoingCount: Int, val lastCallType: Int)

    @android.annotation.SuppressLint("Range")
    fun fetchTodayCalls(context: Context): List<CallLogInfo> {
        val result = mutableListOf<CallLogInfo>()
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CALL_LOG) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return result
        }
        try {
            val calendar = java.util.Calendar.getInstance()
            calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
            calendar.set(java.util.Calendar.MINUTE, 0)
            calendar.set(java.util.Calendar.SECOND, 0)
            calendar.set(java.util.Calendar.MILLISECOND, 0)
            val startOfDay = calendar.timeInMillis

            val cursor = context.contentResolver.query(
                android.provider.CallLog.Calls.CONTENT_URI,
                arrayOf(android.provider.CallLog.Calls.NUMBER, android.provider.CallLog.Calls.TYPE, android.provider.CallLog.Calls.DATE),
                "${android.provider.CallLog.Calls.DATE} >= ?",
                arrayOf(startOfDay.toString()),
                "${android.provider.CallLog.Calls.DATE} DESC"
            )
            val seenNumbers = mutableSetOf<String>()
            cursor?.use {
                while (it.moveToNext()) {
                    val num = it.getString(it.getColumnIndex(android.provider.CallLog.Calls.NUMBER))
                    if (num != null && num.isNotBlank() && !seenNumbers.contains(num)) {
                        seenNumbers.add(num)
                        val date = it.getLong(it.getColumnIndex(android.provider.CallLog.Calls.DATE))
                        val stats = calculateCallStats(context, num)
                        result.add(CallLogInfo(num, date, stats.totalDuration, stats.incomingCount, stats.outgoingCount, stats.lastCallType))
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return result
    }

    data class CallStats(val totalDuration: Long, val incomingCount: Int, val outgoingCount: Int, val lastCallType: Int)

    @android.annotation.SuppressLint("Range")
    private fun calculateCallStats(context: Context, phone: String): CallStats {
        var total = 0L
        var incCount = 0
        var outCount = 0
        var lastType = -1
        try {
            val cursor = context.contentResolver.query(
                android.provider.CallLog.Calls.CONTENT_URI,
                arrayOf(android.provider.CallLog.Calls.DURATION, android.provider.CallLog.Calls.TYPE),
                "${android.provider.CallLog.Calls.NUMBER} = ?",
                arrayOf(phone),
                "${android.provider.CallLog.Calls.DATE} DESC"
            )
            cursor?.use {
                while (it.moveToNext()) {
                    val type = it.getInt(1)
                    if (lastType == -1) {
                        lastType = type
                    }
                    val dur = it.getLong(0)
                    if (dur > 0) total += dur
                    if (type == android.provider.CallLog.Calls.INCOMING_TYPE) {
                        incCount++
                    } else if (type == android.provider.CallLog.Calls.OUTGOING_TYPE) {
                        outCount++
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return CallStats(total, incCount, outCount, lastType)
    }
}
