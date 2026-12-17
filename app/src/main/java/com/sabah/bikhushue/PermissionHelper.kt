package com.sabah.bikhushue

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object PermissionHelper {

    const val PREFS_NAME = "permission_prefs"
    const val KEY_DENIED_NOTIFICATIONS = "denied_notifications"
    const val KEY_DENIED_LOCATION = "denied_location"
    const val KEY_DENIED_EXACT_ALARM = "denied_exact_alarm"
    const val KEY_DENIED_AUDIO = "denied_audio"

    fun isAudioPermissionGranted(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    fun isNotificationPermissionGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isLocationPermissionGranted(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            alarmManager?.canScheduleExactAlarms() ?: true
        } else {
            true
        }
    }

    fun isPermissionDenied(context: Context, key: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(key, false)
    }

    fun setPermissionDenied(context: Context, key: String, denied: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(key, denied).apply()
    }

    /**
     * طلب إذن الإشعارات في لحظة الحاجة مع حوار توضيحي بالعربية وزر "ليس الآن"
     */
    fun requestNotificationPermission(
        activity: Activity,
        requestCode: Int = 101,
        forceShow: Boolean = false,
        onGranted: () -> Unit = {},
        onDismissed: () -> Unit = {}
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onGranted()
            return
        }

        if (isNotificationPermissionGranted(activity)) {
            onGranted()
            return
        }

        if (!forceShow && isPermissionDenied(activity, KEY_DENIED_NOTIFICATIONS)) {
            onDismissed()
            return
        }

        MaterialAlertDialogBuilder(activity)
            .setTitle("إذن الإشعارات والتنبيهات 🔔")
            .setMessage("لتنبيهك بدخول أوقات الصلاة وتشغيل صوت الأذان والتذكير بالأذكار، يحتاج التطبيق إلى إذن إرسال الإشعارات.")
            .setPositiveButton("متابعة") { dialog, _ ->
                dialog.dismiss()
                setPermissionDenied(activity, KEY_DENIED_NOTIFICATIONS, false)
                ActivityCompat.requestPermissions(
                    activity,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    requestCode
                )
            }
            .setNegativeButton("ليس الآن") { dialog, _ ->
                setPermissionDenied(activity, KEY_DENIED_NOTIFICATIONS, true)
                dialog.dismiss()
                onDismissed()
            }
            .setCancelable(true)
            .setOnCancelListener {
                setPermissionDenied(activity, KEY_DENIED_NOTIFICATIONS, true)
                onDismissed()
            }
            .show()
    }

    /**
     * طلب إذن الموقع في لحظة الحاجة مع حوار توضيحي بالعربية وزر "ليس الآن"
     */
    fun requestLocationPermission(
        activity: Activity,
        requestCode: Int = 100,
        forceShow: Boolean = false,
        onGranted: () -> Unit = {},
        onDismissed: () -> Unit = {}
    ) {
        if (isLocationPermissionGranted(activity)) {
            onGranted()
            return
        }

        if (!forceShow && isPermissionDenied(activity, KEY_DENIED_LOCATION)) {
            onDismissed()
            return
        }

        MaterialAlertDialogBuilder(activity)
            .setTitle("إذن تحديد الموقع 📍")
            .setMessage("لتحديد مدينتك وحساب مواقيت الصلاة واتجاه القبلة بدقة متناهية، يحتاج التطبيق إلى إذن الوصول إلى موقعك الجغرافي.")
            .setPositiveButton("متابعة") { dialog, _ ->
                dialog.dismiss()
                setPermissionDenied(activity, KEY_DENIED_LOCATION, false)
                ActivityCompat.requestPermissions(
                    activity,
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    requestCode
                )
            }
            .setNegativeButton("ليس الآن") { dialog, _ ->
                setPermissionDenied(activity, KEY_DENIED_LOCATION, true)
                dialog.dismiss()
                onDismissed()
            }
            .setCancelable(true)
            .setOnCancelListener {
                setPermissionDenied(activity, KEY_DENIED_LOCATION, true)
                onDismissed()
            }
            .show()
    }

    /**
     * طلب إذن المنبه الدقيق في لحظة الحاجة مع حوار توضيحي بالعربية وزر "ليس الآن"
     */
    fun requestExactAlarmPermission(
        activity: Activity,
        forceShow: Boolean = false,
        onDismissed: () -> Unit = {}
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return
        }

        if (canScheduleExactAlarms(activity)) {
            return
        }

        if (!forceShow && isPermissionDenied(activity, KEY_DENIED_EXACT_ALARM)) {
            onDismissed()
            return
        }

        MaterialAlertDialogBuilder(activity)
            .setTitle("إذن المنبه الدقيق ⏰")
            .setMessage("لضمان إطلاق تنبيه الأذان في وقته المحدد بالدقيقة والثانية حتى عند قفل الشاشة، يرجى تفعيل إذن المنبهات الدقيقة في النظام.")
            .setPositiveButton("متابعة") { dialog, _ ->
                dialog.dismiss()
                setPermissionDenied(activity, KEY_DENIED_EXACT_ALARM, false)
                try {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    activity.startActivity(intent)
                } catch (_: Exception) {}
            }
            .setNegativeButton("ليس الآن") { dialog, _ ->
                setPermissionDenied(activity, KEY_DENIED_EXACT_ALARM, true)
                dialog.dismiss()
                onDismissed()
            }
            .setCancelable(true)
            .setOnCancelListener {
                setPermissionDenied(activity, KEY_DENIED_EXACT_ALARM, true)
                onDismissed()
            }
            .show()
    }

    /**
     * طلب إذن الميكروفون في لحظة الحاجة للتسميع الصوتي والمحفظ الآلي
     */
    fun requestAudioPermission(
        activity: Activity,
        requestCode: Int = 102,
        forceShow: Boolean = false,
        onGranted: () -> Unit = {},
        onDismissed: () -> Unit = {}
    ) {
        if (isAudioPermissionGranted(activity)) {
            onGranted()
            return
        }

        if (!forceShow && isPermissionDenied(activity, KEY_DENIED_AUDIO)) {
            onDismissed()
            return
        }

        MaterialAlertDialogBuilder(activity)
            .setTitle("إذن الميكروفون للتسميع الصوتي 🎙️")
            .setMessage("لتمكين ميزة التسميع الذكي والمباشر والتعرف على تلاوتك وتتبعها كلمة بكلمة، يحتاج التطبيق إلى إذن استخدام الميكروفون.")
            .setPositiveButton("متابعة") { dialog, _ ->
                dialog.dismiss()
                setPermissionDenied(activity, KEY_DENIED_AUDIO, false)
                ActivityCompat.requestPermissions(
                    activity,
                    arrayOf(Manifest.permission.RECORD_AUDIO),
                    requestCode
                )
            }
            .setNegativeButton("ليس الآن") { dialog, _ ->
                setPermissionDenied(activity, KEY_DENIED_AUDIO, true)
                dialog.dismiss()
                onDismissed()
            }
            .setCancelable(true)
            .setOnCancelListener {
                setPermissionDenied(activity, KEY_DENIED_AUDIO, true)
                onDismissed()
            }
            .show()
    }
}
