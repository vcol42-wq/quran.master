package com.sabah.bikhushue

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Prayer
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

open class PrayerWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_COUNT_SALAWAT = "com.sabah.bikhushue.ACTION_COUNT_SALAWAT"
        const val ACTION_RESET_SALAWAT = "com.sabah.bikhushue.ACTION_RESET_SALAWAT"
        const val ACTION_MINUTE_UPDATE = "com.sabah.bikhushue.ACTION_MINUTE_UPDATE"
        const val ACTION_OPEN_APP = "com.sabah.bikhushue.ACTION_OPEN_APP"
        const val ACTION_THEME_DAY = "com.sabah.bikhushue.ACTION_THEME_DAY"
        const val ACTION_THEME_NIGHT = "com.sabah.bikhushue.ACTION_THEME_NIGHT"
        const val KEY_SALAWAT_COUNT = "salawat_count"
        private const val TAG = "PrayerWidget"
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        Log.d(TAG, "onReceive action: ${intent.action}")

        fun updateAllWidgets() {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            
            // Update Prayer Widgets
            val ids = appWidgetManager.getAppWidgetIds(ComponentName(context, PrayerWidgetProvider::class.java))
            val provider = PrayerWidgetProvider()
            for (id in ids) provider.updateAppWidget(context, appWidgetManager, id)

            // Update Tasbeeh Widgets
            val tasbeehIntent = Intent(context, TasbeehWidgetProvider::class.java).apply { 
                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE 
            }
            val tasbeehIds = appWidgetManager.getAppWidgetIds(ComponentName(context, TasbeehWidgetProvider::class.java))
            tasbeehIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, tasbeehIds)
            context.sendBroadcast(tasbeehIntent)
        }

        when (intent.action) {
            ACTION_COUNT_SALAWAT -> {
                val prefs = context.getSharedPreferences("SalawatProgress", Context.MODE_PRIVATE)
                var currentCount = prefs.getInt(KEY_SALAWAT_COUNT, 0)
                var currentRounds = prefs.getInt("salawat_rounds", 0)

                currentCount++
                
                // Logic: check total goal 100
                if (currentCount > 100) {
                    currentCount = 0
                    currentRounds++
                }
                
                prefs.edit()
                    .putInt(KEY_SALAWAT_COUNT, currentCount)
                    .putInt("salawat_rounds", currentRounds)
                    .apply()

                // Notify Activity if it's open
                context.sendBroadcast(Intent("com.sabah.bikhushue.SYNC_SALAWAT").apply {
                    setPackage(context.packageName)
                })

                try {
                    @Suppress("DEPRECATION")
                    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(VibrationEffect.createOneShot(35, 120))
                    } else {
                        vibrator.vibrate(35)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Vibration error", e)
                }

                updateAllWidgets()
                scheduleNextUpdate(context)
            }

            ACTION_RESET_SALAWAT -> {
                val prefs = context.getSharedPreferences("SalawatProgress", Context.MODE_PRIVATE)
                prefs.edit()
                    .putInt(KEY_SALAWAT_COUNT, 0)
                    .putInt("salawat_rounds", 0)
                    .apply()

                // Notify Activity if it's open
                context.sendBroadcast(Intent("com.sabah.bikhushue.SYNC_SALAWAT").apply {
                    setPackage(context.packageName)
                })

                try {
                    @Suppress("DEPRECATION")
                    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vibrator.vibrate(VibrationEffect.createOneShot(50, 200))
                    } else {
                        vibrator.vibrate(50)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Vibration error", e)
                }

                updateAllWidgets()
                scheduleNextUpdate(context)
            }

            ACTION_MINUTE_UPDATE -> {
                updateAllWidgets()
                scheduleNextUpdate(context)
            }

            ACTION_OPEN_APP -> {
                val prefs = context.getSharedPreferences("TasbihCore", Context.MODE_PRIVATE)
                val lastClickTime = prefs.getLong("widget_last_click_time", 0L)
                val now = System.currentTimeMillis()
                if (now - lastClickTime < 800) {
                    try {
                        val openIntent = Intent(context, SplashActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        }
                        context.startActivity(openIntent)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to start Activity directly", e)
                    }
                    prefs.edit().putLong("widget_last_click_time", 0L).apply()
                } else {
                    prefs.edit().putLong("widget_last_click_time", now).apply()
                }
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateAppWidget(context, appWidgetManager, appWidgetId)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        Log.d(TAG, "onUpdate: ${appWidgetIds.size} widgets")
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
        scheduleNextUpdate(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        Log.d(TAG, "onEnabled")
        scheduleNextUpdate(context)
    }

    private fun scheduleNextUpdate(context: Context) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, javaClass).apply {
                action = ACTION_MINUTE_UPDATE
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val nextUpdate = Calendar.getInstance()
            nextUpdate.add(Calendar.MINUTE, 1)
            nextUpdate.set(Calendar.SECOND, 0)
            nextUpdate.set(Calendar.MILLISECOND, 0)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        nextUpdate.timeInMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        nextUpdate.timeInMillis,
                        pendingIntent
                    )
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    nextUpdate.timeInMillis,
                    pendingIntent
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Schedule error", e)
        }
    }

    fun updateAppWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.prayer_widget)

        try {
            val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 100)

            // Responsive Layout Logic
            if (minHeight < 90) {
                // Level 1: Only prayers
                views.setViewVisibility(R.id.layout_widget_salawat, View.GONE)
                views.setViewVisibility(R.id.layout_widget_info, View.GONE)
            } else if (minHeight < 150) {
                // Level 2: Prayers + Salawat
                views.setViewVisibility(R.id.layout_widget_salawat, View.VISIBLE)
                views.setViewVisibility(R.id.layout_widget_info, View.GONE)
            } else if (minHeight < 220) {
                // Level 3: Prayers + Salawat + Info
                views.setViewVisibility(R.id.layout_widget_salawat, View.VISIBLE)
                views.setViewVisibility(R.id.layout_widget_info, View.VISIBLE)
            } else {
                // Level 4: Full (Header added)
                views.setViewVisibility(R.id.layout_widget_salawat, View.VISIBLE)
                views.setViewVisibility(R.id.layout_widget_info, View.VISIBLE)
            }

            val prayerRepo = com.sabah.bikhushue.data.repository.PrayerTimesRepository.getInstance(context)
            val schedule = prayerRepo.getTodayPrayersSchedule()

            val colorWhite = Color.WHITE
            val colorGold = Color.parseColor("#FEF3C7")
            val colorLabelSoft = Color.parseColor("#E6D5A7")
            val colorCurrentLabel = Color.parseColor("#A7F3D0")
            val colorUrgentText = Color.parseColor("#FFFFFF")

            // تعيين الحالة الافتراضية لجميع خلايا الجدول (خلية عادية)
            val cellMap = mapOf(
                "FAJR" to Triple(R.id.layout_fajr, R.id.tv_fajr_label, R.id.tv_fajr_time),
                "DHUHR" to Triple(R.id.layout_dhuhr, R.id.tv_dhuhr_label, R.id.tv_dhuhr_time),
                "ASR" to Triple(R.id.layout_asr, R.id.tv_asr_label, R.id.tv_asr_time),
                "MAGHRIB" to Triple(R.id.layout_maghrib, R.id.tv_maghrib_label, R.id.tv_maghrib_time),
                "ISHA" to Triple(R.id.layout_isha, R.id.tv_isha_label, R.id.tv_isha_time)
            )

            for ((_, ids) in cellMap) {
                views.setInt(ids.first, "setBackgroundResource", R.drawable.bg_widget_cell_normal)
                views.setTextColor(ids.second, colorLabelSoft)
                views.setTextColor(ids.third, colorWhite)
            }
            views.setInt(R.id.layout_sunrise, "setBackgroundResource", R.drawable.bg_widget_cell_normal)
            views.setTextColor(R.id.tv_sunrise_time, colorWhite)
            views.setTextColor(R.id.tv_next_prayer_title_label, colorGold)

            // تحديد الصلاة الحالية (آخر صلاة فرض دخل وقتها) والصلاة الفرض القادمة
            val nowMillis = System.currentTimeMillis()
            val obligatoryItems = schedule.items.filter { it.key in cellMap.keys }
            val currentPrayerKey = obligatoryItems.lastOrNull { it.adjustedTime.time <= nowMillis }?.key ?: "ISHA"

            val nextInfo = schedule.nextPrayer
            val nextObligatoryItem = obligatoryItems.firstOrNull { it.adjustedTime.time > nowMillis }
            val nextObligatoryKey = nextObligatoryItem?.key ?: "FAJR"
            val nextObligatoryDiffMillis = if (nextObligatoryItem != null) {
                (nextObligatoryItem.adjustedTime.time - nowMillis).coerceAtLeast(0L)
            } else {
                // بعد العشاء: الفجر القادم يكون بعد السحور بساعة تقريباً
                (nextInfo.diffMillis + 60L * 60L * 1000L).coerceAtLeast(0L)
            }

            // حساب درجة التدرج اللوني نحو الأحمر كلما اقترب وقت الصلاة القادمة
            val nextObligatoryBg = getNextPrayerUrgencyDrawable(nextObligatoryDiffMillis)
            val nextCardBg = getNextPrayerUrgencyDrawable(nextInfo.diffMillis)

            val timeFormatter = SimpleDateFormat("hh:mm", Locale.US)
            for (item in schedule.items) {
                val timeStr = timeFormatter.format(item.adjustedTime)
                if (item.key == "SUHOOR") {
                    views.setTextViewText(R.id.tv_sunrise_time, timeStr)
                    if (item.isNext) {
                        views.setInt(R.id.layout_sunrise, "setBackgroundResource", nextCardBg)
                        views.setTextColor(R.id.tv_sunrise_time, colorUrgentText)
                    }
                    continue
                }

                val triple = cellMap[item.key] ?: continue
                views.setTextViewText(triple.third, timeStr)

                when (item.key) {
                    nextObligatoryKey -> {
                        // خلية الصلاة القادمة: تتدرج نحو الأحمر كلما اقترب وقتها
                        views.setInt(triple.first, "setBackgroundResource", nextObligatoryBg)
                        views.setTextColor(triple.second, colorGold)
                        views.setTextColor(triple.third, colorUrgentText)
                    }
                    currentPrayerKey -> {
                        // خلية الصلاة الحالية: لون زمردي مميز وواضح
                        views.setInt(triple.first, "setBackgroundResource", R.drawable.bg_widget_cell_current)
                        views.setTextColor(triple.second, colorCurrentLabel)
                        views.setTextColor(triple.third, colorWhite)
                    }
                }
            }

            // تطبيق التدرج اللوني نفسه على خلية "الصلاة القادمة" العلوية
            views.setInt(R.id.cell_next_prayer, "setBackgroundResource", nextCardBg)

            val cityName = schedule.cityName.ifBlank { "الرياض" }
            views.setTextViewText(R.id.tv_widget_city, cityName)
            views.setTextColor(R.id.tv_widget_city, colorGold)

            val currentSalawatCount = context.getSharedPreferences("SalawatProgress", Context.MODE_PRIVATE)
                .getInt(KEY_SALAWAT_COUNT, 0)
            val currentRounds = context.getSharedPreferences("SalawatProgress", Context.MODE_PRIVATE)
                .getInt("salawat_rounds", 0)

            views.setTextViewText(R.id.tv_widget_salawat_counter, currentSalawatCount.toString())
            views.setTextColor(R.id.tv_widget_salawat_counter, colorGold)

            views.setTextViewText(R.id.tv_widget_rounds, currentRounds.toString())
            views.setTextColor(R.id.tv_widget_rounds, colorGold)

            // Clock is handled by TextClock in XML
            views.setTextColor(R.id.widget_clock, colorWhite)
            views.setTextColor(R.id.tv_motivational_msg, colorWhite)

            val nameAr = when (nextInfo.key) {
                "SUHOOR" -> "السحر"
                "FAJR" -> "الفجر"
                "DHUHR" -> "الظهر"
                "ASR" -> "العصر"
                "MAGHRIB" -> "المغرب"
                "ISHA" -> "العشاء"
                else -> nextInfo.arabicName.replace("صلاة ", "")
            }

            views.setTextViewText(R.id.tv_next_prayer_name_info, nameAr)
            views.setTextColor(R.id.tv_next_prayer_name_info, colorWhite)

            val diff = nextInfo.diffMillis
            if (diff > 0) {
                val h = TimeUnit.MILLISECONDS.toHours(diff)
                val m = (TimeUnit.MILLISECONDS.toMinutes(diff) % 60)
                views.setTextViewText(R.id.tv_remaining_time, String.format(Locale.US, "%02d:%02d", h, m))
            } else {
                views.setTextViewText(R.id.tv_remaining_time, "00:00")
            }
            val nextMins = TimeUnit.MILLISECONDS.toMinutes(diff.coerceAtLeast(0L))
            views.setTextColor(R.id.tv_remaining_time, if (nextMins <= 15L) colorWhite else colorGold)

            // Click Intents
            val providerClass = PrayerWidgetProvider::class.java
            
            val clickIntent = Intent(context, providerClass).apply {
                action = ACTION_COUNT_SALAWAT
            }
            val clickPendingIntent = PendingIntent.getBroadcast(
                context,
                1,
                clickIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            // Making the entire root clickable for counting!
            views.setOnClickPendingIntent(R.id.widget_root, clickPendingIntent)

            val appIntent = Intent(context, providerClass).apply { 
                action = ACTION_OPEN_APP 
            }
            val appPendingIntent = PendingIntent.getBroadcast(
                context,
                2,
                appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            // Element that opens the app instead of counting
            views.setOnClickPendingIntent(R.id.view_center_open_app, appPendingIntent)

            val resetIntent = Intent(context, providerClass).apply {
                action = ACTION_RESET_SALAWAT
            }
            val resetPendingIntent = PendingIntent.getBroadcast(
                context,
                3,
                resetIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setOnClickPendingIntent(R.id.iv_widget_reset, resetPendingIntent)
            val sampledBg = com.sabah.bikhushue.utils.BitmapUtils.decodeSampledBitmapFromResource(context.resources, R.drawable.rfrf, 200, 110)
            if (sampledBg != null) {
                views.setImageViewBitmap(R.id.iv_widget_bg_mosque, sampledBg)
            } else {
                views.setImageViewResource(R.id.iv_widget_bg_mosque, R.drawable.rfrf)
            }

        } catch (e: Exception) {
            Log.e(TAG, "Update error", e)
            views.setTextViewText(R.id.tv_motivational_msg, "افتح التطبيق لتحديث المواقيت")
        }

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }

    /**
     * يُرجع خلفية خلية الصلاة القادمة بدرجة تدرج لوني نحو الأحمر كلما اقترب وقت الأذان:
     * > 60 د (ذهبي دافئ) ← 31-60 د (برتقالي) ← 16-30 د (برتقالي محمرّ) ← 6-15 د (أحمر قرمزي) ← ≤ 5 د (أحمر ساطع)
     */
    private fun getNextPrayerUrgencyDrawable(diffMillis: Long): Int {
        val mins = TimeUnit.MILLISECONDS.toMinutes(diffMillis.coerceAtLeast(0L))
        return when {
            mins <= 5L -> R.drawable.bg_widget_cell_next_5
            mins <= 15L -> R.drawable.bg_widget_cell_next_4
            mins <= 30L -> R.drawable.bg_widget_cell_next_3
            mins <= 60L -> R.drawable.bg_widget_cell_next_2
            else -> R.drawable.bg_widget_cell_next_1
        }
    }

    private fun getCalcMethodParameters(index: Int): com.batoulapps.adhan.CalculationParameters {
        return when (index) {
            0 -> CalculationMethod.UMM_AL_QURA.parameters
            1 -> CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters
            2 -> CalculationMethod.EGYPTIAN.parameters
            3 -> CalculationMethod.KARACHI.parameters
            4 -> CalculationMethod.NORTH_AMERICA.parameters
            5 -> CalculationMethod.DUBAI.parameters
            6 -> CalculationMethod.QATAR.parameters
            7 -> CalculationMethod.KUWAIT.parameters
            8 -> CalculationMethod.SINGAPORE.parameters
            9 -> CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters
            10 -> {
                val params = CalculationMethod.OTHER.parameters
                params.fajrAngle = 17.7
                params.ishaAngle = 14.0
                params
            }
            else -> CalculationMethod.UMM_AL_QURA.parameters
        }
    }
}
