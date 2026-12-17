package com.sabah.bikhushue

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

object SecurePreferences {
    private const val PREF_NAME = "secure_app_prefs"

    fun getPrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                context.applicationContext,
                PREF_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            android.util.Log.e("SecurePreferences", "EncryptedSharedPreferences failed, falling back to standard prefs: ${e.message}")
            context.applicationContext.getSharedPreferences("fallback_app_prefs", Context.MODE_PRIVATE)
        }
    }

    fun saveUserApiKey(context: Context, key: String) {
        getPrefs(context).edit().putString("user_custom_api_key", key.trim()).apply()
    }

    fun getUserApiKey(context: Context): String? {
        return getPrefs(context).getString("user_custom_api_key", null)?.trim()
            ?.ifEmpty { null }
    }

    fun deleteUserApiKey(context: Context) {
        getPrefs(context).edit()
            .remove("user_custom_api_key")
            .remove("user_api_key")
            .apply()
    }

    // للمطابقة مع الكود السابق
    fun saveApiKey(context: Context, key: String) {
        saveUserApiKey(context, key)
    }

    fun deleteApiKey(context: Context) {
        deleteUserApiKey(context)
    }

    fun getApiKey(context: Context): String? {
        return getUserApiKey(context) ?: getPrefs(context).getString("user_api_key", null)?.trim()?.ifEmpty { null }
    }

    fun getEffectiveApiKey(context: Context): String {
        return getUserApiKey(context) ?: getPrefs(context).getString("user_api_key", null)?.trim() ?: ""
    }

    fun saveWorkingModel(context: Context, key: String, model: String) {
        val hash = key.takeLast(10) // Simple key identifier
        getPrefs(context).edit().putString("working_model_$hash", model).apply()
    }

    fun getWorkingModel(context: Context, key: String): String? {
        val hash = key.takeLast(10)
        return getPrefs(context).getString("working_model_$hash", null)
    }
}
