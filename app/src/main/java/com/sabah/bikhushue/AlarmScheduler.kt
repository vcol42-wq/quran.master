package com.sabah.bikhushue

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Prayer
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import com.sabah.bikhushue.data.repository.PrayerTimesRepository
import com.sabah.bikhushue.data.repository.SettingsRepository
import java.util.Calendar
import java.util.Date

object AlarmScheduler {
    private const val TAG = "AlarmScheduler"

    fun scheduleAlarms(context: Context) {
        val settingsRepo = SettingsRepository.getInstance(context)
        val prayerRepo = PrayerTimesRepository.getInstance(context)
        val settings = settingsRepo.getPrayerSettings()

        val coordinates = Coordinates(settings.latitude, settings.longitude)
        val params = prayerRepo.getCalculationParameters(settings.calcMethodIndex)
        val globalOffsetMin = settings.globalOffset
        val now = System.currentTimeMillis()

        val todayDate = Date()
        val todayComponents = DateComponents.from(todayDate)
        val todayPrayerTimes = PrayerTimes(coordinates, todayComponents, params)

        // Tomorrow's prayer times
        val tomorrowCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
        val tomorrowPrayerTimes = PrayerTimes(coordinates, DateComponents.from(tomorrowCal.time), params)

        val isJafariHiddenAsrIsha = PrayerTimesRepository.isJafariMethod(settings.calcMethodIndex) && !settings.jafariShowAsrIsha

        val prayersList = listOf(
            Prayer.FAJR,
            Prayer.DHUHR,
            Prayer.ASR,
            Prayer.MAGHRIB,
            Prayer.ISHA
        )

        for (prayer in prayersList) {
            val reqCodeToday = 1000 + prayer.ordinal
            val reqCodeTomorrow = 1100 + prayer.ordinal

            // عند القياس الجعفري مع إخفاء العصر والعشاء: إلغاء منبهي العصر والعشاء بصمت
            if (isJafariHiddenAsrIsha && (prayer == Prayer.ASR || prayer == Prayer.ISHA)) {
                cancelAlarm(context, reqCodeToday)
                cancelAlarm(context, reqCodeTomorrow)
                continue
            }

            val offsetSpecific = settings.prayerOffsets[prayer.name] ?: 0
            val totalOffsetMs = (offsetSpecific + globalOffsetMin) * 60 * 1000L

            val rawToday = if (prayer == Prayer.MAGHRIB) {
                prayerRepo.getAdjustedMaghribBaseTime(todayPrayerTimes, todayDate, settings.latitude, settings.calcMethodIndex)
            } else {
                todayPrayerTimes.timeForPrayer(prayer)
            }
            val rawTomorrow = if (prayer == Prayer.MAGHRIB) {
                prayerRepo.getAdjustedMaghribBaseTime(tomorrowPrayerTimes, tomorrowCal.time, settings.latitude, settings.calcMethodIndex)
            } else {
                tomorrowPrayerTimes.timeForPrayer(prayer)
            }

            if (rawToday != null) {
                val timeToday = rawToday.time + totalOffsetMs

                if (timeToday > now + 1000L) {
                    scheduleExactAlarm(context, timeToday, reqCodeToday, Intent(context, PrayerNotificationReceiver::class.java).apply {
                        putExtra("prayer_name", prayer.name)
                    })
                } else if (rawTomorrow != null) {
                    val timeTomorrow = rawTomorrow.time + totalOffsetMs
                    scheduleExactAlarm(context, timeTomorrow, reqCodeTomorrow, Intent(context, PrayerNotificationReceiver::class.java).apply {
                        putExtra("prayer_name", prayer.name)
                    })
                }
            }
        }

        // إلغاء أي منبه قديم للشروق
        cancelAlarm(context, 1000 + Prayer.SUNRISE.ordinal)
        cancelAlarm(context, 1100 + Prayer.SUNRISE.ordinal)

        // جدولة تنبيه وقت السحر (قبل أذان الفجر بساعة) فقط إذا كان المستخدم قد فعّله
        val rawFajrToday = todayPrayerTimes.fajr
        val rawFajrTomorrow = tomorrowPrayerTimes.fajr
        val offsetFajr = settings.prayerOffsets["FAJR"] ?: 0
        val totalFajrOffset = (offsetFajr + globalOffsetMin) * 60 * 1000L
        val suhoorOffsetMs = (settings.prayerOffsets["SUHOOR"] ?: 0) * 60 * 1000L
        val isSuhoorSoundEnabled = settings.prayerSoundToggles["SUHOOR"] ?: false

        if (isSuhoorSoundEnabled && rawFajrToday != null) {
            val suhoorToday = rawFajrToday.time + totalFajrOffset - (60 * 60 * 1000L) + suhoorOffsetMs
            if (suhoorToday > now + 1000L) {
                scheduleExactAlarm(context, suhoorToday, 1010, Intent(context, PrayerNotificationReceiver::class.java).apply {
                    putExtra("prayer_name", "SUHOOR")
                })
            } else if (rawFajrTomorrow != null) {
                val suhoorTomorrow = rawFajrTomorrow.time + totalFajrOffset - (60 * 60 * 1000L) + suhoorOffsetMs
                scheduleExactAlarm(context, suhoorTomorrow, 1110, Intent(context, PrayerNotificationReceiver::class.java).apply {
                    putExtra("prayer_name", "SUHOOR")
                })
            }
        } else {
            cancelAlarm(context, 1010)
            cancelAlarm(context, 1110)
        }

        // Schedule Morning Azkar (after Fajr)

        if (rawFajrToday != null) {
            val morningAzkarToday = rawFajrToday.time + totalFajrOffset + (2 * 60 * 60 * 1000L)
            if (morningAzkarToday > now + 1000L) {
                scheduleExactAlarm(context, morningAzkarToday, 2001, Intent(context, AzkarAlarmReceiver::class.java).apply {
                    putExtra("is_morning", true)
                })
            } else if (rawFajrTomorrow != null) {
                val morningAzkarTomorrow = rawFajrTomorrow.time + totalFajrOffset + (2 * 60 * 60 * 1000L)
                scheduleExactAlarm(context, morningAzkarTomorrow, 2101, Intent(context, AzkarAlarmReceiver::class.java).apply {
                    putExtra("is_morning", true)
                })
            }
        }

        // Schedule Evening Azkar (after Asr)
        val rawAsrToday = todayPrayerTimes.asr
        val rawAsrTomorrow = tomorrowPrayerTimes.asr
        val offsetAsr = settings.prayerOffsets["ASR"] ?: 0
        val totalAsrOffset = (offsetAsr + globalOffsetMin) * 60 * 1000L

        if (rawAsrToday != null) {
            val eveningAzkarToday = rawAsrToday.time + totalAsrOffset + (15 * 60 * 1000L)
            if (eveningAzkarToday > now + 1000L) {
                scheduleExactAlarm(context, eveningAzkarToday, 2002, Intent(context, AzkarAlarmReceiver::class.java).apply {
                    putExtra("is_morning", false)
                })
            } else if (rawAsrTomorrow != null) {
                val eveningAzkarTomorrow = rawAsrTomorrow.time + totalAsrOffset + (15 * 60 * 1000L)
                scheduleExactAlarm(context, eveningAzkarTomorrow, 2102, Intent(context, AzkarAlarmReceiver::class.java).apply {
                    putExtra("is_morning", false)
                })
            }
        }
    }

