package com.sabah.bikhushue.data.repository

import android.content.Context
import android.content.SharedPreferences

/**
 * مستودع موحد لإدارة جميع إعدادات وتفضيلات التطبيق (SharedPreferences).
 * يحافظ على نفس أسماء الملفات والمفاتيح السابقة لضمان عدم ضياع بيانات المستخدمين.
 */
class SettingsRepository(context: Context) {

    private val appContext = context.applicationContext

    // SharedPreferences instances
    private val appPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREF_APP, Context.MODE_PRIVATE)
    }

    private val tasbihCorePrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREF_TASBIH_CORE, Context.MODE_PRIVATE)
    }

    private val athanOffsetsPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREF_ATHAN_OFFSETS, Context.MODE_PRIVATE)
    }

    private val salawatPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREF_SALAWAT, Context.MODE_PRIVATE)
    }

    private val azkarPrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREF_AZKAR, Context.MODE_PRIVATE)
    }

    private val athanStatePrefs: SharedPreferences by lazy {
        appContext.getSharedPreferences(PREF_ATHAN_STATE, Context.MODE_PRIVATE)
    }

    companion object {
        private const val PREF_APP = "app"
        private const val PREF_TASBIH_CORE = "TasbihCore"
        private const val PREF_ATHAN_OFFSETS = "AthanOffsets"
        private const val PREF_SALAWAT = "SalawatProgress"
        private const val PREF_AZKAR = "AzkarProgress"
        private const val PREF_ATHAN_STATE = "AthanState"

        val PRAYER_NAMES = listOf("SUHOOR", "FAJR", "DHUHR", "ASR", "MAGHRIB", "ISHA")

        @Volatile
        private var INSTANCE: SettingsRepository? = null

        fun getInstance(context: Context): SettingsRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SettingsRepository(context).also { INSTANCE = it }
            }
        }
    }

    // =========================================================================
    // 1. إعدادات الأذان والمواقيت (Prayer Settings)
    // =========================================================================

    data class PrayerSettings(
        val latitude: Double,
        val longitude: Double,
        val cityName: String,
        val regionName: String,
        val calcMethodIndex: Int,
        val isSoundEnabled: Boolean,
        val soundUri: String,
        val soundTitle: String,
        val prayerSoundToggles: Map<String, Boolean>,
        val prayerOffsets: Map<String, Int>,
        val globalOffset: Int,
        val jafariShowAsrIsha: Boolean = false
    )

    fun getPrayerSettings(): PrayerSettings {
        var lat = appPrefs.getFloat("athan_latitude", 0.0f).toDouble()
        var lon = appPrefs.getFloat("athan_longitude", 0.0f).toDouble()

        if (lat == 0.0 && lon == 0.0) {
            lat = tasbihCorePrefs.getFloat("location_lat", 24.7136f).toDouble()
            lon = tasbihCorePrefs.getFloat("location_lon", 46.6753f).toDouble()
        }
        if (lat == 0.0 && lon == 0.0) {
            lat = 24.7136
            lon = 46.6753
        }

        val cityName = appPrefs.getString("athan_city_name", "الرياض") ?: "الرياض"
        val regionName = appPrefs.getString("athan_region_name", "Asia/Riyadh") ?: "Asia/Riyadh"

        var calcMethod = appPrefs.getInt("athan_calc_method", -1)
        if (calcMethod == -1) {
            calcMethod = tasbihCorePrefs.getInt("calculation_method", 0)
        }
        if (calcMethod !in PrayerTimesRepository.CALCULATION_METHOD_NAMES.indices) {
            calcMethod = 0
        }

        val isSoundEnabled = appPrefs.getBoolean("athan_sound_enabled", true)
        val soundUri = appPrefs.getString("athan_sound_uri", "default") ?: "default"
        val soundTitle = appPrefs.getString("athan_sound_title", "صوت الأذان الافتراضي (المدمج)") ?: "صوت الأذان الافتراضي (المدمج)"
        val globalOffset = appPrefs.getInt("athan_global_offset", 0)

        val soundToggles = mutableMapOf<String, Boolean>()
        val offsets = mutableMapOf<String, Int>()

        val isJafari = PrayerTimesRepository.isJafariMethod(calcMethod)
        val jafariShowAsrIsha = appPrefs.getBoolean("jafari_show_asr_isha", false)
        for (prayer in PRAYER_NAMES) {
            // وقت السحر مكتوم افتراضياً؛ والعصر والعشاء مكتومتان افتراضياً عند القياس الجعفري
            val defaultEnabled = when {
                prayer == "SUHOOR" -> false
                isJafari && (prayer == "ASR" || prayer == "ISHA") -> false
                else -> true
            }
            soundToggles[prayer] = appPrefs.getBoolean("athan_sound_enabled_$prayer", defaultEnabled)
            
            val offset = if (athanOffsetsPrefs.contains("offset_$prayer")) {
                athanOffsetsPrefs.getInt("offset_$prayer", 0)
            } else {
                tasbihCorePrefs.getInt("offset_$prayer", 0)
            }
            offsets[prayer] = offset
        }

        return PrayerSettings(
            latitude = lat,
            longitude = lon,
            cityName = cityName,
            regionName = regionName,
            calcMethodIndex = calcMethod,
            isSoundEnabled = isSoundEnabled,
            soundUri = soundUri,
            soundTitle = soundTitle,
            prayerSoundToggles = soundToggles,
            prayerOffsets = offsets,
            globalOffset = globalOffset,
            jafariShowAsrIsha = jafariShowAsrIsha
        )
    }

    fun saveLocation(latitude: Double, longitude: Double, cityName: String, regionName: String) {
        appPrefs.edit()
            .putFloat("athan_latitude", latitude.toFloat())
            .putFloat("athan_longitude", longitude.toFloat())
            .putString("athan_city_name", cityName)
            .putString("athan_region_name", regionName)
            .apply()

        tasbihCorePrefs.edit()
            .putFloat("location_lat", latitude.toFloat())
            .putFloat("location_lon", longitude.toFloat())
            .apply()
    }

    fun saveCalculationMethod(index: Int) {
        val oldIndex = appPrefs.getInt("athan_calc_method", tasbihCorePrefs.getInt("calculation_method", 0))
        val editor = appPrefs.edit()
            .putInt("athan_calc_method", index)

        val isNewJafari = PrayerTimesRepository.isJafariMethod(index)
        val wasOldJafari = PrayerTimesRepository.isJafariMethod(oldIndex)

        if (isNewJafari && !wasOldJafari) {
            // عند اختيار القياس الجعفري: كتم وإخفاء العصر والعشاء افتراضياً + اعتماد الأذان الجعفري الافتراضي
            editor.putBoolean("athan_sound_enabled_ASR", false)
            editor.putBoolean("athan_sound_enabled_ISHA", false)
            editor.putBoolean("jafari_show_asr_isha", false)
            editor.putString("athan_sound_uri", com.sabah.bikhushue.utils.AthanCloudManager.JAFARI_DEFAULT_URI)
            editor.putString("athan_sound_title", com.sabah.bikhushue.utils.AthanCloudManager.getDefaultJafariAthan().title)
        } else if (!isNewJafari && wasOldJafari) {
            // عند العودة لأي مذهب آخر: إعادة تفعيل العصر والعشاء وإزالة أي أذان جعفري تماماً
            editor.putBoolean("athan_sound_enabled_ASR", true)
            editor.putBoolean("athan_sound_enabled_ISHA", true)
            val currentUri = appPrefs.getString("athan_sound_uri", "default")
            if (com.sabah.bikhushue.utils.AthanCloudManager.isJafariAthanUri(currentUri)) {
                editor.putString("athan_sound_uri", "default")
                editor.putString("athan_sound_title", "صوت الأذان الافتراضي (المدمج)")
            }
        }
        editor.apply()
        tasbihCorePrefs.edit().putInt("calculation_method", index).apply()
    }

    fun saveJafariShowAsrIsha(show: Boolean) {
        appPrefs.edit()
            .putBoolean("jafari_show_asr_isha", show)
            .apply()
    }

    fun saveGlobalSoundEnabled(enabled: Boolean) {
        appPrefs.edit().putBoolean("athan_sound_enabled", enabled).apply()
    }

    fun savePrayerSoundEnabled(prayer: String, enabled: Boolean) {
        appPrefs.edit().putBoolean("athan_sound_enabled_$prayer", enabled).apply()
    }

    fun saveSoundUri(uri: String, title: String? = null) {
        val editor = appPrefs.edit().putString("athan_sound_uri", uri)
        if (title != null) {
            editor.putString("athan_sound_title", title)
        }
        editor.apply()
    }

    fun savePrayerOffset(prayer: String, offsetMinutes: Int) {
        tasbihCorePrefs.edit().putInt("offset_$prayer", offsetMinutes).apply()
        athanOffsetsPrefs.edit().putInt("offset_$prayer", offsetMinutes).apply()
    }

    fun saveGlobalOffset(offsetMinutes: Int) {
        appPrefs.edit().putInt("athan_global_offset", offsetMinutes).apply()
    }

    fun getLastAthanTriggerTime(): Long = athanStatePrefs.getLong("last_trigger_time", 0)
    fun getLastAthanTriggerPrayer(): String = athanStatePrefs.getString("last_trigger_prayer", "") ?: ""
    fun saveLastAthanTrigger(prayer: String, time: Long) {
        athanStatePrefs.edit()
            .putString("last_trigger_prayer", prayer)
            .putLong("last_trigger_time", time)
            .apply()
    }

    // =========================================================================
    // 2. إعدادات المصحف والتلاوة (Quran Settings)
    // =========================================================================

    data class QuranSettings(
        val lastPage: Int,
        val lastOffset: Int,
        val reviewMode: Int,
        val separatorType: String,
        val showHizb: Boolean,
        val showManzil: Boolean,
        val translationLang: String,
        val fontSize: Int,
        val isTajweedEnabled: Boolean
    )

    fun getQuranSettings(): QuranSettings {
        return QuranSettings(
            lastPage = appPrefs.getInt("last_page", 0),
            lastOffset = appPrefs.getInt("last_offset", 0),
            reviewMode = appPrefs.getInt("review_mode", 0),
            separatorType = appPrefs.getString("separator_type", "PAGE") ?: "PAGE",
            showHizb = appPrefs.getBoolean("show_hizb", false),
            showManzil = appPrefs.getBoolean("show_manzil", false),
            translationLang = appPrefs.getString("translation_lang", "none") ?: "none",
            fontSize = appPrefs.getInt("font_size_quran", 22),
            isTajweedEnabled = appPrefs.getBoolean("is_tajweed_enabled", true)
        )
    }

    fun saveLastReadingPosition(page: Int, offset: Int) {
        appPrefs.edit()
            .putInt("last_page", page)
            .putInt("last_offset", offset)
            .apply()
    }

    fun saveReviewMode(mode: Int) {
        appPrefs.edit().putInt("review_mode", mode).apply()
    }

    fun saveSeparatorType(type: String) {
        appPrefs.edit().putString("separator_type", type).apply()
    }

    fun saveShowHizb(show: Boolean) {
        appPrefs.edit().putBoolean("show_hizb", show).apply()
    }

    fun saveShowManzil(show: Boolean) {
        appPrefs.edit().putBoolean("show_manzil", show).apply()
    }

    fun saveTranslationLang(lang: String) {
        appPrefs.edit().putString("translation_lang", lang).apply()
    }

    fun saveFontSize(size: Int) {
        appPrefs.edit().putInt("font_size_quran", size).apply()
    }

    fun saveTajweedEnabled(enabled: Boolean) {
        appPrefs.edit().putBoolean("is_tajweed_enabled", enabled).apply()
    }

    fun isKeepScreenOnDuringReading(): Boolean = appPrefs.getBoolean("keep_screen_on_reading", true)

    fun setKeepScreenOnDuringReading(enabled: Boolean) {
        appPrefs.edit().putBoolean("keep_screen_on_reading", enabled).apply()
    }

    // =========================================================================
    // 3. إعدادات السمة والألوان (Theme Settings)
    // =========================================================================

    data class ThemeSettings(
        val bgColor: String,
        val txtColor: String,
        val barColor: String
    )

    fun getThemeSettings(): ThemeSettings {
        return ThemeSettings(
            bgColor = appPrefs.getString("bg_color", "#FAF8F5") ?: "#FAF8F5",
            txtColor = appPrefs.getString("txt_color", "#3D2B1F") ?: "#3D2B1F",
            barColor = appPrefs.getString("bar_color", "#E6DCC8") ?: "#E6DCC8"
        )
    }

    fun saveThemeSettings(bg: String, txt: String, bar: String) {
        appPrefs.edit()
            .putString("bg_color", bg)
            .putString("txt_color", txt)
            .putString("bar_color", bar)
            .apply()
    }

    // =========================================================================
    // 4. إعدادات التسبيح والأذكار (Tasbeeh & Azkar Settings)
    // =========================================================================

    fun getSalawatCount(): Int = salawatPrefs.getInt("current_salawat_count", 0)
    fun getSalawatRounds(): Int = salawatPrefs.getInt("current_rounds", 0)
    fun saveSalawatProgress(count: Int, rounds: Int) {
        salawatPrefs.edit()
            .putInt("current_salawat_count", count)
            .putInt("current_rounds", rounds)
            .apply()
    }

    fun getIstighfarCount(): Int = salawatPrefs.getInt("istighfar_count", 0)
    fun getIstighfarRounds(): Int = salawatPrefs.getInt("istighfar_rounds", 0)
    fun saveIstighfarProgress(count: Int, rounds: Int) {
        salawatPrefs.edit()
            .putInt("istighfar_count", count)
            .putInt("istighfar_rounds", rounds)
            .apply()
    }

    // =========================================================================
    // 5. التفضيلات العامة للتطبيق (General App Settings)
    // =========================================================================

    fun isFirstTimeApp(): Boolean = appPrefs.getBoolean("is_first_time_app", true)
    fun setFirstTimeApp(value: Boolean) {
        appPrefs.edit().putBoolean("is_first_time_app", value).apply()
    }

    fun isDbAnfalFixCopied(): Boolean = appPrefs.getBoolean("db_v8_anfal_fix_copied", false)
    fun setDbAnfalFixCopied(value: Boolean) {
        appPrefs.edit().putBoolean("db_v8_anfal_fix_copied", value).apply()
    }

    fun isAzkarReminderEnabled(type: String): Boolean {
        return appPrefs.getBoolean("azkar_reminder_$type", true)
    }

    fun setAzkarReminderEnabled(type: String, enabled: Boolean) {
        appPrefs.edit().putBoolean("azkar_reminder_$type", enabled).apply()
    }

    fun hasSeenOnboarding(): Boolean = appPrefs.getBoolean("has_seen_onboarding_guide", false)
    fun setHasSeenOnboarding(value: Boolean) {
        appPrefs.edit().putBoolean("has_seen_onboarding_guide", value).apply()
    }

    fun getHomeStyle(): String {
        return appPrefs.getString("home_ui_style", "cards") ?: "cards"
    }

    fun setHomeStyle(style: String) {
        appPrefs.edit().putString("home_ui_style", style).apply()
    }
}
