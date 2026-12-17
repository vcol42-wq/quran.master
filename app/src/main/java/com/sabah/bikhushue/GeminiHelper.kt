package com.sabah.bikhushue

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object GeminiHelper {

    const val SUPABASE_URL = "https://hywewsfxlxouxjpbkmgr.supabase.co"
    const val SUPABASE_ANON_KEY = "sb_publishable_sgbTWOV4y_2V-8Hfr_Hu5A_N_9ZCZ6M"
    const val SUPABASE_FUNCTION_NAME = "quran-tadabbur"

    private val CANDIDATE_MODELS = listOf(
        "gemini-2.0-flash",
        "gemini-1.5-flash",
        "gemini-2.5-flash-preview",
        "gemini-1.5-pro"
    )

    fun getEffectiveApiKey(context: Context): String {
        return SecurePreferences.getEffectiveApiKey(context)
    }

    suspend fun queryGemini(
        context: Context,
        apiKey: String,
        prompt: String
    ): String = queryGeminiChat(context, apiKey, emptyList(), prompt)

    suspend fun queryGeminiChat(
        context: Context,
        apiKey: String,
        history: List<Pair<String, Boolean>>,
        newPrompt: String
    ): String = withContext(Dispatchers.IO) {
        val effectiveKey = if (apiKey.isNotBlank()) apiKey else getEffectiveApiKey(context)

        // 1. First Attempt: Supabase Cloud Edge Function (Bypasses Geoblocking)
        try {
            val supabaseResponse = querySupabaseEdgeFunction(history, newPrompt, effectiveKey)
            if (supabaseResponse.isNotBlank()) {
                return@withContext supabaseResponse
            }
        } catch (se: Exception) {
            Log.w("GeminiHelper", "Supabase edge function call failed, falling back to direct API: ${se.message}")
        }

        // 2. Second Attempt: Direct Google Gemini API call with candidate models
        if (effectiveKey.isBlank()) {
            throw Exception("يرجى إدخال مفتاح Gemini API الخاص بك من الإعدادات أو بالضغط على عنوان المساعد بالأعلى للبدء.")
        }

        val systemInstruction = "أنت مساعد إسلامي ذكي ومتخصص في القرآن الكريم، التفسير، علوم التجويد، الأذكار والعلوم الشرعية. أجب بلطف وإيجاز باللغة العربية الفصحى الموثوقة."

        val contentsArray = JSONArray()

        // Append conversation history
        for ((text, isUser) in history.takeLast(6)) {
            val role = if (isUser) "user" else "model"
            contentsArray.put(
                JSONObject().apply {
                    put("role", role)
                    put("parts", JSONArray().put(JSONObject().put("text", text)))
                }
            )
        }

        // Current user prompt
        val fullPrompt = if (contentsArray.length() == 0) {
            "$systemInstruction\n\nالسؤال: $newPrompt"
        } else {
            newPrompt
        }

        contentsArray.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", fullPrompt)))
            }
        )

        val requestBody = JSONObject().apply {
            put("contents", contentsArray)
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.7)
                put("maxOutputTokens", 1000)
            })
        }
        val requestBytes = requestBody.toString().toByteArray(Charsets.UTF_8)

        // Try candidate models in order
        var lastException: Exception? = null
        for (model in CANDIDATE_MODELS) {
            try {
                val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$effectiveKey"
                val url = URL(endpoint)
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    doOutput = true
                    connectTimeout = 20000
                    readTimeout = 20000
                }

                conn.outputStream.use { it.write(requestBytes) }

                val responseCode = conn.responseCode
                if (responseCode == 200) {
                    val responseText = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(responseText)
                    val candidates = json.optJSONArray("candidates")
                    val firstCandidate = candidates?.optJSONObject(0)
                    val content = firstCandidate?.optJSONObject("content")
                    val parts = content?.optJSONArray("parts")
                    val text = parts?.optJSONObject(0)?.optString("text") ?: "لم يتم استلام نص الإجابة."
                    return@withContext text
                } else {
                    val errText = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                    Log.w("GeminiHelper", "Model $model returned error code $responseCode: $errText")
                    if (responseCode == 404) {
                        continue
                    } else if (responseCode == 400 || responseCode == 403) {
                        if (errText.contains("location", ignoreCase = true) || errText.contains("country", ignoreCase = true) || errText.contains("User location", ignoreCase = true)) {
                            throw Exception("خدمة Gemini API محظورة في منطقتك الجغرافية الحالية من قِبل Google. يمكنك تفعيل وكيل / VPN أو تشغيل دالة Supabase السحابية للاتصال بنجاح.")
                        }
                        throw Exception("مفتاح API غير صالح أو غير مفعّل. يرجى التأكد من نسخه بشكل صحيح من Google AI Studio.")
                    } else if (responseCode == 429) {
                        throw Exception("تم تجاوز الحصة المجانية المتاحة للمفتاح (Rate Limit). يرجى المحاولة بعد قليل.")
                    } else {
                        lastException = Exception("خطأ أثناء الاتصال بالذكاء الاصطناعي ($responseCode): $errText")
                    }
                }
            } catch (e: Exception) {
                if (e.message?.contains("منطقتك الجغرافية") == true || e.message?.contains("مفتاح API غير صالح") == true) {
                    throw e
                }
                lastException = e
            }
        }

        throw lastException ?: Exception("تعذر الاتصال بخدمة Gemini. يرجى التحقق من اتصال الإنترنت ومفتاح API.")
    }

    private fun querySupabaseEdgeFunction(
        history: List<Pair<String, Boolean>>,
        prompt: String,
        apiKey: String
    ): String {
        val functionNames = listOf(SUPABASE_FUNCTION_NAME, "gemini-tadabbur")
        var lastErr: String? = null

        val historyArray = JSONArray()
        for ((text, isUser) in history.takeLast(6)) {
            historyArray.put(
                JSONObject().apply {
                    put("text", text)
                    put("isUser", isUser)
                }
            )
        }

        val body = JSONObject().apply {
            put("prompt", prompt)
            put("history", historyArray)
            if (apiKey.isNotBlank()) put("apiKey", apiKey)
        }
        val requestBytes = body.toString().toByteArray(Charsets.UTF_8)

        for (func in functionNames) {
            try {
                val endpoint = "$SUPABASE_URL/functions/v1/$func"
                val url = URL(endpoint)
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("apikey", SUPABASE_ANON_KEY)
                    setRequestProperty("Authorization", "Bearer $SUPABASE_ANON_KEY")
                    doOutput = true
                    connectTimeout = 15000
                    readTimeout = 25000
                }

                conn.outputStream.use { it.write(requestBytes) }

                val code = conn.responseCode
                if (code == 200) {
                    val resp = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(resp)
                    val text = when {
                        json.has("result") && json.optString("result").isNotBlank() -> json.optString("result")
                        json.has("text") && json.optString("text").isNotBlank() -> json.optString("text")
                        json.has("response") && json.optString("response").isNotBlank() -> json.optString("response")
                        json.has("message") && json.optString("message").isNotBlank() -> json.optString("message")
                        else -> ""
                    }
                    if (text.isNotBlank()) return text
                } else {
                    val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                    lastErr = "Supabase Function Error ($code): $err"
                    if (code == 404) {
                        continue // Try next function name
                    }
                }
            } catch (e: Exception) {
                lastErr = e.message
            }
        }

        throw Exception(lastErr ?: "تعذر استدعاء دالة Supabase السحابية")
    }

    suspend fun testApiKey(context: Context, apiKeyToTest: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val response = queryGeminiChat(context, apiKeyToTest, emptyList(), "مرحبا، هل الخدمة تعمل؟ كلمة واحدة فقط.")
            if (response.isNotBlank()) {
                Pair(true, "تم الاتصال بنجاح بالذكاء الاصطناعي (عبر السحابة)! الخدمة جاهزة للاستخدام.")
            } else {
                Pair(false, "تم الاتصال ولكن لم يتم استلام رد.")
            }
        } catch (e: Exception) {
            Pair(false, e.message ?: "فشل الاتصال.")
        }
    }
}
