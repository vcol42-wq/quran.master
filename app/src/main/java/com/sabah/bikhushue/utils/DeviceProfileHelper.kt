package com.sabah.bikhushue.utils

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import com.sabah.bikhushue.AppPreferences
import com.sabah.bikhushue.QuranAdapter

enum class DeviceProfile {
    PHONE,
    CAR_LITE,
    TV,
    WATCH_LITE
}

/**
 * مساعد تحديد ملف تعريف الجهاز بذكاء دون التأثير إطلاقاً على بنية وميزات الهاتف:
 * - على الهاتف والتابلت: الوضع الكامل (PHONE) بكافة الميزات دون أي نقص.
 * - على شاشة السيارة: وضع السيارة الخفيف (CAR_LITE) بأزرار ضخمة للقيادة الآمنة وتوفير المساحة والعتاد.
 * - على التلفاز: وضع التلفاز (TV) مع مراعاة قلة المساحة.
 * - على الساعات الذكية والشاشات فائقة الصغر (< 260dp): وضع الساعة المصغّر (WATCH_LITE).
 */
object DeviceProfileHelper {

    private const val PREF_DEVICE_MODE = "device_profile_mode" // "auto", "phone", "car_lite", "watch_lite"

    fun getSavedMode(context: Context): String {
        return AppPreferences.app(context).getString(PREF_DEVICE_MODE, "auto") ?: "auto"
    }

    fun setSavedMode(context: Context, mode: String) {
        AppPreferences.app(context).edit().putString(PREF_DEVICE_MODE, mode).apply()
    }

    fun isWatchDevice(context: Context): Boolean {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isWatchUi = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_WATCH
        val hasWatchFeature = context.packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)
        val tinyScreen = context.resources.configuration.smallestScreenWidthDp in 1..259
        return isWatchUi || hasWatchFeature || tinyScreen
    }

    fun resolveProfile(context: Context): DeviceProfile {
        when (getSavedMode(context)) {
            "phone" -> return DeviceProfile.PHONE
            "car_lite" -> return DeviceProfile.CAR_LITE
            "watch_lite" -> return DeviceProfile.WATCH_LITE
        }
        return when {
            isWatchDevice(context) -> DeviceProfile.WATCH_LITE
            QuranAdapter.isCarHeadUnit(context) -> DeviceProfile.CAR_LITE
            QuranAdapter.isTelevisionDevice(context) -> DeviceProfile.TV
            else -> DeviceProfile.PHONE
        }
    }

    fun isConstrainedStorageDevice(context: Context): Boolean {
        val profile = resolveProfile(context)
        if (profile == DeviceProfile.CAR_LITE || profile == DeviceProfile.TV || profile == DeviceProfile.WATCH_LITE) return true
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val cfg = context.resources.configuration
        val isWideLandscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE && cfg.screenWidthDp >= 600
        return (am?.isLowRamDevice == true) || isWideLandscape
    }
}
