package com.example.easytdlib.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import android.util.Log
import com.example.easytdlib.data.CallHistoryStore
import com.example.easytdlib.service.CallListenerService
import com.example.easytdlib.service.OverlayService
import java.util.UUID

/**
 * CallReceiver — intercepts incoming phone calls.
 * On RINGING: saves record to history, starts Telegram lookup.
 * On IDLE:    hides overlay.
 */
class CallReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "CallReceiver"
        private var lastState = TelephonyManager.CALL_STATE_IDLE
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        val action = intent.action ?: return

        when (action) {
            Intent.ACTION_NEW_OUTGOING_CALL -> {
                val number = intent.getStringExtra(Intent.EXTRA_PHONE_NUMBER) ?: return
                Log.d(TAG, "Outgoing call to: $number")
                if (number.isNotEmpty()) {
                    onCallStarted(ctx, number)
                }
            }
            TelephonyManager.ACTION_PHONE_STATE_CHANGED -> {
                val state  = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
                val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER) ?: ""

                Log.d(TAG, "Phone state: $state, number: $number")

                when (state) {
                    TelephonyManager.EXTRA_STATE_RINGING -> {
                        if (number.isNotEmpty()) {
                            onCallStarted(ctx, number)
                        }
                    }
                    TelephonyManager.EXTRA_STATE_IDLE -> {
                        onCallEnded(ctx)
                    }
                }
            }
        }
    }

    private fun onCallStarted(ctx: Context, phone: String) {
        val recordId = UUID.randomUUID().toString()

        // Show overlay immediately with loading state
        val initialOverlay = Intent(ctx, OverlayService::class.java).apply {
            action = OverlayService.ACTION_SHOW
            putExtra(OverlayService.EXTRA_PHONE, phone)
            putExtra(OverlayService.EXTRA_FOUND, true)
            putExtra(OverlayService.EXTRA_FIRST_NAME, "Поиск в Telegram...")
            putExtra(OverlayService.EXTRA_LAST_NAME, "")
        }
        ctx.startService(initialOverlay)

        // Save to history immediately
        val record = CallHistoryStore.CallRecord(
            id        = recordId,
            phone     = phone,
            timestamp = System.currentTimeMillis(),
            found     = false,
            firstName = "",
            lastName  = "",
            username  = "",
            bio       = "",
            photoPath = "",
            userId    = 0L,
            source    = "call"
        )
        CallHistoryStore.save(ctx, record)

        // Ensure foreground service is running
        val serviceIntent = Intent(ctx, CallListenerService::class.java)
        try {
            ctx.startForegroundService(serviceIntent)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Trigger lookup
        val lookupIntent = Intent(ctx, CallListenerService::class.java).apply {
            action = CallListenerService.ACTION_LOOKUP
            putExtra(CallListenerService.EXTRA_PHONE,     phone)
            putExtra(CallListenerService.EXTRA_RECORD_ID, recordId)
        }
        try {
            ctx.startForegroundService(lookupIntent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun onCallEnded(ctx: Context) {
        // Hide overlay
        val hideIntent = Intent(ctx, OverlayService::class.java).apply {
            action = OverlayService.ACTION_HIDE
        }
        ctx.startService(hideIntent)
    }
}
