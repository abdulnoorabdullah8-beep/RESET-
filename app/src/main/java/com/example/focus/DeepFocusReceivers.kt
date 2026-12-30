package com.example.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class DeepFocusAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            DeepFocusScheduler.ACTION_START_SCHEDULED -> DeepFocusController.refresh(context)
            DeepFocusScheduler.ACTION_EXPIRE_SESSION -> DeepFocusController.endSession(context, expiredNaturally = true)
            DeepFocusScheduler.ACTION_STOP_FROM_NOTIFICATION -> DeepFocusController.endSession(context, expiredNaturally = false)
        }
    }
}

class DeepFocusBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> DeepFocusController.handleBootOrPackageReplaced(context)
        }
    }
}
