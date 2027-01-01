package com.sabah.bikhushue.utils

import android.app.ActivityManager
import android.content.Context
import android.content.res.Configuration
import com.sabah.bikhushue.AppPreferences
import com.sabah.bikhushue.QuranAdapter

enum class DeviceProfile {
    PHONE,
    CAR_LITE,
    TV
}

/**
 * مساعد تحديد ملف تعريف الجهاز بذكاء دون التأثير إطلاقاً على بنية وميزات الهاتف:
 * - على الهاتف والتابلت: الوضع الكامل (PHONE) بكافة الميزات دون أي نقص.
 * - على شاشة السيارة: وضع السيارة الخفيف (CAR_LITE) بأزرار ضخمة للقيادة الآمنة وتوفير المساحة والعتاد.
 * - على التلفاز: وضع التلفاز (TV) مع مراعاة قلة المساحة.
 * يدعم أيضاً التفعيل اليدوي لوضع السيارة لأن بعض شاشات السيارات تُعرّف نفسها كتابلت.
 */
object DeviceProfileHelper {

    private const val PREF_DEVICE_MODE = "device_profile_mode" // "auto", "phone", "car_lite"

    fun getSavedMode(context: Context): String {
        return AppPreferences.app(context).getString(PREF_DEVICE_MODE, "auto") ?: "auto"
    }

    fun setSavedMode(context: Context, mode: String) {
        AppPreferences.app(context).edit().putString(PREF_DEVICE_MODE, mode).apply()
    }

    fun resolveProfile(context: Context): DeviceProfile {
        when (getSavedMode(context)) {
            "phone" -> return DeviceProfile.PHONE
            "car_lite" -> return DeviceProfile.CAR_LITE
        }
        return when {
            QuranAdapter.isCarHeadUnit(context) -> DeviceProfile.CAR_LITE
            QuranAdapter.isTelevisionDevice(context) -> DeviceProfile.TV
            else -> DeviceProfile.PHONE
        }
    }

    fun isConstrainedStorageDevice(context: Context): Boolean {
        val profile = resolveProfile(context)
        if (profile == DeviceProfile.CAR_LITE || profile == DeviceProfile.TV) return true
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val cfg = context.resources.configuration
        val isWideLandscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE && cfg.screenWidthDp >= 600
        return (am?.isLowRamDevice == true) || isWideLandscape
    }
}
