package com.sabah.bikhushue.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AthanSoundItem(
    val id: String,
    val title: String,
    val description: String,
    val downloadUrl: String,
    val fileName: String,
    val fileSizeFormatted: String
)

object AthanCloudManager {

    private const val TAG = "AthanCloudManager"
    private const val BASE_URL = "https://hywewsfxlxouxjpbkmgr.supabase.co/storage/v1/object/public/athan-audio"
    private const val JAFARI_BASE_URL = "https://archive.org/download/azan_shia/Azan"
    const val JAFARI_DEFAULT_URI = "jafari_default"

    private val cloudAthans = listOf(
        AthanSoundItem(
            id = "athan_1",
            title = "صوت الأذان الأول (Athan 1)",
            description = "أذان خاشع كامل",
            downloadUrl = "$BASE_URL/athan1.mp3",
            fileName = "athan1.mp3",
            fileSizeFormatted = "4.47 MB"
        ),
        AthanSoundItem(
            id = "athan_090_3",
            title = "صوت الأذان الثاني (090-3)",
            description = "أذان بصوت ندي وواضح",
            downloadUrl = "$BASE_URL/090-3.mp3",
            fileName = "090-3.mp3",
            fileSizeFormatted = "5.59 MB"
        ),
        AthanSoundItem(
            id = "athan_101_3",
            title = "صوت الأذان الثالث (101-3)",
            description = "أذان مميز ونقي",
            downloadUrl = "$BASE_URL/101-3.mp3",
            fileName = "101-3.mp3",
            fileSizeFormatted = "1.32 MB"
        ),
        AthanSoundItem(
            id = "athan_106_4",
            title = "صوت الأذان الرابع (106-4)",
            description = "أذان حجازي رفيع",
            downloadUrl = "$BASE_URL/106-4.mp3",
            fileName = "106-4.mp3",
            fileSizeFormatted = "7.42 MB"
        ),
        AthanSoundItem(
            id = "athan_147",
            title = "صوت الأذان الخامس (147)",
            description = "أذان سريع وخفيف",
            downloadUrl = "$BASE_URL/147.mp3",
            fileName = "147.mp3",
            fileSizeFormatted = "0.92 MB"
        ),
        AthanSoundItem(
            id = "athan_152_4",
            title = "صوت الأذان السادس (152-4)",
            description = "أذان خاشع ومؤثر",
            downloadUrl = "$BASE_URL/152-4.mp3",
            fileName = "152-4.mp3",
            fileSizeFormatted = "2.90 MB"
        ),
        AthanSoundItem(
            id = "athan_168_4",
            title = "صوت الأذان السابع (168-4)",
            description = "أذان بمقام هادئ",
            downloadUrl = "$BASE_URL/168-4.mp3",
            fileName = "168-4.mp3",
            fileSizeFormatted = "2.98 MB"
        )
    )

    // أصوات الأذان الجعفري (معزولة تماماً: لا تظهر ولا تعمل إلا عند اختيار "القياس حسب المذهب الجعفري")
    private val jafariCloudAthans = listOf(
        AthanSoundItem(
            id = "athan_jafari_halawaji",
            title = "أذان أباذر الحلواجي (الأذان الجعفري الافتراضي)",
            description = "الأذان الجعفري الافتراضي بصوت القارئ أباذر الحلواجي",
            downloadUrl = "$JAFARI_BASE_URL/azan_halawaji.mp3",
            fileName = "azan_halawaji.mp3",
            fileSizeFormatted = "3.72 MB"
        ),
        AthanSoundItem(
            id = "athan_jafari_mansouri",
            title = "أذان كريم منصوري (جعفري)",
            description = "أذان جعفري بصوت القارئ كريم منصوري",
            downloadUrl = "$JAFARI_BASE_URL/azan_mansouri.mp3",
            fileName = "azan_mansouri.mp3",
            fileSizeFormatted = "2.04 MB"
        ),
        AthanSoundItem(
            id = "athan_jafari_sobhdel",
            title = "أذان صبحدل (جعفري)",
            description = "أذان جعفري خاشع ومؤثر",
            downloadUrl = "$JAFARI_BASE_URL/azan_sobhdel.mp3",
            fileName = "azan_sobhdel.mp3",
            fileSizeFormatted = "2.51 MB"
        )
    )

    private var previewMediaPlayer: MediaPlayer? = null
    var currentlyPlayingId: String? = null
        private set

    fun getCloudAthans(isJafariMode: Boolean = false): List<AthanSoundItem> {
        return if (isJafariMode) jafariCloudAthans else cloudAthans
    }

