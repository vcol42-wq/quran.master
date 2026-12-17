package com.sabah.bikhushue

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL

object AppUpdateHelper {
    private const val TAG = "AppUpdateHelper"
    private const val GITHUB_LATEST_RELEASE_API = "https://api.github.com/repos/vcol42-wq/quran.master/releases/latest"
    private const val PREFS_NAME = "app_update_prefs"
    private const val KEY_DISMISSED_TAG = "dismissed_update_tag"
    private const val KEY_LAST_CHECK_TIME = "last_update_check_time"

    data class UpdateInfo(
        val tagName: String,
        val title: String,
        val releaseNotes: String,
        val downloadUrl: String,
        val isNewer: Boolean
    )

    fun checkForUpdate(
        activity: Activity,
        isManual: Boolean = false,
        onCheckComplete: ((UpdateInfo?) -> Unit)? = null
    ) {
        val appContext = activity.applicationContext
        val activityRef = WeakReference(activity)
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val lastCheck = prefs.getLong(KEY_LAST_CHECK_TIME, 0L)

        // For automatic background checks, limit to once every 12 hours
        if (!isManual && (now - lastCheck < 12 * 60 * 60 * 1000L)) {
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val url = URL(GITHUB_LATEST_RELEASE_API)
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 10000
                    setRequestProperty("Accept", "application/vnd.github.v3+json")
                    setRequestProperty("User-Agent", "SabahBikhushue-App")
                }

                if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                    val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(responseText)

                    val tagName = json.optString("tag_name", "").trim()
                    val title = json.optString("name", "تحديث جديد")
                    val body = json.optString("body", "")
                    var htmlUrl = json.optString("html_url", "https://github.com/vcol42-wq/quran.master/releases")

                    // Check for attached .apk asset if available
                    val assetsArray = json.optJSONArray("assets")
                    if (assetsArray != null) {
                        for (i in 0 until assetsArray.length()) {
                            val asset = assetsArray.getJSONObject(i)
                            val name = asset.optString("name", "")
                            if (name.endsWith(".apk", ignoreCase = true)) {
                                val apkUrl = asset.optString("browser_download_url", "")
                                if (apkUrl.isNotEmpty()) {
                                    htmlUrl = apkUrl
                                    break
                                }
                            }
                        }
                    }

                    prefs.edit().putLong(KEY_LAST_CHECK_TIME, now).apply()

                    val isNewer = isVersionNewer(tagName, BuildConfig.VERSION_NAME)
                    val updateInfo = UpdateInfo(
                        tagName = tagName,
                        title = title,
                        releaseNotes = body,
                        downloadUrl = htmlUrl,
                        isNewer = isNewer
                    )

                    withContext(Dispatchers.Main) {
                        val act = activityRef.get()
                        if (act == null || act.isFinishing || act.isDestroyed) return@withContext
                        onCheckComplete?.invoke(updateInfo)
                        if (isNewer) {
                            val dismissedTag = prefs.getString(KEY_DISMISSED_TAG, "")
                            if (isManual || dismissedTag != tagName) {
                                showUpdateDialog(act, updateInfo)
                            }
                        } else if (isManual) {
                            Toast.makeText(act, "أنت تستخدم أحدث إصدار من التطبيق (v${BuildConfig.VERSION_NAME}) ✨", Toast.LENGTH_LONG).show()
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        val act = activityRef.get()
                        if (act != null && !act.isFinishing && !act.isDestroyed) {
                            if (isManual) {
                                Toast.makeText(act, "تعذر التحقق من التحديثات حالياً. يرجى المحاولة لاحقاً.", Toast.LENGTH_SHORT).show()
                            }
                            onCheckComplete?.invoke(null)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Update check failed: ${e.message}")
                withContext(Dispatchers.Main) {
                    val act = activityRef.get()
                    if (act != null && !act.isFinishing && !act.isDestroyed) {
                        if (isManual) {
                            Toast.makeText(act, "تعذر الاتصال بخادم التحديثات. تحقق من اتصال الإنترنت.", Toast.LENGTH_SHORT).show()
                        }
                        onCheckComplete?.invoke(null)
                    }
                }
            }
        }
    }

    private fun showUpdateDialog(activity: Activity, update: UpdateInfo) {
        if (activity.isFinishing || activity.isDestroyed) return

        val message = StringBuilder().apply {
            append("يتوفر إصدار جديد من تطبيق «سبح بخشوع» (${update.tagName}).\n\n")
            if (update.releaseNotes.isNotBlank()) {
                val cleanNotes = update.releaseNotes.take(300)
                append("أبرز التحسينات:\n$cleanNotes\n\n")
            }
            append("هذا التحديث اختياري. هل ترغب في تنزيله الآن؟")
        }.toString()

        AlertDialog.Builder(activity)
            .setTitle("تحديث اختياري جديد 🌟")
            .setMessage(message)
            .setPositiveButton("تحديث الآن 📥") { _, _ ->
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    activity.startActivity(intent)
                } catch (_: Exception) {
                    val fallbackIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/vcol42-wq/quran.master/releases")).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    activity.startActivity(fallbackIntent)
                }
            }
            .setNegativeButton("لاحقاً") { dialog, _ ->
                val prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit().putString(KEY_DISMISSED_TAG, update.tagName).apply()
                dialog.dismiss()
            }
            .setCancelable(true)
            .show()
    }

    private fun isVersionNewer(latestTag: String, currentVersion: String): Boolean {
        try {
            val cleanLatest = latestTag.trim().removePrefix("v").removePrefix("V")
            val cleanCurrent = currentVersion.trim().removePrefix("v").removePrefix("V")

            val latestParts = cleanLatest.split(".").mapNotNull { it.toIntOrNull() }
            val currentParts = cleanCurrent.split(".").mapNotNull { it.toIntOrNull() }

            val maxLen = maxOf(latestParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val l = latestParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
            return false
        } catch (_: Exception) {
            return false
        }
    }
}
