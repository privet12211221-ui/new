package com.example.easytdlib.service

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telecom.CallRedirectionService
import android.telecom.PhoneAccountHandle
import android.util.Log
import androidx.annotation.RequiresApi
import com.example.easytdlib.data.CallHistoryStore
import java.util.UUID

/**
 * Service to intercept outgoing calls reliably on Android 10+ (API 29+).
 * Requires the ROLE_CALL_REDIRECTION role to be granted by the user.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class OutgoingCallService : CallRedirectionService() {

    companion object {
        private const val TAG = "OutgoingCallService"
    }

    override fun onPlaceCall(
        handle: Uri,
        initialPhoneAccount: PhoneAccountHandle,
        allowInteractiveResponse: Boolean
    ) {
        val phone = handle.schemeSpecificPart
        Log.d(TAG, "Intercepted outgoing call to: $phone")

        if (!phone.isNullOrEmpty()) {
            val recordId = UUID.randomUUID().toString()

            // 1. Show overlay immediately with loading state
            val initialOverlay = Intent(this, OverlayService::class.java).apply {
                action = OverlayService.ACTION_SHOW
                putExtra(OverlayService.EXTRA_PHONE, phone)
                putExtra(OverlayService.EXTRA_FOUND, true)
                putExtra(OverlayService.EXTRA_FIRST_NAME, "Поиск в Telegram...")
                putExtra(OverlayService.EXTRA_LAST_NAME, "")
            }
            startService(initialOverlay)

            // 2. Save to history immediately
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
            CallHistoryStore.save(this, record)

            // 3. Ensure foreground service is running
            val serviceIntent = Intent(this, CallListenerService::class.java)
            try {
                startForegroundService(serviceIntent)
            } catch (e: Exception) {
                e.printStackTrace()
            }

            // 4. Trigger lookup
            val lookupIntent = Intent(this, CallListenerService::class.java).apply {
                action = CallListenerService.ACTION_LOOKUP
                putExtra(CallListenerService.EXTRA_PHONE,     phone)
                putExtra(CallListenerService.EXTRA_RECORD_ID, recordId)
            }
            try {
                startForegroundService(lookupIntent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // 5. Must call this to allow the call to proceed normally
        placeCallUnmodified()
    }
}