    fun getDefaultJafariAthan(): AthanSoundItem = jafariCloudAthans.first()

    fun isJafariAthanUri(uri: String?): Boolean {
        if (uri.isNullOrBlank()) return false
        return uri == JAFARI_DEFAULT_URI ||
            jafariCloudAthans.any { uri.contains(it.fileName, ignoreCase = true) }
    }

    fun getSoundsDirectory(context: Context): File {
        val dir = File(context.filesDir, "athan_sounds")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getLocalFile(context: Context, item: AthanSoundItem): File {
        return File(getSoundsDirectory(context), item.fileName)
    }

    fun isDownloaded(context: Context, item: AthanSoundItem): Boolean {
        val file = getLocalFile(context, item)
        return file.exists() && file.length() > 100_000L
    }

    fun downloadSound(
        context: Context,
        item: AthanSoundItem,
        onProgress: (Int) -> Unit,
        onComplete: (Boolean, File?) -> Unit
    ) {
        val destFile = getLocalFile(context, item)
        if (isDownloaded(context, item)) {
            onComplete(true, destFile)
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            var connection: HttpURLConnection? = null
            var success = false
            val tempFile = File(destFile.absolutePath + ".tmp")

            try {
                var currentUrl = item.downloadUrl
                var redirectCount = 0

                while (redirectCount < 5) {
                    val url = URL(currentUrl)
                    connection = url.openConnection() as HttpURLConnection
                    connection.requestMethod = "GET"
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; SabbehBiKhushue)")
                    connection.connectTimeout = 15000
                    connection.readTimeout = 30000
                    connection.instanceFollowRedirects = false
                    connection.connect()

                    val code = connection.responseCode
                    if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                        code == HttpURLConnection.HTTP_MOVED_TEMP ||
                        code == HttpURLConnection.HTTP_SEE_OTHER ||
                        code == 307 || code == 308) {
                        val next = connection.getHeaderField("Location")
                        connection.disconnect()
                        if (next == null) break
                        currentUrl = URL(url, next).toString()
                        redirectCount++
                        continue
                    }

                    if (code != HttpURLConnection.HTTP_OK) {
                        Log.e(TAG, "Server returned HTTP $code for ${item.downloadUrl}")
                        break
                    }

                    val totalLength = connection.contentLength
                    val input = connection.inputStream
                    val output = FileOutputStream(tempFile)
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    var totalRead = 0L

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalRead += bytesRead
                        if (totalLength > 0) {
                            val percent = ((totalRead * 100) / totalLength).toInt()
                            withContext(Dispatchers.Main) {
                                onProgress(percent.coerceIn(0, 100))
                            }
                        }
                    }

                    output.flush()
                    output.close()
                    input.close()

                    if (destFile.exists()) {
                        destFile.delete()
                    }
                    success = tempFile.renameTo(destFile)
                    break
                }
            } catch (e: Exception) {
                Log.e(TAG, "Download failed for ${item.fileName}: ${e.message}", e)
                if (tempFile.exists()) tempFile.delete()
                success = false
            } finally {
                connection?.disconnect()
            }

            withContext(Dispatchers.Main) {
                onComplete(success, if (success) destFile else null)
            }
        }
    }

    fun playPreview(
        context: Context,
        item: AthanSoundItem,
        onPrepared: (() -> Unit)? = null,
        onCompletion: () -> Unit
    ) {
        stopPreview()

        try {
            previewMediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )

                val localFile = getLocalFile(context, item)
                if (localFile.exists() && localFile.length() > 100_000L) {
                    setDataSource(localFile.absolutePath)
                } else {
                    setDataSource(context, Uri.parse(item.downloadUrl))
                }

                setOnPreparedListener {
                    currentlyPlayingId = item.id
                    start()
                    onPrepared?.invoke()
                }

                setOnCompletionListener {
                    stopPreview()
                    onCompletion()
                }

                setOnErrorListener { _, _, _ ->
                    stopPreview()
                    onCompletion()
                    true
                }

                prepareAsync()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error playing preview: ${e.message}", e)
            stopPreview()
            onCompletion()
        }
    }

    fun stopPreview() {
        try {
            previewMediaPlayer?.let {
                if (it.isPlaying) {
                    it.stop()
                }
                it.release()
            }
        } catch (_: Exception) {}
        previewMediaPlayer = null
        currentlyPlayingId = null
    }

    fun isPlaying(item: AthanSoundItem): Boolean {
        return currentlyPlayingId == item.id && previewMediaPlayer?.isPlaying == true
    }
}
