package com.sabah.bikhushue

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log

class PrayerNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        // حجز قفل استيقاظ مؤقت لضمان عدم نوم المعالج قبل بدء الأذان أو إطلاق الإشعار
        var wakeLock: PowerManager.WakeLock? = null
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SabahBikhushue:PrayerAlarmWakeLock")
            wakeLock?.acquire(15000L) // مهلة 15 ثانية كافية لبدء الخدمة
        } catch (e: Exception) {
            Log.w("PrayerReceiver", "WakeLock acquire error: ${e.message}")
        }

        try {
            val prayerName = intent?.getStringExtra("prayer_name") ?: "الصلاة"
            
            val nameAr = when (prayerName) {
                "SUHOOR" -> "السحور"
                "FAJR" -> "الفجر"
                "DHUHR" -> "الظهر"
                "ASR" -> "العصر"
                "MAGHRIB" -> "المغرب"
                "ISHA" -> "العشاء"
                else -> "الصلاة"
            }

            val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
            val calcMethod = prefs.getInt("athan_calc_method", 0)
            val isJafari = com.sabah.bikhushue.data.repository.PrayerTimesRepository.isJafariMethod(calcMethod)
            val jafariShowAsrIsha = prefs.getBoolean("jafari_show_asr_isha", false)
            val isGeneralSoundEnabled = prefs.getBoolean("athan_sound_enabled", true)
            val isAsrOrIsha = prayerName.equals("ASR", ignoreCase = true) || prayerName.equals("ISHA", ignoreCase = true)
            val defaultPrayerEnabled = when {
                prayerName.equals("SUHOOR", ignoreCase = true) -> false
                isJafari && isAsrOrIsha -> false
                else -> true
            }
            val isPrayerSoundEnabled = prefs.getBoolean("athan_sound_enabled_${prayerName.uppercase()}", defaultPrayerEnabled)
            val isSoundEnabled = isGeneralSoundEnabled && isPrayerSoundEnabled

            if (isJafari && isAsrOrIsha && !jafariShowAsrIsha) {
                // العصر والعشاء مخفيتان وصامتتان افتراضياً في القياس الجعفري
            } else if (prayerName.equals("SUHOOR", ignoreCase = true)) {
                if (isPrayerSoundEnabled) {
                    // منبه السحور الخاص يعمل بصوت أعلى على قناة المنبه حتى لو كان صوت الأذان العام مكتوماً
                    val serviceIntent = Intent(context, AthanService::class.java).apply {
                        putExtra("prayer_name", "SUHOOR")
                    }
                    androidx.core.content.ContextCompat.startForegroundService(context, serviceIntent)
                }
            } else if (isSoundEnabled) {
                val serviceIntent = Intent(context, AthanService::class.java).apply {
                    putExtra("prayer_name", prayerName)
                }
                androidx.core.content.ContextCompat.startForegroundService(context, serviceIntent)
            } else {
                NotificationHelper.createChannels(context)
                val title = "تنبيه دخول وقت الصلاة"
                val body = "حان الآن موعد صلاة $nameAr"
                NotificationHelper.showPrayerNotification(context, title, body)
            }

            // Schedule next prayer alarm
            AlarmScheduler.scheduleAlarms(context)

            // Update all home screen prayer widgets
            try {
                val appWidgetManager = android.appwidget.AppWidgetManager.getInstance(context)
                val idsNight = appWidgetManager.getAppWidgetIds(android.content.ComponentName(context, PrayerWidgetProvider::class.java))
                val nightProvider = PrayerWidgetProvider()
                for (id in idsNight) nightProvider.updateAppWidget(context, appWidgetManager, id)
            } catch (_: Throwable) {}
        } finally {
            try {
                if (wakeLock?.isHeld == true) {
                    wakeLock.release()
                }
            } catch (_: Exception) {}
        }
    }
}
