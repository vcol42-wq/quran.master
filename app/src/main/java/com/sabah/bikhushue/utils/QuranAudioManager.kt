package com.sabah.bikhushue.utils

import android.content.Context
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.StatFs
import android.util.Log
import com.sabah.bikhushue.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class QuranReciter(
    val id: String,
    val nameAr: String,
    val styleAr: String,
    val folder: String,
    val bitrateLabel: String,
    val approxFullSizeMb: Int
) {
    fun urlFor(sura: Int, aya: Int): String =
        String.format(Locale.US, "https://everyayah.com/data/%s/%03d%03d.mp3", folder, sura, aya)
}

data class ReciterOfflineStats(
    val downloadedSurahs: Int,
    val sizeBytes: Long,
    val isCurrentSuraOffline: Boolean
)

data class AudioDownloadProgress(
    val reciterId: String,
    val completedItems: Int,
    val totalItems: Int,
    val currentSura: Int,
    val isFullQuran: Boolean,
    val completedSurahs: Int = 0,
    val totalTargetSurahs: Int = 1
) {
    val percent: Int
        get() = if (totalItems > 0) ((completedItems * 100L) / totalItems).toInt().coerceIn(0, 100) else 0
}

/**
 * مدير الصوت القرآني متعدد القراء للعمل بدون إنترنت (أوفلاين).
 * لا يفرض أي قارئ افتراضي؛ يترك الاختيار الحر للمستخدم ويدعم تنزيل عدة قراء
 * (السورة الحالية، باقة السيارة والورد اليومي، جزء عمّ، سور مختارة، أو المصحف كاملاً 114 سورة)
 * مع استكمال ذكي وحساب المساحة في الخلفية بدون أي تجميد للواجهة.
 */
object QuranAudioManager {

    private const val TAG = "QuranAudioManager"
    private const val PREF_SELECTED_RECITER = "selected_quran_reciter_id"
    private const val PREF_USE_EXTERNAL_STORAGE = "quran_audio_use_external_sd"
    private const val PREF_STORAGE_CAP_MB = "quran_audio_storage_cap_mb"
    private const val MIN_VALID_MP3_BYTES = 1024L

    // باقات سريعة جاهزة بضغطة زر (مثالية للسيارة والاستماع اليومي أوفلاين)
    val PACK_CAR_DAILY_SURAHS = listOf(18, 32, 36, 55, 56, 67) // الكهف، السجدة، يس، الرحمن، الواقعة، الملك
    val PACK_JUZ_AMMA_SURAHS = (78..114).toList() // النبأ إلى الناس (37 سورة)

    val SURA_AYAH_COUNTS = intArrayOf(
        7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98, 135,
        112, 78, 118, 64, 77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88, 75, 85,
        54, 53, 89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29, 22, 24, 13,
        14, 11, 11, 18, 12, 12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31, 50, 40, 46, 42,
        29, 19, 36, 25, 22, 17, 19, 26, 30, 20, 15, 21, 11, 8, 8, 19, 5, 8, 8, 11,
        11, 8, 3, 9, 5, 4, 7, 3, 6, 3, 5, 4, 5, 6
    )

