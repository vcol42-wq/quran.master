package com.sabah.bikhushue.utils

import android.content.Context
import android.util.Log
import com.sabah.bikhushue.AppPreferences
import com.sabah.bikhushue.FortiesHadithActivity
import org.json.JSONObject
import java.io.File

/**
 * مدير حماية وحفظ تقدم المستخدم في الأوراد (القرآن، الأذكار، التسبيح، الاستغفار، الصلاة على النبي، الأحاديث)
 * يضمن عدم ضياع التقدم عند تحديث التطبيق أو نقله لجهاز آخر.
 */
object UserProgressBackupManager {

    private const val TAG = "ProgressBackup"
    private const val SNAPSHOT_FILE_NAME = "sabbeh_awrad_progress_backup.json"

    private val PREF_FILES = listOf(
        "app",
        "TasbihCore",
        "SalawatProgress",
        "AzkarProgress",
        FortiesHadithActivity.PREFS_NAME
    )

    fun exportProgressJson(context: Context): String {
        val root = JSONObject()
        root.put("schema", 1)
        root.put("timestamp", System.currentTimeMillis())

        val prefsObj = JSONObject()
        for (name in PREF_FILES) {
            val sp = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
            val mapObj = JSONObject()
            for ((k, v) in sp.all) {
                if (k.contains("api_key", ignoreCase = true)) continue
                val entry = JSONObject()
                when (v) {
                    is Boolean -> { entry.put("t", "b"); entry.put("v", v) }
                    is Int -> { entry.put("t", "i"); entry.put("v", v) }
                    is Long -> { entry.put("t", "l"); entry.put("v", v) }
                    is Float -> { entry.put("t", "f"); entry.put("v", v.toDouble()) }
                    is String -> { entry.put("t", "s"); entry.put("v", v) }
                }
                if (entry.has("t")) mapObj.put(k, entry)
            }
            prefsObj.put(name, mapObj)
        }
        root.put("prefs", prefsObj)
        return root.toString(2)
    }

    fun importProgressJson(context: Context, jsonStr: String): Boolean {
        return try {
            val root = JSONObject(jsonStr)
            val prefsObj = root.optJSONObject("prefs") ?: return false
            for (name in PREF_FILES) {
                val mapObj = prefsObj.optJSONObject(name) ?: continue
                val editor = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
                val keys = mapObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val entry = mapObj.optJSONObject(k) ?: continue
                    when (entry.optString("t")) {
                        "b" -> editor.putBoolean(k, entry.optBoolean("v"))
                        "i" -> editor.putInt(k, entry.optInt("v"))
                        "l" -> editor.putLong(k, entry.optLong("v"))
                        "f" -> editor.putFloat(k, entry.optDouble("v").toFloat())
                        "s" -> editor.putString(k, entry.optString("v"))
                    }
                }
                editor.apply()
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Import progress failed: ${e.message}")
            false
        }
    }

    /**
     * حفظ نسخة احتياطية محلية صامتة في مجلد التطبيق الخارجي (يبقى أحياناً أثناء التحديثات ويُسهل نقله)
     */
    fun saveLocalSnapshot(context: Context): File? {
        return try {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            val file = File(dir, SNAPSHOT_FILE_NAME)
            file.writeText(exportProgressJson(context), Charsets.UTF_8)
            file
        } catch (e: Exception) {
            Log.w(TAG, "Snapshot write skipped: ${e.message}")
            null
        }
    }

    /**
     * استعادة تلقائية ذكية في حال اكتُشف أن بيانات التقدم فارغة مع وجود نسخة محفوظة مسبقاً
     */
    fun restoreSnapshotIfEmpty(context: Context): Boolean {
        val appSp = AppPreferences.app(context)
        val hasExisting = appSp.contains("last_page") ||
            AppPreferences.tasbihCore(context).all.isNotEmpty() ||
            AppPreferences.azkarProgress(context).all.isNotEmpty()
        if (hasExisting) return false

        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val file = File(dir, SNAPSHOT_FILE_NAME)
        if (!file.exists() || file.length() < 20L) return false
        return try {
            importProgressJson(context, file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            false
        }
    }
}
