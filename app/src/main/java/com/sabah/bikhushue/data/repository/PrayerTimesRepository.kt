package com.sabah.bikhushue.data.repository

import android.content.Context
import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.CalculationParameters
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.Prayer
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import com.sabah.bikhushue.AlarmScheduler
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * مستودع حساب مواقيت الصلاة، العد التنازلي، التواريخ الهجرية/الميلادية، والقبلة.
 */
class PrayerTimesRepository(private val context: Context) {

    private val settingsRepo: SettingsRepository = SettingsRepository.getInstance(context)

    companion object {
        val PRAYER_KEYS = listOf("SUHOOR", "FAJR", "DHUHR", "ASR", "MAGHRIB", "ISHA")

        val CALCULATION_METHOD_NAMES = arrayOf(
            "جامعة أم القرى (مكة المكرمة)",
            "رابطة العالم الإسلامي",
            "الهيئة العامة المصرية للمساحة",
            "جامعة العلوم الإسلامية بكراتشي",
            "الجمعية الإسلامية لأمريكا الشمالية (ISNA)",
            "دبي",
            "قطر",
            "الكويت",
            "سنغافورة",
            "تركيا (رئاسة الشؤون الدينية)",
            "القياس حسب المذهب الجعفري"
        )

        const val METHOD_JAFARI = 10

        fun isJafariMethod(methodIdx: Int): Boolean = (methodIdx == METHOD_JAFARI)

        fun getPrayerArabicName(key: String): String {
            return when (key.uppercase()) {
                "SUHOOR" -> "السحور"
                "FAJR" -> "صلاة الفجر"
                "DHUHR" -> "صلاة الظهر"
                "ASR" -> "صلاة العصر"
                "MAGHRIB" -> "صلاة المغرب"
                "ISHA" -> "صلاة العشاء"
                else -> "الصلاة"
            }
        }

        @Volatile
        private var INSTANCE: PrayerTimesRepository? = null

        fun getInstance(context: Context): PrayerTimesRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: PrayerTimesRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    data class PrayerTimeItem(
        val key: String,
        val arabicName: String,
        val adjustedTime: Date,
        val formattedTime: String,
        val isNext: Boolean,
        val isSoundEnabled: Boolean,
        val offsetMinutes: Int
    )

    data class NextPrayerInfo(
        val key: String,
        val arabicName: String,
        val targetTime: Date?,
        val formattedTime: String,
        val diffMillis: Long,
        val countdownText: String,
        val isNow: Boolean
    )

    data class TodayPrayersSchedule(
        val items: List<PrayerTimeItem>,
        val nextPrayer: NextPrayerInfo,
        val cityName: String,
        val regionName: String,
        val gregorianDate: String,
        val hijriDate: String
    )

    fun getCalculationParameters(methodIdx: Int): CalculationParameters {
        val method = when (methodIdx) {
            0 -> CalculationMethod.UMM_AL_QURA
            1 -> CalculationMethod.MUSLIM_WORLD_LEAGUE
            2 -> CalculationMethod.EGYPTIAN
            3 -> CalculationMethod.KARACHI
            4 -> CalculationMethod.NORTH_AMERICA
            5 -> CalculationMethod.DUBAI
            6 -> CalculationMethod.QATAR
            7 -> CalculationMethod.KUWAIT
            8 -> CalculationMethod.SINGAPORE
            9 -> CalculationMethod.MOON_SIGHTING_COMMITTEE
            METHOD_JAFARI -> CalculationMethod.OTHER
            else -> CalculationMethod.UMM_AL_QURA
        }
        return method.parameters.apply {
            if (methodIdx == METHOD_JAFARI) {
                // القياس الفلكي المعتمد في المذهب الجعفري (الفجر 16°، المغرب 4°، العشاء 14°)
                fajrAngle = 16.0
                ishaAngle = 14.0
            }
            madhab = Madhab.SHAFI
        }
    }

    /**
     * يحسب الفارق الزمني الفلكي بين الغروب الظاهري (-0.833°) وانخفاض الشمس (4°)
     * لحساب وقت المغرب الدقيق وفق القياس الجعفري.
     */
    private fun computeMaghribDepressionDeltaMs(date: Date, latitude: Double, depressionDeg: Double = 4.0): Long {
        val cal = Calendar.getInstance().apply { time = date }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val declDeg = -23.44 * cos(Math.toRadians(360.0 / 365.0 * (dayOfYear + 10)))
        val latRad = Math.toRadians(latitude)
        val decRad = Math.toRadians(declDeg)

        fun hourAngleDeg(altDeg: Double): Double? {
            val cosH = (sin(Math.toRadians(altDeg)) - sin(latRad) * sin(decRad)) /
                (cos(latRad) * cos(decRad))
            if (cosH < -1.0 || cosH > 1.0) return null
            return Math.toDegrees(kotlin.math.acos(cosH))
        }

        val hSunset = hourAngleDeg(-0.833) ?: return 15L * 60L * 1000L
        val hMaghrib = hourAngleDeg(-depressionDeg) ?: return 15L * 60L * 1000L
        val deltaMinutes = (hMaghrib - hSunset) * 4.0
        return (deltaMinutes * 60.0 * 1000.0).toLong().coerceIn(8L * 60L * 1000L, 35L * 60L * 1000L)
    }

    fun getAdjustedMaghribBaseTime(
        prayerTimes: PrayerTimes,
        date: Date,
        latitude: Double,
        methodIdx: Int
    ): Date? {
        val base = prayerTimes.maghrib ?: return null
        return if (isJafariMethod(methodIdx)) {
            Date(base.time + computeMaghribDepressionDeltaMs(date, latitude, 4.0))
        } else {
            base
        }
    }


    fun getTodayPrayersSchedule(): TodayPrayersSchedule {
        val settings = settingsRepo.getPrayerSettings()
        val coordinates = Coordinates(settings.latitude, settings.longitude)
        val params = getCalculationParameters(settings.calcMethodIndex)

        val now = Calendar.getInstance()
        val todayComponents = DateComponents.from(now.time)
        val prayerTimes = PrayerTimes(coordinates, todayComponents, params)

        fun adjust(d: Date?, key: String): Date? {
            if (d == null) return null
            val off = settings.prayerOffsets[key] ?: 0
            return Date(d.time + ((off + settings.globalOffset) * 60 * 1000L))
        }

        fun computeSuhoor(fajrDate: Date?): Date? {
            val adjFajr = adjust(fajrDate, "FAJR") ?: return null
            val suhoorOff = settings.prayerOffsets["SUHOOR"] ?: 0
            return Date(adjFajr.time - (60 * 60 * 1000L) + (suhoorOff * 60 * 1000L))
        }

        val maghribBase = getAdjustedMaghribBaseTime(prayerTimes, now.time, settings.latitude, settings.calcMethodIndex)
        val adjustedPrayers = listOf(
            "SUHOOR" to (computeSuhoor(prayerTimes.fajr) ?: Date()),
            "FAJR" to (adjust(prayerTimes.fajr, "FAJR") ?: Date()),
            "DHUHR" to (adjust(prayerTimes.dhuhr, "DHUHR") ?: Date()),
            "ASR" to (adjust(prayerTimes.asr, "ASR") ?: Date()),
            "MAGHRIB" to (adjust(maghribBase, "MAGHRIB") ?: Date()),
            "ISHA" to (adjust(prayerTimes.isha, "ISHA") ?: Date())
        )

        val nowMillis = System.currentTimeMillis()
        val hideAsrIsha = isJafariMethod(settings.calcMethodIndex) && !settings.jafariShowAsrIsha

        // تحديد الصلاة الفرض القادمة بدقة (دون السحر؛ وفي المذهب الجعفري: الفجر → الظهر → المغرب → الفجر)
        val obligatoryPrayers = adjustedPrayers.filter {
            it.first != "SUHOOR" && (!hideAsrIsha || (it.first != "ASR" && it.first != "ISHA"))
        }
        val nextPair = obligatoryPrayers.firstOrNull { it.second.time > nowMillis }
        val nextKey: String
        val nextTargetTime: Date?

        if (nextPair != null) {
            nextKey = nextPair.first
            nextTargetTime = nextPair.second
        } else {
            // بعد صلاة العشاء -> الانتقال التلقائي لصلاة فجر الغد
            val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
            val tomorrowPrayers = PrayerTimes(coordinates, DateComponents.from(tomorrow.time), params)
            nextKey = "FAJR"
            nextTargetTime = adjust(tomorrowPrayers.fajr, "FAJR")
        }

        val timeFormat = SimpleDateFormat("hh:mm a", Locale.forLanguageTag("ar"))
        val items = mutableListOf<PrayerTimeItem>()

        for ((key, adjusted) in adjustedPrayers) {
            val isNext = (key == nextKey)
            val defaultSound = (key != "SUHOOR")
            items.add(
                PrayerTimeItem(
                    key = key,
                    arabicName = getPrayerArabicName(key),
                    adjustedTime = adjusted,
                    formattedTime = timeFormat.format(adjusted),
                    isNext = isNext,
                    isSoundEnabled = settings.prayerSoundToggles[key] ?: defaultSound,
                    offsetMinutes = settings.prayerOffsets[key] ?: 0
                )
            )
        }

        val nextInfo = buildNextPrayerInfo(nextKey, nextTargetTime, timeFormat)

        return TodayPrayersSchedule(
            items = items,
            nextPrayer = nextInfo,
            cityName = settings.cityName,
            regionName = settings.regionName,
            gregorianDate = getGregorianDateString(),
            hijriDate = getHijriDateString()
        )
    }

    fun getNextPrayerInfo(): NextPrayerInfo {
        val settings = settingsRepo.getPrayerSettings()
        val coordinates = Coordinates(settings.latitude, settings.longitude)
        val params = getCalculationParameters(settings.calcMethodIndex)
        val todayDate = Date()
        val todayComponents = DateComponents.from(todayDate)
        val prayerTimes = PrayerTimes(coordinates, todayComponents, params)
        val timeFormat = SimpleDateFormat("hh:mm a", Locale.forLanguageTag("ar"))

        fun adjust(d: Date?, key: String): Date? {
            if (d == null) return null
            val off = settings.prayerOffsets[key] ?: 0
            return Date(d.time + ((off + settings.globalOffset) * 60 * 1000L))
        }

        fun computeSuhoor(fajrDate: Date?): Date? {
            val adjFajr = adjust(fajrDate, "FAJR") ?: return null
            val suhoorOff = settings.prayerOffsets["SUHOOR"] ?: 0
            return Date(adjFajr.time - (60 * 60 * 1000L) + (suhoorOff * 60 * 1000L))
        }

        val maghribBase = getAdjustedMaghribBaseTime(prayerTimes, todayDate, settings.latitude, settings.calcMethodIndex)
        val adjustedPrayers = listOf(
            "SUHOOR" to (computeSuhoor(prayerTimes.fajr) ?: Date()),
            "FAJR" to (adjust(prayerTimes.fajr, "FAJR") ?: Date()),
            "DHUHR" to (adjust(prayerTimes.dhuhr, "DHUHR") ?: Date()),
            "ASR" to (adjust(prayerTimes.asr, "ASR") ?: Date()),
            "MAGHRIB" to (adjust(maghribBase, "MAGHRIB") ?: Date()),
            "ISHA" to (adjust(prayerTimes.isha, "ISHA") ?: Date())
        )

        val nowMillis = System.currentTimeMillis()
        val hideAsrIsha = isJafariMethod(settings.calcMethodIndex) && !settings.jafariShowAsrIsha

        val obligatoryPrayers = adjustedPrayers.filter {
            it.first != "SUHOOR" && (!hideAsrIsha || (it.first != "ASR" && it.first != "ISHA"))
        }
        val nextPair = obligatoryPrayers.firstOrNull { it.second.time > nowMillis }
        val nextKey: String
        val nextTargetTime: Date?

        if (nextPair != null) {
            nextKey = nextPair.first
            nextTargetTime = nextPair.second
        } else {
            val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
            val tomorrowPrayers = PrayerTimes(coordinates, DateComponents.from(tomorrow.time), params)
            nextKey = "FAJR"
            nextTargetTime = adjust(tomorrowPrayers.fajr, "FAJR")
        }

        return buildNextPrayerInfo(nextKey, nextTargetTime, timeFormat)
    }

    private fun buildNextPrayerInfo(
        key: String,
        targetTime: Date?,
        timeFormat: SimpleDateFormat
    ): NextPrayerInfo {
        val arabicName = getPrayerArabicName(key)
        val formattedTime = if (targetTime != null) timeFormat.format(targetTime) else ""
        val now = System.currentTimeMillis()
        val diffMillis = if (targetTime != null) targetTime.time - now else 0L

        val countdownText: String
        val isNow: Boolean
        if (diffMillis > 0) {
            val hours = diffMillis / (1000 * 60 * 60)
            val minutes = (diffMillis % (1000 * 60 * 60)) / (1000 * 60)
            val seconds = (diffMillis % (1000 * 60)) / 1000
            countdownText = String.format(Locale.US, "متبقي %02d:%02d:%02d", hours, minutes, seconds)
            isNow = false
        } else {
            countdownText = "حان وقت الأذان"
            isNow = true
        }

        return NextPrayerInfo(
            key = key,
            arabicName = arabicName,
            targetTime = targetTime,
            formattedTime = formattedTime,
            diffMillis = diffMillis,
            countdownText = countdownText,
            isNow = isNow
        )
    }

    fun getGregorianDateString(): String {
        val sdf = SimpleDateFormat("EEEE ، d MMMM yyyy", Locale.forLanguageTag("ar"))
        return sdf.format(Date())
    }

    fun getHijriDateString(): String {
        return try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                val uCal = android.icu.util.Calendar.getInstance(
                    android.icu.util.ULocale("ar_SA@calendar=islamic-umalqura")
                )
                val uDateFormat = android.icu.text.SimpleDateFormat("d MMMM yyyy هـ", android.icu.util.ULocale("ar_SA"))
                uDateFormat.calendar = uCal
                uDateFormat.format(Date())
            } else {
                val cal = Calendar.getInstance()
                val day = cal.get(Calendar.DAY_OF_MONTH)
                val month = cal.get(Calendar.MONTH) + 1
                val year = cal.get(Calendar.YEAR)
                "$day / $month / $year هـ"
            }
        } catch (e: Exception) {
            ""
        }
    }

    fun getQiblaDirection(latitude: Double, longitude: Double): Double {
        val meccaLat = Math.toRadians(21.4225)
        val meccaLon = Math.toRadians(39.8262)
        val userLat = Math.toRadians(latitude)
        val userLon = Math.toRadians(longitude)

        val deltaLon = meccaLon - userLon
        val y = sin(deltaLon) * cos(meccaLat)
        val x = cos(userLat) * sin(meccaLat) - sin(userLat) * cos(meccaLat) * cos(deltaLon)
        var qiblaAngle = Math.toDegrees(atan2(y, x))
        qiblaAngle = (qiblaAngle + 360) % 360
        return qiblaAngle
    }

    fun rescheduleAlarms() {
        try {
            AlarmScheduler.scheduleAlarms(context)
        } catch (_: Throwable) {}
    }
}
