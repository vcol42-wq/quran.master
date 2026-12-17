package com.sabah.bikhushue

import android.content.Context
import android.content.SharedPreferences
import com.sabah.bikhushue.data.repository.SettingsRepository

/**
 * نقطة الوصول الموحدة لتفضيلات التطبيق غير الحساسة ومستودع الإعدادات.
 *
 * تبقى أسماء الملفات الحالية كما هي حتى لا تتأثر بيانات المستخدمين في الإصدارات السابقة.
 */
object AppPreferences {
    private const val APP = "app"
    private const val TASBIH_CORE = "TasbihCore"
    private const val SALAWAT_PROGRESS = "SalawatProgress"
    private const val AZKAR_PROGRESS = "AzkarProgress"

    fun getRepository(context: Context): SettingsRepository =
        SettingsRepository.getInstance(context)

    fun app(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(APP, Context.MODE_PRIVATE)

    fun tasbihCore(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(TASBIH_CORE, Context.MODE_PRIVATE)

    fun salawatProgress(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(SALAWAT_PROGRESS, Context.MODE_PRIVATE)

    fun azkarProgress(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(AZKAR_PROGRESS, Context.MODE_PRIVATE)
}

