package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Redémarre automatiquement la surveillance réseau NetGuard après un redémarrage du téléphone.
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            NetworkMonitorService.startIfConfigured(context)
        }
    }
}