    private fun cancelAlarm(context: Context, requestCode: Int) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, PrayerNotificationReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        } catch (_: Exception) {}
    }

    private fun scheduleExactAlarm(context: Context, timeInMillis: Long, requestCode: Int, intent: Intent) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // 1. الأولوية القصوى: استخدام setAlarmClock (يضمن الاستيقاظ الدقيق بالثانية وتجاوز وضع السكون Doze Mode في كافة الأجهزة)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                try {
                    val showIntent = Intent(context, AthanActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val showPendingIntent = PendingIntent.getActivity(
                        context,
                        requestCode + 50000,
                        showIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val clockInfo = AlarmManager.AlarmClockInfo(timeInMillis, showPendingIntent)
                    alarmManager.setAlarmClock(clockInfo, pendingIntent)
                    Log.d(TAG, "Scheduled AlarmClock ID $requestCode for time $timeInMillis (in ${(timeInMillis - System.currentTimeMillis()) / 1000}s)")
                    return
                } catch (e: Exception) {
                    Log.w(TAG, "setAlarmClock failed, falling back to exact idle: ${e.message}")
                }
            }

            // 2. البديل الثانوي: setExactAndAllowWhileIdle
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeInMillis, pendingIntent)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeInMillis, pendingIntent)
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timeInMillis, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, timeInMillis, pendingIntent)
            }
            Log.d(TAG, "Scheduled fallback alarm ID $requestCode for time $timeInMillis (in ${(timeInMillis - System.currentTimeMillis()) / 1000}s)")
        } catch (e: Exception) {
            Log.e(TAG, "Schedule error", e)
        }
    }
}
