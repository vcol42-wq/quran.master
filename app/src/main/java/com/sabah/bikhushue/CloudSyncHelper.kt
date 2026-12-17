package com.sabah.bikhushue

import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.DocumentSnapshot

object CloudSyncHelper {
    private const val TAG = "CloudSyncHelper"
    private val db get() = FirebaseFirestore.getInstance()
    private val auth get() = FirebaseAuth.getInstance()

    fun syncDataToCloud(context: Context) {
        val user = auth.currentUser ?: return
        val userId = user.uid

        val appPrefs = AppPreferences.app(context)
        val corePrefs = AppPreferences.tasbihCore(context)
        val salawatPrefs = AppPreferences.salawatProgress(context)

        val data = mutableMapOf<String, Any>()
        
        data["user_email"] = user.email ?: ""
        data["user_display_name"] = user.displayName ?: ""
        data["last_page"] = appPrefs.getInt("last_page", 0)
        data["khatma_page"] = appPrefs.getInt("khatma_page", 0)
        data["bg_color"] = appPrefs.getString("bg_color", "#121212") ?: "#121212"
        data["txt_color"] = appPrefs.getString("txt_color", "#E0E0E0") ?: "#E0E0E0"
        data["bar_color"] = appPrefs.getString("bar_color", "#1E1E1E") ?: "#1E1E1E"
        data["separator_type"] = appPrefs.getString("separator_type", "PAGE") ?: "PAGE"
        data["translation_lang"] = appPrefs.getString("translation_lang", "none") ?: "none"
        data["sound_on"] = appPrefs.getBoolean("sound_on", true)
        data["vibration_on"] = appPrefs.getBoolean("vibration_on", true)
        data["athan_latitude"] = appPrefs.getFloat("athan_latitude", 0f).toDouble()
        data["athan_longitude"] = appPrefs.getFloat("athan_longitude", 0f).toDouble()
        
        val prayers = listOf("SUHOOR", "FAJR", "DHUHR", "ASR", "MAGHRIB", "ISHA")
        prayers.forEach { p ->
            data["offset_$p"] = corePrefs.getInt("offset_$p", 0)
        }

        data["salawat_count"] = salawatPrefs.getInt("salawat_count", 0)
        data["salawat_rounds"] = salawatPrefs.getInt("salawat_rounds", 0)
        data["istighfar_count"] = salawatPrefs.getInt("istighfar_count", 0)
        data["istighfar_rounds"] = salawatPrefs.getInt("istighfar_rounds", 0)

        db.collection("users").document(userId)
            .set(data, SetOptions.merge())
            .addOnSuccessListener { Log.d(TAG, "Data synced to cloud") }
            .addOnFailureListener { e -> Log.e(TAG, "Sync failed: ${e.message}") }
    }

    private fun toInt(value: Any?, default: Int = 0): Int = when (value) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull() ?: default
        else -> default
    }

    private fun toFloat(value: Any?, default: Float = 0f): Float = when (value) {
        is Number -> value.toFloat()
        is String -> value.toFloatOrNull() ?: default
        else -> default
    }

    fun restoreDataFromCloud(context: Context, onComplete: () -> Unit = {}) {
        val user = auth.currentUser ?: return
        val userId = user.uid

        db.collection("users").document(userId).get()
            .addOnSuccessListener { doc: DocumentSnapshot ->
                if (doc.exists()) {
                    val appPrefs = AppPreferences.app(context).edit()
                    val corePrefs = AppPreferences.tasbihCore(context).edit()
                    val salawatPrefs = AppPreferences.salawatProgress(context).edit()

                    doc.data?.forEach { (key, value) ->
                        when {
                            key == "last_page" || key == "khatma_page" -> appPrefs.putInt(key, toInt(value))
                            key == "bg_color" || key == "txt_color" || key == "bar_color" || key == "separator_type" || key == "translation_lang" -> {
                                if (value is String) appPrefs.putString(key, value)
                            }
                            key == "sound_on" || key == "vibration_on" -> {
                                if (value is Boolean) appPrefs.putBoolean(key, value)
                            }
                            key == "athan_latitude" || key == "athan_longitude" -> {
                                appPrefs.putFloat(key, toFloat(value))
                            }
                            key.startsWith("offset_") -> corePrefs.putInt(key, toInt(value))
                            key.contains("count") || key.contains("rounds") -> salawatPrefs.putInt(key, toInt(value))
                        }
                    }
                    appPrefs.apply()
                    corePrefs.apply()
                    salawatPrefs.apply()
                    onComplete()
                } else {
                    onComplete()
                }
            }
            .addOnFailureListener {
                onComplete()
            }
    }

    fun authenticateWithEmail(
        context: Context,
        email: String,
        pass: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (email.isBlank() || pass.isBlank()) {
            onError("يرجى إدخال البريد الإلكتروني وكلمة المرور بشكل صحيح")
            return
        }
        if (pass.length < 6) {
            onError("كلمة المرور يجب أن تكون 6 أحرف على الأقل")
            return
        }

        auth.signInWithEmailAndPassword(email, pass)
            .addOnSuccessListener { result ->
                val user = result.user
                restoreDataFromCloud(context) {
                    syncDataToCloud(context)
                    onSuccess(user?.email ?: email)
                }
            }
            .addOnFailureListener { signInError ->
                // إذا لم يكن الحساب موجوداً، حاول إنشائه تلقائياً
                auth.createUserWithEmailAndPassword(email, pass)
                    .addOnSuccessListener { regResult ->
                        val newUser = regResult.user
                        syncDataToCloud(context)
                        onSuccess(newUser?.email ?: email)
                    }
                    .addOnFailureListener { regError ->
                        val msg = when {
                            regError.message?.contains("email address is already in use") == true ->
                                "كلمة المرور غير صحيحة لهذا البريد الإلكتروني"
                            regError.message?.contains("badly formatted") == true ->
                                "صيغة البريد الإلكتروني غير صحيحة"
                            else -> signInError.localizedMessage ?: regError.localizedMessage ?: "فشلت عملية تسجيل الدخول"
                        }
                        onError(msg)
                    }
            }
    }
}

