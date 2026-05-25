package com.example.easytdlib.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.easytdlib.service.CallListenerService

/**
 * Starts CallListenerService after device reboot.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == "android.intent.action.QUICKBOOT_POWERON") {
            ctx.startForegroundService(Intent(ctx, CallListenerService::class.java))
        }
    }
}
