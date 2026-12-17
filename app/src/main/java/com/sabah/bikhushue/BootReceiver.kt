package com.sabah.bikhushue

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val intentAction = intent?.action
        if (intentAction == Intent.ACTION_BOOT_COMPLETED ||
            intentAction == Intent.ACTION_MY_PACKAGE_REPLACED ||
            intentAction == Intent.ACTION_TIME_CHANGED ||
            intentAction == Intent.ACTION_TIMEZONE_CHANGED) {
            
            AlarmScheduler.scheduleAlarms(context)
            
            // Trigger an immediate widget update
            val updateIntent = Intent(context, PrayerWidgetProvider::class.java).apply {
                setAction("com.sabah.bikhushue.ACTION_MINUTE_UPDATE")
            }
            context.sendBroadcast(updateIntent)
        }
    }
}
