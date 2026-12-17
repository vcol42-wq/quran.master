package com.sabah.bikhushue

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object DatabaseDownloader {

    private const val TAG = "DatabaseDownloader"
    
    // Core URLs - Primary (Supabase Storage - High speed) & Fallback (GitHub Releases)
    private const val QURAN_DB_URL = "https://github.com/vcol42-wq/quran.master/releases/download/v1.0/quran_factory.db"
    
    const val AZKAR_DB_SUPABASE_URL = "https://hywewsfxlxouxjpbkmgr.supabase.co/storage/v1/object/public/azkar/azkar.db"
    const val AZKAR_DB_GITHUB_URL = "https://github.com/vcol42-wq/quran.master/releases/download/v1.0/azkar.db"
    
    const val HADITH_DB_SUPABASE_URL = "https://hywewsfxlxouxjpbkmgr.supabase.co/storage/v1/object/public/hadiths/hadiths.db.zip"
    const val HADITH_DB_GITHUB_URL = "https://github.com/vcol42-wq/quran.master/releases/download/v1.0/hadiths.db.zip"

    // Backward-compatible public aliases (Supabase as primary for fast download)
    const val AZKAR_DB_URL = AZKAR_DB_SUPABASE_URL
    const val HADITH_DB_URL = HADITH_DB_SUPABASE_URL

    val HADITH_URLS = listOf(
        HADITH_DB_SUPABASE_URL,
        HADITH_DB_GITHUB_URL
    )

    val AZKAR_URLS = listOf(
        AZKAR_DB_SUPABASE_URL,
        AZKAR_DB_GITHUB_URL
    )

    // Min expected sizes to consider them fully downloaded (in bytes)
    private const val QURAN_DB_MIN_SIZE = 1_000_000L // 1 MB
    private const val AZKAR_DB_MIN_SIZE = 50_000L    // 50 KB
    private const val HADITH_DB_MIN_SIZE = 50_000_000L  // 50 MB (Full DB is ~221 MB)

    var isDownloading = false
        private set

    fun isQuranDbReady(context: Context): Boolean {
        val dbFile = context.getDatabasePath("quran_factory.db")
        return dbFile.exists() && dbFile.length() > QURAN_DB_MIN_SIZE
    }

    fun isAzkarDbReady(context: Context): Boolean {
        val dbFile = context.getDatabasePath("azkar.db")
        return dbFile.exists() && dbFile.length() > AZKAR_DB_MIN_SIZE
    }

    fun isHadithDbReady(context: Context): Boolean {
        val dbFile = context.getDatabasePath("hadiths.db")
        return dbFile.exists() && dbFile.length() > HADITH_DB_MIN_SIZE
    }

    fun deleteCorruptHadithDb(context: Context) {
        try {
            HadithDatabaseHelper.closeDatabase()
            val dbFile = context.getDatabasePath("hadiths.db")
            if (dbFile.exists()) {
                dbFile.delete()
            }
            val walFile = File(dbFile.absolutePath + "-wal")
            if (walFile.exists()) walFile.delete()
            val shmFile = File(dbFile.absolutePath + "-shm")
            if (shmFile.exists()) shmFile.delete()
        } catch (_: Exception) {}
    }

    fun downloadAzkarDbOnly(
        context: Context,
        onProgress: (String, Int) -> Unit,
        onComplete: (Boolean) -> Unit
    ) {
        if (isAzkarDbReady(context)) {
            onComplete(true)
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dbDir = context.getDatabasePath("dummy").parentFile
                if (dbDir != null && !dbDir.exists()) {
                    dbDir.mkdirs()
                }

                val destFile = context.getDatabasePath("azkar.db")
                withContext(Dispatchers.Main) { onProgress("بدء الاتصال بالسحابة...", 0) }

                val success = downloadFileWithFallback(
                    urls = AZKAR_URLS,
                    destFile = destFile,
                    onStatusChange = { status ->
                        CoroutineScope(Dispatchers.Main).launch {
                            onProgress(status, 0)
                        }
                    },
                    onProgressPct = { pct ->
                        CoroutineScope(Dispatchers.Main).launch {
                            onProgress("جاري تنزيل قاعدة بيانات الأذكار ($pct%)...", pct)
                        }
                    }
                )

                withContext(Dispatchers.Main) {
                    onComplete(success)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to download azkar db: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    onComplete(false)
                }
            }
        }
    }

    fun downloadHadithDb(
        context: Context,
        customUrl: String? = null,
        onProgress: (String, Int) -> Unit,
        onComplete: (Boolean) -> Unit
    ) {
        if (isHadithDbReady(context)) {
            onComplete(true)
            return
        }

        val targetUrls = if (customUrl != null) {
            listOf(customUrl) + HADITH_URLS
        } else {
            HADITH_URLS
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dbDir = context.getDatabasePath("dummy").parentFile
                if (dbDir != null && !dbDir.exists()) {
                    dbDir.mkdirs()
                }

                val destDbFile = context.getDatabasePath("hadiths.db")
                val isZip = targetUrls.firstOrNull()?.endsWith(".zip", ignoreCase = true) ?: true
                val downloadDest = if (isZip) {
                    File(destDbFile.parentFile, "hadiths_download.zip")
                } else {
                    destDbFile
                }

                withContext(Dispatchers.Main) { onProgress("بدء الاتصال بالسحابة لجلب موسوعة الأحاديث...", 0) }

                val success = downloadFileWithFallback(
                    urls = targetUrls,
                    destFile = downloadDest,
                    onStatusChange = { status ->
                        CoroutineScope(Dispatchers.Main).launch {
                            onProgress(status, 0)
                        }
                    },
                    onProgressPct = { pct ->
                        CoroutineScope(Dispatchers.Main).launch {
                            onProgress("جاري تنزيل موسوعة الأحاديث الشاملة ($pct%)...", pct)
                        }
                    }
                )

                var finalSuccess = success
                if (success && isZip) {
                    withContext(Dispatchers.Main) { onProgress("جاري فك ضغط وتهيئة قاعدة بيانات الأحاديث...", 100) }
                    finalSuccess = unzipFirstDb(downloadDest, destDbFile)
                    if (downloadDest.exists()) downloadDest.delete()
                }

                withContext(Dispatchers.Main) {
                    onComplete(finalSuccess && isHadithDbReady(context))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to download hadith db: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    onComplete(false)
                }
            }
        }
    }

    private fun unzipFirstDb(zipFile: File, destDbFile: File): Boolean {
        return try {
            HadithDatabaseHelper.closeDatabase()
            val walFile = File(destDbFile.absolutePath + "-wal")
            if (walFile.exists()) walFile.delete()
            val shmFile = File(destDbFile.absolutePath + "-shm")
            if (shmFile.exists()) shmFile.delete()
            if (destDbFile.exists()) destDbFile.delete()

            ZipInputStream(FileInputStream(zipFile)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val entryName = entry.name.lowercase()
                    if (!entry.isDirectory && (entryName.endsWith(".db") || entryName.endsWith(".sqlite") || entryName.contains("hadiths"))) {
                        FileOutputStream(destDbFile).use { fos ->
                            val buffer = ByteArray(262144)
                            var len: Int
                            while (zis.read(buffer).also { len = it } != -1) {
                                fos.write(buffer, 0, len)
                            }
                            fos.flush()
                        }
                        HadithDatabaseHelper.closeDatabase()
                        Log.d(TAG, "Successfully unzipped DB to ${destDbFile.absolutePath}, extracted size: ${destDbFile.length()} bytes")
                        return destDbFile.exists() && destDbFile.length() > 50_000_000L
                    }
                    entry = zis.nextEntry
                }
            }
            false
        } catch (e: Exception) {
            Log.e(TAG, "Error unzipping hadiths database: ${e.message}", e)
            false
        }
    }

    fun checkAndDownloadDatabases(context: Context, onProgress: (String) -> Unit, onComplete: (Boolean) -> Unit) {
        if (isQuranDbReady(context) && isAzkarDbReady(context)) {
            Log.d(TAG, "All core databases are already downloaded and ready.")
            onComplete(true)
            return
        }

        if (isDownloading) {
            Log.d(TAG, "Download is already in progress.")
            return
        }

        isDownloading = true

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dbDir = context.getDatabasePath("dummy").parentFile
                if (dbDir != null && !dbDir.exists()) {
                    dbDir.mkdirs()
                }

                var success = true

                // Download Quran DB if needed
                if (!isQuranDbReady(context)) {
                    withContext(Dispatchers.Main) { onProgress("جاري تنزيل بيانات المصحف (قد يستغرق بعض الوقت)...") }
                    val quranSuccess = downloadFileWithFallback(
                        listOf(QURAN_DB_URL),
                        context.getDatabasePath("quran_factory.db")
                    )
                    if (!quranSuccess) success = false
                }

                // Download Azkar DB if needed
                if (success && !isAzkarDbReady(context)) {
                    withContext(Dispatchers.Main) { onProgress("جاري تنزيل بيانات الأذكار من السحابة...") }
                    val azkarSuccess = downloadFileWithFallback(
                        AZKAR_URLS,
                        context.getDatabasePath("azkar.db")
                    )
                    if (!azkarSuccess) success = false
                }

                withContext(Dispatchers.Main) {
                    isDownloading = false
                    onComplete(success)
                }

            } catch (e: Exception) {
                Log.e(TAG, "Error downloading databases", e)
                withContext(Dispatchers.Main) {
                    isDownloading = false
                    onComplete(false)
                }
            }
        }
    }

    /**
     * Attempts to download from a list of URLs in order.
     * If the first fails, it seamlessly falls back to the next.
     */
    private fun downloadFileWithFallback(
        urls: List<String>,
        destFile: File,
        onStatusChange: ((String) -> Unit)? = null,
        onProgressPct: ((Int) -> Unit)? = null
    ): Boolean {
        for ((index, url) in urls.withIndex()) {
            if (index > 0 && onStatusChange != null) {
                onStatusChange("جاري التحويل إلى الخادم البديل...")
            }
            Log.d(TAG, "Attempting download [source ${index + 1}/${urls.size}]: $url")
            val success = downloadSingleFile(url, destFile, onProgressPct)
            if (success && destFile.exists() && destFile.length() > 1000L) {
                Log.d(TAG, "Download succeeded from source [${index + 1}]: $url")
                return true
            }
            Log.w(TAG, "Source ${index + 1} failed ($url). Proceeding to fallback if available...")
        }
        return false
    }

    private fun downloadSingleFile(urlString: String, destFile: File, onProgressPct: ((Int) -> Unit)? = null): Boolean {
        var currentUrl = urlString
        var redirectCount = 0
        var connection: HttpURLConnection? = null
        
        try {
            if (destFile.exists()) destFile.delete()
            
            while (redirectCount < 5) {
                val url = URL(currentUrl)
                connection = url.openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 30000
                connection.readTimeout = 90000
                connection.instanceFollowRedirects = false
                connection.connect()

                val responseCode = connection.responseCode
                if (responseCode == HttpURLConnection.HTTP_MOVED_PERM || 
                    responseCode == HttpURLConnection.HTTP_MOVED_TEMP || 
                    responseCode == HttpURLConnection.HTTP_SEE_OTHER ||
                    responseCode == 307 || responseCode == 308) {
                    val newUrl = connection.getHeaderField("Location")
                    connection.disconnect()
                    if (newUrl == null) return false
                    currentUrl = newUrl
                    redirectCount++
                    continue
                }

                if (responseCode != HttpURLConnection.HTTP_OK) {
                    Log.e(TAG, "Server returned HTTP $responseCode for $currentUrl")
                    return false
                }
                
                break
            }

            if (connection == null) return false

            val totalLength = connection.contentLengthLong
            connection.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(262144)
                    var bytesRead: Int
                    var totalRead = 0L
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalRead += bytesRead
                        if (totalLength > 0 && onProgressPct != null) {
                            val pct = ((totalRead * 100) / totalLength).toInt().coerceIn(0, 100)
                            onProgressPct(pct)
                        }
                    }
                    output.flush()
                }
            }
            
            Log.d(TAG, "Download completed successfully to ${destFile.absolutePath}, size: ${destFile.length()} bytes")
            return destFile.exists() && destFile.length() > 1000L

        } catch (e: Exception) {
            Log.e(TAG, "Download failed for $urlString: ${e.message}", e)
            if (destFile.exists()) destFile.delete()
            return false
        } finally {
            connection?.disconnect()
        }
    }
}