    val RECITERS: List<QuranReciter> = listOf(
        QuranReciter("ghamadi", "سعد الغامدي", "مرتل • حجم خفيف جداً", "Ghamadi_40kbps", "40 kbps", 330),
        QuranReciter("husary", "محمود خليل الحصري", "مرتل • تعليمي واضح", "Husary_64kbps", "64 kbps", 560),
        QuranReciter("abdulbasit_murattal", "عبد الباسط عبد الصمد", "مرتل", "Abdul_Basit_Murattal_64kbps", "64 kbps", 540),
        QuranReciter("sudais", "عبد الرحمن السديس", "مرتل", "Abdurrahmaan_As-Sudais_64kbps", "64 kbps", 520),
        QuranReciter("fares_abbad", "فارس عباد", "مرتل", "Fares_Abbad_64kbps", "64 kbps", 550),
        QuranReciter("alafasy", "مشاري راشد العفاسي", "مرتل • جودة عالية", "Alafasy_128kbps", "128 kbps", 1100),
        QuranReciter("minshawy", "محمد صديق المنشاوي", "مرتل • جودة عالية", "Minshawy_Murattal_128kbps", "128 kbps", 1150),
        QuranReciter("maher", "ماهر المعيقلي", "مرتل • جودة عالية", "MaherAlMuaiqly128kbps", "128 kbps", 1050),
        QuranReciter("shuraym", "سعود الشريم", "مرتل • جودة عالية", "Saood_ash-Shuraym_128kbps", "128 kbps", 980),
        QuranReciter("dussary", "ياسر الدوسري", "مرتل • جودة عالية", "Yasser_Ad-Dussary_128kbps", "128 kbps", 1080),
        QuranReciter("qatami", "ناصر القطامي", "مرتل • جودة عالية", "Nasser_Alqatami_128kbps", "128 kbps", 1060),
        QuranReciter("abdulbasit_mujawwad", "عبد الباسط عبد الصمد", "مجود • جودة عالية", "Abdul_Basit_Mujawwad_128kbps", "128 kbps", 1550)
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val statsCache = ConcurrentHashMap<String, Pair<Int, Long>>()

    @Volatile
    private var cachedSurahNamesMap: Map<Int, String>? = null

    fun getSurahNameAr(context: Context, sura: Int): String {
        if (sura !in 1..114) return "سورة $sura"
        val map = cachedSurahNamesMap ?: try {
            val dbHelper = com.sabah.bikhushue.DatabaseHelper(context.applicationContext)
            dbHelper.checkAndCopyDatabase()
            dbHelper.getSuraNames().also { if (it.isNotEmpty()) cachedSurahNamesMap = it }
        } catch (_: Exception) {
            emptyMap()
        }
        val raw = map[sura]?.trim()
        return if (!raw.isNullOrBlank()) {
            if (raw.startsWith("سورة")) raw else "سورة $raw"
        } else {
            "سورة $sura"
        }
    }

    fun getAllSurahNamesArray(context: Context): Array<String> {
        return Array(114) { i ->
            getSurahNameAr(context, i + 1).removePrefix("سورة ").trim()
        }
    }

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    var activeDownloadReciterId: String? = null
        private set

    @Volatile
    var latestProgress: AudioDownloadProgress? = null
        private set

    private val progressListeners = mutableListOf<(AudioDownloadProgress?) -> Unit>()

    fun addProgressListener(listener: (AudioDownloadProgress?) -> Unit) {
        synchronized(progressListeners) {
            if (!progressListeners.contains(listener)) progressListeners.add(listener)
        }
    }

    fun removeProgressListener(listener: (AudioDownloadProgress?) -> Unit) {
        synchronized(progressListeners) {
            progressListeners.remove(listener)
        }
    }

    private fun notifyProgress(progress: AudioDownloadProgress?) {
        latestProgress = progress
        val snapshot = synchronized(progressListeners) { progressListeners.toList() }
        mainHandler.post {
            snapshot.forEach { it(progress) }
        }
    }

    fun getSelectedReciterId(context: Context): String {
        return AppPreferences.app(context).getString(PREF_SELECTED_RECITER, "")?.trim() ?: ""
    }

    fun getSelectedReciter(context: Context): QuranReciter? {
        val id = getSelectedReciterId(context)
        if (id.isBlank()) return null
        return RECITERS.find { it.id == id }
    }

    fun setSelectedReciter(context: Context, reciterId: String) {
        AppPreferences.app(context).edit().putString(PREF_SELECTED_RECITER, reciterId).apply()
    }

    fun getReciterById(reciterId: String): QuranReciter? = RECITERS.find { it.id == reciterId }

    fun getAyahCount(sura: Int): Int =
        if (sura in 1..114) SURA_AYAH_COUNTS[sura - 1] else 7

    /**
     * يكتشف وجود ذاكرة خارجية قابلة للإزالة (فلاشة USB أو بطاقة SD) على السيارة أو التلفاز أو الهاتف.
     * إن لم تتوفر يرجع null فيعود التطبيق تلقائياً بسلاسة للذاكرة الداخلية مع السقف الذكي.
     */
    fun getAvailableExternalStorageDir(context: Context): File? {
        return try {
            val dirs = context.getExternalFilesDirs(null) ?: return null
            // العنصر 0 هو التخزين الداخلي المشترك؛ العناصر >= 1 هي بطاقة SD أو فلاشة USB
            for (i in 1 until dirs.size) {
                val d = dirs[i] ?: continue
                val state = try { Environment.getExternalStorageState(d) } catch (_: Exception) { "" }
                if (state == Environment.MEDIA_MOUNTED && (d.exists() || d.mkdirs()) && d.canWrite()) {
                    return d
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun getFreeSpaceBytes(dir: File): Long {
        return try {
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    fun isUseExternalStorage(context: Context): Boolean {
        val pref = AppPreferences.app(context).getBoolean(PREF_USE_EXTERNAL_STORAGE, false)
        return pref && getAvailableExternalStorageDir(context) != null
    }

    fun setUseExternalStorage(context: Context, useExternal: Boolean) {
        AppPreferences.app(context).edit().putBoolean(PREF_USE_EXTERNAL_STORAGE, useExternal).apply()
        statsCache.clear()
    }

    /**
     * سقف التخزين الذكي بالميغابايت (0 = بلا حد).
     * على شاشات السيارة والتلفاز يكون الافتراضي 150 MB لحماية المساحة الضيقة، وعلى الهاتف بلا حد (0).
     */
    fun getStorageCapMb(context: Context): Int {
        val prefs = AppPreferences.app(context)
        if (!prefs.contains(PREF_STORAGE_CAP_MB)) {
            return if (DeviceProfileHelper.isConstrainedStorageDevice(context)) 150 else 0
        }
        return prefs.getInt(PREF_STORAGE_CAP_MB, 0).coerceAtLeast(0)
    }

    fun setStorageCapMb(context: Context, capMb: Int) {
        AppPreferences.app(context).edit().putInt(PREF_STORAGE_CAP_MB, capMb.coerceAtLeast(0)).apply()
    }

    fun getAudioBaseDir(context: Context): File {
        if (isUseExternalStorage(context)) {
            getAvailableExternalStorageDir(context)?.let { ext ->
                return File(ext, "audio")
            }
        }
        return File(context.filesDir, "audio")
    }

    fun getReciterDir(context: Context, reciterId: String): File =
        File(getAudioBaseDir(context), reciterId)

    fun getSurahDir(context: Context, reciterId: String, sura: Int): File =
        File(getAudioBaseDir(context), "$reciterId/$sura")

    fun getAyahFile(context: Context, reciterId: String, sura: Int, aya: Int): File =
        File(getSurahDir(context, reciterId, sura), String.format(Locale.US, "%03d%03d.mp3", sura, aya))

    /**
     * تنظيف تلقائي ذكي (LRU) عند تجاوز سقف التخزين المحدد:
     * يحذف أقدم السور التي لم تُشغّل مؤخراً مع حماية السورة الحالية أو الجاري تنزيلها
     * لضمان عدم امتلاء شاشة السيارة أو التلفاز أبداً حتى بدون ذاكرة خارجية.
     */
    fun enforceStorageCapIfNeeded(context: Context, protectReciterId: String? = null, protectSura: Int = -1) {
        val capMb = getStorageCapMb(context)
        if (capMb <= 0) return
        val capBytes = capMb.toLong() * 1024L * 1024L
        val baseDir = getAudioBaseDir(context)
        if (!baseDir.exists()) return

        var totalBytes = computeDirSize(baseDir)
        if (totalBytes <= capBytes) return

        data class SurahEntry(val dir: File, val lastUsed: Long, val size: Long)
        val candidates = mutableListOf<SurahEntry>()
        baseDir.listFiles()?.forEach { reciterDir ->
            if (!reciterDir.isDirectory) return@forEach
            val rId = reciterDir.name
            reciterDir.listFiles()?.forEach { suraDir ->
                if (!suraDir.isDirectory) return@forEach
                val sNum = suraDir.name.toIntOrNull() ?: -1
                if (rId == protectReciterId && sNum == protectSura) return@forEach
                candidates.add(SurahEntry(suraDir, suraDir.lastModified(), computeDirSize(suraDir)))
            }
        }
        candidates.sortBy { it.lastUsed }

        for (entry in candidates) {
            if (totalBytes <= capBytes) break
            if (entry.dir.deleteRecursively()) {
                totalBytes -= entry.size
            }
        }
        statsCache.clear()
    }

    fun isAyahDownloaded(context: Context, reciterId: String, sura: Int, aya: Int): Boolean {
        if (reciterId.isBlank()) return false
        val f = getAyahFile(context, reciterId, sura, aya)
        return f.exists() && f.length() >= MIN_VALID_MP3_BYTES
    }

    fun isSurahDownloaded(context: Context, reciterId: String, sura: Int): Boolean {
        if (reciterId.isBlank() || sura !in 1..114) return false
        val dir = getSurahDir(context, reciterId, sura)
        if (!dir.exists()) return false
        val expected = getAyahCount(sura)
        val files = dir.listFiles() ?: return false
        var validCount = 0
        for (f in files) {
            if (f.name.endsWith(".mp3") && f.length() >= MIN_VALID_MP3_BYTES) validCount++
        }
        return validCount >= expected
    }

    fun getDownloadedSurahCount(context: Context, reciterId: String): Int {
        if (reciterId.isBlank()) return 0
        val root = getReciterDir(context, reciterId)
        if (!root.exists()) return 0
        var count = 0
        for (sura in 1..114) {
            if (isSurahDownloaded(context, reciterId, sura)) count++
        }
        return count
    }

    fun getDownloadedSizeBytes(context: Context, reciterId: String): Long {
        val root = getReciterDir(context, reciterId)
        if (!root.exists()) return 0L
        return computeDirSize(root)
    }

    /**
     * يحسب إحصائيات جميع القراء في خيط الخلفية (IO) حتى لا يجمّد لمس شاشة السيارة أبداً
     */
    fun loadAllReciterStatsAsync(
        context: Context,
        currentSura: Int,
        onLoaded: (Map<String, ReciterOfflineStats>) -> Unit
    ) {
        val appContext = context.applicationContext
        // إرجاع القيم المخزنة مؤقتاً فوراً إن وُجدت لفتح النافذة بسرعة لحظية (0ms)
        if (statsCache.isNotEmpty()) {
            val quickMap = RECITERS.associate { r ->
                val cached = statsCache[r.id] ?: Pair(0, 0L)
                r.id to ReciterOfflineStats(cached.first, cached.second, false)
            }
            mainHandler.post { onLoaded(quickMap) }
        }

        scope.launch {
            val freshMap = LinkedHashMap<String, ReciterOfflineStats>(RECITERS.size)
            for (r in RECITERS) {
                val root = getReciterDir(appContext, r.id)
                if (!root.exists()) {
                    statsCache[r.id] = Pair(0, 0L)
                    freshMap[r.id] = ReciterOfflineStats(0, 0L, false)
                    continue
                }
                var surahCount = 0
                var totalSize = 0L
                var currentOffline = false
                val subDirs = root.listFiles() ?: emptyArray()
                for (sub in subDirs) {
                    if (sub.isDirectory) {
                        val sNum = sub.name.toIntOrNull()
                        val files = sub.listFiles() ?: emptyArray()
                        var validAyahs = 0
                        for (f in files) {
                            val len = f.length()
                            totalSize += len
                            if (f.name.endsWith(".mp3") && len >= MIN_VALID_MP3_BYTES) validAyahs++
                        }
                        if (sNum != null && sNum in 1..114 && validAyahs >= getAyahCount(sNum)) {
                            surahCount++
                            if (sNum == currentSura) currentOffline = true
                        }
                    } else {
                        totalSize += sub.length()
                    }
                }
                statsCache[r.id] = Pair(surahCount, totalSize)
                freshMap[r.id] = ReciterOfflineStats(surahCount, totalSize, currentOffline)
            }
            mainHandler.post { onLoaded(freshMap) }
        }
    }

    private fun computeDirSize(dir: File): Long {
        var total = 0L
        val children = dir.listFiles() ?: return 0L
        for (f in children) {
            total += if (f.isDirectory) computeDirSize(f) else f.length()
        }
        return total
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return when {
            mb >= 1024.0 -> String.format(Locale.US, "%.2f GB", mb / 1024.0)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%d KB", (bytes / 1024L).coerceAtLeast(1L))
        }
    }

    fun resolveAudioSource(context: Context, reciterId: String, sura: Int, aya: Int): Pair<String, Boolean>? {
        val reciter = getReciterById(reciterId) ?: return null
        val fileName = String.format(Locale.US, "%03d%03d.mp3", sura, aya)
        val activeLocal = File(getSurahDir(context, reciter.id, sura), fileName)
        if (activeLocal.exists() && activeLocal.length() >= MIN_VALID_MP3_BYTES) {
            try { activeLocal.parentFile?.setLastModified(System.currentTimeMillis()) } catch (_: Exception) {}
            return Pair(activeLocal.absolutePath, true)
        }
        // فحص الذاكرة الداخلية كمسار احتياطي في حال فُصلت الفلاشة أو تغير موقع التخزين
        val internalFallback = File(File(context.filesDir, "audio/${reciter.id}/$sura"), fileName)
        if (internalFallback.exists() && internalFallback.length() >= MIN_VALID_MP3_BYTES) {
            try { internalFallback.parentFile?.setLastModified(System.currentTimeMillis()) } catch (_: Exception) {}
            return Pair(internalFallback.absolutePath, true)
        }
        return Pair(reciter.urlFor(sura, aya), false)
    }

    fun isDownloading(): Boolean = activeJob?.isActive == true

    fun cancelActiveDownload() {
        activeJob?.cancel()
        activeJob = null
        activeDownloadReciterId = null
        notifyProgress(null)
    }

    fun deleteReciterAudio(context: Context, reciterId: String, onDone: (() -> Unit)? = null) {
        val appContext = context.applicationContext
        if (activeDownloadReciterId == reciterId) {
            cancelActiveDownload()
        }
        statsCache[reciterId] = Pair(0, 0L)
        scope.launch {
            val dir = getReciterDir(appContext, reciterId)
            if (dir.exists()) dir.deleteRecursively()
            if (onDone != null) mainHandler.post { onDone() }
        }
    }

    fun downloadSurahs(
        context: Context,
        reciter: QuranReciter,
        surahs: List<Int>,
        isFullQuran: Boolean = false,
        onComplete: (success: Boolean, downloadedCount: Int, failedCount: Int) -> Unit
    ) {
        val appContext = context.applicationContext
        val validSurahs = surahs.filter { it in 1..114 }.distinct().sorted()
        if (validSurahs.isEmpty()) {
            mainHandler.post { onComplete(false, 0, 0) }
            return
        }

        cancelActiveDownload()
        activeDownloadReciterId = reciter.id

        val totalAyahs = validSurahs.sumOf { getAyahCount(it) }
        val completedAyahs = AtomicInteger(0)
        val failedAyahs = AtomicInteger(0)
        val completedSurahsCount = AtomicInteger(0)

        notifyProgress(
            AudioDownloadProgress(
                reciterId = reciter.id,
                completedItems = 0,
                totalItems = totalAyahs,
                currentSura = validSurahs.first(),
                isFullQuran = isFullQuran,
                completedSurahs = 0,
                totalTargetSurahs = validSurahs.size
            )
        )

        activeJob = scope.launch {
            // قفل إبقاء المعالج نشطاً أثناء التنزيل حتى لا ينقطع التحميل إذا خفتت الشاشة
            val wakeLock = try {
                val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Sabbeh::QuranAudioDownload")?.apply {
                    setReferenceCounted(false)
                    acquire(45 * 60 * 1000L)
                }
            } catch (_: Exception) { null }

            val semaphore = Semaphore(6)
            var lastNotifyMs = 0L

            try {
                for (sura in validSurahs) {
                    if (!isActive) break
                    val suraDir = getSurahDir(appContext, reciter.id, sura)
                    if (!suraDir.exists()) suraDir.mkdirs()

                    val ayahCount = getAyahCount(sura)
                    val jobs = (1..ayahCount).map { aya ->
                        async(Dispatchers.IO) {
                            if (!isActive) return@async
                            val targetFile = getAyahFile(appContext, reciter.id, sura, aya)
                            if (targetFile.exists() && targetFile.length() >= MIN_VALID_MP3_BYTES) {
                                completedAyahs.incrementAndGet()
                                return@async
                            }
                            semaphore.withPermit {
                                if (!isActive) return@withPermit
                                val ok = downloadFileWithRetry(reciter.urlFor(sura, aya), targetFile)
                                if (ok) {
                                    completedAyahs.incrementAndGet()
                                } else {
                                    failedAyahs.incrementAndGet()
                                }
                                val now = System.currentTimeMillis()
                                if (now - lastNotifyMs >= 200L) {
                                    lastNotifyMs = now
                                    notifyProgress(
                                        AudioDownloadProgress(
                                            reciterId = reciter.id,
                                            completedItems = completedAyahs.get(),
                                            totalItems = totalAyahs,
                                            currentSura = sura,
                                            isFullQuran = isFullQuran,
                                            completedSurahs = completedSurahsCount.get(),
                                            totalTargetSurahs = validSurahs.size
                                        )
                                    )
                                }
                            }
                        }
                    }
                    jobs.awaitAll()
                    if (isActive && isSurahDownloaded(appContext, reciter.id, sura)) {
                        completedSurahsCount.incrementAndGet()
                        try { suraDir.setLastModified(System.currentTimeMillis()) } catch (_: Exception) {}
                        if (!isFullQuran) {
                            enforceStorageCapIfNeeded(appContext, protectReciterId = reciter.id, protectSura = sura)
                        }
                    }
                    notifyProgress(
                        AudioDownloadProgress(
                            reciterId = reciter.id,
                            completedItems = completedAyahs.get(),
                            totalItems = totalAyahs,
                            currentSura = sura,
                            isFullQuran = isFullQuran,
                            completedSurahs = completedSurahsCount.get(),
                            totalTargetSurahs = validSurahs.size
                        )
                    )
                }

                // تحديث الإحصائيات المخزنة في الذاكرة بعد انتهاء التنزيل
                statsCache[reciter.id] = Pair(
                    getDownloadedSurahCount(appContext, reciter.id),
                    getDownloadedSizeBytes(appContext, reciter.id)
                )

                val finishedAll = isActive && failedAyahs.get() == 0
                val doneCount = completedAyahs.get()
                val failCount = failedAyahs.get()
                activeDownloadReciterId = null
                notifyProgress(null)
                mainHandler.post { onComplete(finishedAll, doneCount, failCount) }
            } catch (e: Exception) {
                Log.w(TAG, "Download interrupted or failed: ${e.message}")
                val doneCount = completedAyahs.get()
                val failCount = failedAyahs.get()
                activeDownloadReciterId = null
                notifyProgress(null)
                mainHandler.post { onComplete(false, doneCount, failCount) }
            } finally {
                try {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                } catch (_: Exception) {}
            }
        }
    }

    private fun downloadFileWithRetry(urlString: String, targetFile: File): Boolean {
        for (attempt in 1..3) {
            var connection: HttpURLConnection? = null
            val tempFile = File(targetFile.parentFile, "${targetFile.name}.part")
            try {
                val url = URL(urlString)
                connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 20000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "SabbehBiKhushue/4.9 Android")
                    connect()
                }
                if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                    connection.inputStream.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buf = ByteArray(16384)
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                output.write(buf, 0, read)
                            }
                            output.flush()
                        }
                    }
                    if (tempFile.length() >= MIN_VALID_MP3_BYTES) {
                        if (targetFile.exists()) targetFile.delete()
                        if (tempFile.renameTo(targetFile)) return true
                    }
                }
            } catch (_: Exception) {
            } finally {
                connection?.disconnect()
                if (tempFile.exists()) tempFile.delete()
            }
        }
        return false
    }
}
