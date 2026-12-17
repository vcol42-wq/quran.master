package com.sabah.bikhushue

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AssistantActivity : AppCompatActivity() {

    private lateinit var rvChat: RecyclerView
    private lateinit var etInput: EditText
    private lateinit var btnSend: ImageView
    private lateinit var adapter: ChatAdapter
    private val messages = mutableListOf<ChatMessage>()
    private var isWaitingForResponse = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_assistant)

        findViewById<View>(R.id.llAssistantRoot)?.let { root ->
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
                val systemBars = insets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type.systemBars() or 
                    androidx.core.view.WindowInsetsCompat.Type.displayCutout()
                )
                val imeInsets = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())
                val isKeyboardOpen = imeInsets.bottom > 0

                val bottomBar = findViewById<View>(R.id.bottomBarLayout)
                if (isKeyboardOpen) {
                    // Keep layout smooth without hiding the navigation completely
                    v.setPadding(systemBars.left, systemBars.top, systemBars.right, imeInsets.bottom)
                } else {
                    bottomBar?.visibility = View.VISIBLE
                    v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
                }

                if (messages.isNotEmpty() && ::rvChat.isInitialized) {
                    rvChat.post {
                        rvChat.smoothScrollToPosition(messages.size - 1)
                    }
                }

                insets
            }
        }

        val theme = ThemeHelper.getThemeColors(this)
        ThemeHelper.applySystemWindowsColors(this)
        findViewById<View>(R.id.llAssistantRoot)?.setBackgroundColor(theme.bg)

        BottomBarHelper.setupBottomBar(this, onThemeChanged = {
            recreate()
        })

        val tvTitle = findViewById<android.widget.TextView>(R.id.tvAssistantTitle)
        if (tvTitle != null) {
            tvTitle.setTextColor(theme.txt)
        }

        val cvTitleContainer = findViewById<com.google.android.material.card.MaterialCardView>(R.id.cvTitleContainer)
        if (cvTitleContainer != null) {
            cvTitleContainer.setCardBackgroundColor(theme.cardBg)
            cvTitleContainer.strokeColor = theme.bar
            cvTitleContainer.setOnClickListener {
                showApiKeyDialog()
            }
        }

        etInput = findViewById(R.id.etAssistantInput)
        etInput.setTextColor(theme.txt)
        etInput.setHintTextColor(theme.txt and 0x00FFFFFF or 0x66000000)

        rvChat = findViewById(R.id.rvChat)

        val cardInner = findViewById<com.google.android.material.card.MaterialCardView>(R.id.cvInputInner)
        if (cardInner != null) {
            cardInner.setCardBackgroundColor(theme.cardBg)
            cardInner.strokeColor = theme.bar
        }
        
        val cardShadow = findViewById<com.google.android.material.card.MaterialCardView>(R.id.cvInputShadow)
        if (cardShadow != null) {
            cardShadow.setCardBackgroundColor(theme.shadow)
        }

        btnSend = findViewById(R.id.btnSend)
        btnSend.backgroundTintList = android.content.res.ColorStateList.valueOf(theme.bar)
        btnSend.setColorFilter(theme.txt)

        val layoutManager = LinearLayoutManager(this)
        layoutManager.stackFromEnd = false
        rvChat.layoutManager = layoutManager
        
        adapter = ChatAdapter(messages)
        rvChat.adapter = adapter

        // Welcome message
        val welcomeMsg = "السلام عليكم انا مساعدك الذكي في العلوم الشرعية والقرآن الكريم. " +
                "تفضل بسؤالي عن أي تفسير، سبب نزول، حكم تجويدي، أو أذكار. " +
                "لإدخال أو تغيير مفتاح Gemini الخاص بك، اضغط على عنوان 'المساعد الذكي' بالأعلى."
        adapter.addMessage(ChatMessage(welcomeMsg, false))

        etInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (!s.isNullOrBlank()) {
                    if (messages.size == 1 && messages[0].text == welcomeMsg) {
                        messages.clear()
                        adapter.notifyDataSetChanged()
                    }
                } else {
                    if (messages.isEmpty()) {
                        messages.add(ChatMessage(welcomeMsg, false))
                        adapter.notifyDataSetChanged()
                    }
                }
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        btnSend.setOnClickListener {
            val query = etInput.text.toString().trim()
            if (query.isNotEmpty() && !isWaitingForResponse) {
                if (query == "فحص") {
                    runHealthCheck()
                } else {
                    if (messages.size == 1 && messages[0].text.contains("السلام عليكم")) {
                        messages.clear()
                        adapter.notifyDataSetChanged()
                    }
                    sendMessage(query)
                }
            }
        }
    }

    private fun runHealthCheck() {
        adapter.addMessage(ChatMessage("... جاري فحص الاتصال بالمساعد الذكي", false))
        lifecycleScope.launch(Dispatchers.IO) {
            val apiKey = GeminiHelper.getEffectiveApiKey(this@AssistantActivity)
            val (success, msg) = GeminiHelper.testApiKey(this@AssistantActivity, apiKey)
            
            withContext(Dispatchers.Main) {
                val status = StringBuilder("📊 تقرير الفحص:\n\n")
                status.append(if (apiKey.isNotEmpty()) "✅ المفتاح الشخصي: مسجل\n" else "⚠️ المفتاح الشخصي: غير مسجل (يرجى إدخاله في الإعدادات)\n")
                status.append(if (success) "✅ حالة الخدمة: متصلة بنجاح\n" else "❌ حالة الخدمة: $msg\n")
                status.append("\n(ملاحظة: خدمة Gemini AI تعتمد على دعم Google المتاح في دولتك).")
                messages[messages.size - 1] = ChatMessage(status.toString(), false)
                adapter.notifyItemChanged(messages.size - 1)
            }
        }
    }

    private fun sendMessage(query: String) {
        val sp = getSharedPreferences("app", Context.MODE_PRIVATE)
        val apiKey = GeminiHelper.getEffectiveApiKey(this)

        // Capture previous conversation history with strict validation
        val validHistory = mutableListOf<Pair<String, Boolean>>()
        for (msg in messages) {
            if (msg.text.startsWith("... جاري") || 
                msg.text.contains("تعذر الاتصال") || 
                msg.text.contains("عذراً") || 
                msg.text.contains("مفتاح API غير صالح") || 
                msg.text.contains("تقارير الفحص") ||
                msg.text.contains("السلام عليكم انا مساعدك الذكي")) {
                continue
            }
            if (validHistory.isEmpty()) {
                if (msg.isUser) validHistory.add(Pair(msg.text, true))
            } else {
                val lastIsUser = validHistory.last().second
                if (msg.isUser != lastIsUser) {
                    validHistory.add(Pair(msg.text, msg.isUser))
                }
            }
        }
        if (validHistory.isNotEmpty() && validHistory.last().second) {
            validHistory.removeAt(validHistory.size - 1)
        }

        etInput.setText("")
        isWaitingForResponse = true
        adapter.addMessage(ChatMessage(query, true))
        rvChat.smoothScrollToPosition(messages.size - 1)
        
        // Add loading placeholder
        val loadingIndex = messages.size
        adapter.addMessage(ChatMessage("... جاري الكتابة", false))
        rvChat.smoothScrollToPosition(messages.size - 1)

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val responseText = GeminiHelper.queryGeminiChat(this@AssistantActivity, "", validHistory, query)
                withContext(Dispatchers.Main) {
                    isWaitingForResponse = false
                    messages[loadingIndex] = ChatMessage(responseText, false)
                    adapter.notifyItemChanged(loadingIndex)
                    rvChat.smoothScrollToPosition(messages.size - 1)
                    processFinalResponse(responseText)
                }
            } catch (e: Exception) {
                Log.e("Assistant", "Firebase Vertex AI query failed", e)
                withContext(Dispatchers.Main) {
                    val rawErr = e.localizedMessage ?: e.toString()
                    val friendlyErr = when {
                        rawErr.contains("API has not been used", ignoreCase = true) || 
                        rawErr.contains("disabled", ignoreCase = true) ||
                        rawErr.contains("unexpected", ignoreCase = true) ->
                            "خدمة Vertex AI غير مفعّلة في مشروع Firebase حتى الآن.\n\nيرجى الدخول على Firebase Console -> قسم Build -> اختر (Vertex AI in Firebase) والضغط على (Get started / البدء)."
                        rawErr.contains("Quota", ignoreCase = true) || rawErr.contains("429") ->
                            "تم تجاوز حد الاستخدام المتاح المؤقت. يرجى المحاولة بعد قليل."
                        rawErr.contains("location", ignoreCase = true) ->
                            "الخدمة غير متوفرة في منطقتك الجغرافية حالياً."
                        else -> "عذراً، تعذر الاتصال بالمساعد الذكي عبر Firebase Vertex AI.\n\nالتفاصيل: $rawErr"
                    }
                    messages[loadingIndex] = ChatMessage(friendlyErr, false)
                    adapter.notifyItemChanged(loadingIndex)
                    isWaitingForResponse = false
                }
            }
        }
    }

    private fun processFinalResponse(text: String) {
        val sp = getSharedPreferences("app", Context.MODE_PRIVATE)
        var needsRecreate = false
        
        when {
            text.contains("[THEME_DARK]") -> {
                sp.edit().putString("bg_color", "#121212").putString("txt_color", "#E0E0E0").putString("bar_color", "#1E1E1E").apply()
                needsRecreate = true
            }
            text.contains("[THEME_LIGHT]") -> {
                sp.edit().putString("bg_color", "#FDFBF7").putString("txt_color", "#212121").putString("bar_color", "#F9F6F0").apply()
                needsRecreate = true
            }
            text.contains("[THEME_BLUE]") -> {
                sp.edit().putString("bg_color", "#E3F2FD").putString("txt_color", "#0D47A1").putString("bar_color", "#BBDEFB").apply()
                needsRecreate = true
            }
            text.contains("[THEME_GREEN]") -> {
                sp.edit().putString("bg_color", "#E0F2F1").putString("txt_color", "#004D40").putString("bar_color", "#B2DFDB").apply()
                needsRecreate = true
            }
            text.contains("[THEME_PINK]") -> {
                sp.edit().putString("bg_color", "#FCE4EC").putString("txt_color", "#880E4F").putString("bar_color", "#F8BBD0").apply()
                needsRecreate = true
            }
            text.contains("[THEME_LUNAR]") -> {
                sp.edit().putString("bg_color", "#455A64").putString("txt_color", "#FDF5E6").putString("bar_color", "#37474F").apply()
                needsRecreate = true
            }
            text.contains("[THEME_CRIMSON]") -> {
                sp.edit().putString("bg_color", "#FBF3F4").putString("txt_color", "#9C143A").putString("bar_color", "#F0D5DA").apply()
                needsRecreate = true
            }
            text.contains("[TOGGLE_TAJWEED]") -> {
                needsRecreate = true
            }
        }

        if (needsRecreate) {
            val intent = android.content.Intent(this, HomeActivity::class.java)
            intent.flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }
    }

    private fun showApiKeyDialog() {
        val etKey = EditText(this).apply {
            hint = "أدخل مفتاح Gemini هنا (يبدأ بـ AIzaSy)..."
            setText(SecurePreferences.getUserApiKey(this@AssistantActivity) ?: "")
            setPadding(40, 30, 40, 30)
            textSize = 15f
        }
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("إدخال / تغيير مفتاح Gemini API")
            .setMessage("يمكنك الحصول على مفتاحك المجاني بسهولة وبدون شروط من موقع Google AI Studio:")
            .setView(etKey)
            .setPositiveButton("حفظ واختبار") { _, _ ->
                val newKey = etKey.text.toString().trim()
                SecurePreferences.saveUserApiKey(this, newKey)
                val testDialog = androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("اختبار المفتاح")
                    .setMessage("جاري الاتصال واختبار المفتاح...")
                    .setCancelable(false)
                    .create()
                testDialog.show()
                lifecycleScope.launch(Dispatchers.Main) {
                    val (success, msg) = GeminiHelper.testApiKey(this@AssistantActivity, newKey)
                    testDialog.dismiss()
                    androidx.appcompat.app.AlertDialog.Builder(this@AssistantActivity)
                        .setTitle(if (success) "نجاح الاتصال ✅" else "فشل الاتصال ❌")
                        .setMessage(msg)
                        .setPositiveButton("حسناً", null)
                        .show()
                }
            }
            .setNegativeButton("إلغاء", null)
            .setNeutralButton("الحصول على مفتاح") { _, _ ->
                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://aistudio.google.com/app/apikey"))
                startActivity(intent)
            }
            .show()
    }
}
