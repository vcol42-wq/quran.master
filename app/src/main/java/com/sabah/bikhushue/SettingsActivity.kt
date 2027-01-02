package com.sabah.bikhushue

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.card.MaterialCardView
import com.google.android.material.switchmaterial.SwitchMaterial
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var spinnerTheme: Spinner
    private lateinit var spinnerTranslation: Spinner
    private lateinit var cvSpinnerCard: MaterialCardView
    private lateinit var cvTranslationCard: MaterialCardView
    private var isBindingSpinners = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settingsRoot)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            // جعل الهيدر يمتد بسلاسة خلف شريط الحالة العلوي بنفس لون الشريط دون أي فجوة بيضاء
            val header = findViewById<View>(R.id.settingsHeader)
            if (header != null) {
                val baseH = (56 * resources.displayMetrics.density).toInt()
                header.layoutParams.height = baseH + systemBars.top
                header.setPadding(header.paddingLeft, systemBars.top, header.paddingRight, 0)
                header.requestLayout()
            }
            insets
        }

        setupSettingsUI()
        applyCurrentTheme()
    }

    private fun applyCurrentTheme() {
        val themeColors = ThemeHelper.getThemeColors(this)
        val accentColor = if (themeColors.isDark && androidx.core.graphics.ColorUtils.calculateLuminance(themeColors.stroke) < 0.2) {
            Color.parseColor("#E6D5A7")
        } else {
            themeColors.stroke
        }
        val innerSurface = androidx.core.graphics.ColorUtils.blendARGB(themeColors.cardBg, themeColors.bg, 0.4f)
        val primaryBtnBg = if (themeColors.isDark) accentColor else themeColors.txt
        val primaryBtnTxt = if (androidx.core.graphics.ColorUtils.calculateLuminance(primaryBtnBg) > 0.45) {
            Color.parseColor("#1A1A1A")
        } else {
            Color.WHITE
        }
        val secondaryBtnBg = themeColors.bar
        val secondaryBtnTxt = if (androidx.core.graphics.ColorUtils.calculateLuminance(secondaryBtnBg) > 0.45) {
            themeColors.txt
        } else {
            Color.WHITE
        }

        // ضبط ألوان شريط الحالة العلوي وأيقوناته تلقائياً بحسب لون الهيدر الفعلي لمنع اختفاء الأيقونات
        ThemeHelper.applySystemWindowsColors(this, statusBarBgOverride = themeColors.bar)

        val root = findViewById<View>(R.id.settingsRoot)
        root?.setBackgroundColor(themeColors.bg)

        val settingsHeader = findViewById<View>(R.id.settingsHeader)
        settingsHeader?.setBackgroundColor(themeColors.bar)

        val headerTxtColor = if (androidx.core.graphics.ColorUtils.calculateLuminance(themeColors.bar) > 0.45) {
            themeColors.txt
        } else {
            Color.WHITE
        }
        findViewById<TextView>(R.id.tvSettingsTitle)?.setTextColor(headerTxtColor)
        findViewById<ImageView>(R.id.btnBackSettings)?.setColorFilter(headerTxtColor)

        // 1. البطاقات الرئيسية تتبع الثيم بالكامل
        val mainCards = listOf(
            R.id.cvQuickModesCard,
            R.id.cvAppearanceCard,
            R.id.cvReadingCard,
            R.id.cvReviewModeCard,
            R.id.cvAudioCard,
            R.id.cvAiCard,
            R.id.cvDesktopCard
        )
        mainCards.forEach { id ->
            findViewById<MaterialCardView>(id)?.apply {
                setCardBackgroundColor(themeColors.cardBg)
                strokeColor = accentColor
            }
        }

        // 2. البطاقات الداخلية وحقول الإدخال والأزرار الثانوية تتبع الثيم بالكامل
        val innerCards = listOf(
            R.id.cvCarModeCard,
            R.id.cvWatchModeCard,
            R.id.cvProgressBackupCard,
            R.id.cvSpinnerCard,
            R.id.cvTranslationCard,
            R.id.btnLocationSettings,
            R.id.cvApiKeyCard,
            R.id.cvUserGuideCard,
            R.id.cvPrivacyCard,
            R.id.cvAboutCard
        )
        innerCards.forEach { id ->
            findViewById<MaterialCardView>(id)?.apply {
                setCardBackgroundColor(innerSurface)
                strokeColor = androidx.core.graphics.ColorUtils.setAlphaComponent(accentColor, 160)
            }
        }

        // 3. تلوين كافة النصوص والأزرار داخل البطاقات بشكل متناغم مع الثيم
        val excludedButtonIds = setOf(
            R.id.btnSaveSettings,
            R.id.tvSettingsTitle,
            R.id.btnDesktopStore,
            R.id.btnDesktopDirect,
            R.id.btnWhatsAppChannel,
            R.id.btnCheckAppUpdate,
            R.id.btnTestSaveApiKey,
            R.id.btnDeleteApiKey
        )
        fun updateTextColors(viewGroup: ViewGroup) {
            for (i in 0 until viewGroup.childCount) {
                val child = viewGroup.getChildAt(i)
                if (child.id in excludedButtonIds) continue
                when (child) {
                    is EditText -> {
                        child.setTextColor(themeColors.txt)
                        child.setHintTextColor(androidx.core.graphics.ColorUtils.setAlphaComponent(themeColors.txt, 140))
                    }
                    is RadioButton -> {
                        child.setTextColor(themeColors.txt)
                        child.buttonTintList = android.content.res.ColorStateList.valueOf(accentColor)
                    }
                    is SwitchMaterial -> {
                        child.setTextColor(themeColors.txt)
                    }
                    is TextView -> {
                        child.setTextColor(themeColors.txt)
                    }
                    is ViewGroup -> updateTextColors(child)
                }
            }
        }
        val mainContent = findViewById<ViewGroup>(R.id.settingsRoot)
        if (mainContent != null) updateTextColors(mainContent)

        findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.tilApiKey)?.apply {
            setHelperTextColor(android.content.res.ColorStateList.valueOf(
                androidx.core.graphics.ColorUtils.setAlphaComponent(themeColors.txt, 190)
            ))
        }
        findViewById<ImageView>(R.id.ivDesktopCardIcon)?.setColorFilter(accentColor)

        // 4. تلوين بطاقات وأزرار الإعلانات/الدعم/التحديثات والحفظ لتتوافق تماماً مع الثيم بدلاً من اللون الأخضر الثابت
        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnDesktopStore)?.apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(primaryBtnBg)
            setTextColor(primaryBtnTxt)
            iconTint = android.content.res.ColorStateList.valueOf(primaryBtnTxt)
        }
        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnDesktopDirect)?.apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(secondaryBtnBg)
            setTextColor(secondaryBtnTxt)
            iconTint = android.content.res.ColorStateList.valueOf(secondaryBtnTxt)
            strokeWidth = (1.2f * resources.displayMetrics.density).toInt()
            strokeColor = android.content.res.ColorStateList.valueOf(accentColor)
        }
        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnWhatsAppChannel)?.apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(secondaryBtnBg)
            setTextColor(secondaryBtnTxt)
            iconTint = android.content.res.ColorStateList.valueOf(accentColor)
            strokeWidth = (1.2f * resources.displayMetrics.density).toInt()
            strokeColor = android.content.res.ColorStateList.valueOf(accentColor)
        }
        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnCheckAppUpdate)?.apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(innerSurface)
            setTextColor(themeColors.txt)
            strokeWidth = (1.2f * resources.displayMetrics.density).toInt()
            strokeColor = android.content.res.ColorStateList.valueOf(accentColor)
        }
        findViewById<com.google.android.material.button.MaterialButton>(R.id.btnTestSaveApiKey)?.apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(primaryBtnBg)
            setTextColor(primaryBtnTxt)
        }
        findViewById<MaterialCardView>(R.id.cvSaveSettingsCard)?.setCardBackgroundColor(primaryBtnBg)
        findViewById<TextView>(R.id.btnSaveSettings)?.setTextColor(primaryBtnTxt)

        val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)

        val spinnerTextColor = themeColors.txt
        val spinnerDropdownBg = themeColors.dropdownBg
        val themes = arrayOf("ليلي", "قمري", "كريمي", "زمردي", "سماوي", "زهري", "قرمزي", "عنابي ملكي")
        val spinnerAdapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, themes) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(spinnerTextColor)
                v.setBackgroundColor(Color.TRANSPARENT)
                v.gravity = Gravity.CENTER
                v.textSize = 14f
                v.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_dropdown_chevron, 0)
                androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(
                    v, android.content.res.ColorStateList.valueOf(spinnerTextColor)
                )
                return v
            }
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.setBackgroundColor(spinnerDropdownBg)
                v.setTextColor(spinnerTextColor)
                v.gravity = Gravity.CENTER
                v.setPadding(16, 24, 16, 24)
                return v
            }
        }
        if (::spinnerTheme.isInitialized) {
            isBindingSpinners = true
            spinnerTheme.adapter = spinnerAdapter
            spinnerTheme.setPopupBackgroundDrawable(ColorDrawable(spinnerDropdownBg))

            val currentBg = prefs.getString("bg_color", "#121212")
            spinnerTheme.setSelection(when (currentBg) {
                "#121212" -> 0
                "#455A64", "#37474F", "#263238", "#D4CEC4" -> 1
                "#FDFBF7" -> 2
                "#E0F2F1" -> 3
                "#E3F2FD" -> 4
                "#FFF0F5", "#FCE4EC" -> 5
                "#FBF3F4" -> 6
                "#581825", "#4A0E17", "#800020" -> 7
                else -> 0
            }, false)
            spinnerTheme.post { isBindingSpinners = false }
        }

        val translations = arrayOf("بدون ترجمة", "التفسير الميسر (العربية)", "الإنجليزية (English)", "الإندونيسية (Indonesian)")
        val transAdapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, translations) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(spinnerTextColor)
                v.setBackgroundColor(Color.TRANSPARENT)
                v.gravity = Gravity.CENTER
                v.textSize = 14f
                v.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_dropdown_chevron, 0)
                androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(
                    v, android.content.res.ColorStateList.valueOf(spinnerTextColor)
                )
                return v
            }
            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.setBackgroundColor(spinnerDropdownBg)
                v.setTextColor(spinnerTextColor)
                v.gravity = Gravity.CENTER
                v.setPadding(16, 24, 16, 24)
                return v
            }
        }
        if (::spinnerTranslation.isInitialized) {
            spinnerTranslation.adapter = transAdapter
            spinnerTranslation.setPopupBackgroundDrawable(ColorDrawable(spinnerDropdownBg))

            val currentTranslation = prefs.getString("translation_lang", "none")
            spinnerTranslation.setSelection(when (currentTranslation) {
                "ar" -> 1
                "en" -> 2
                "id" -> 3
                else -> 0
            })
        }
    }

    private fun setupSettingsUI() {
        findViewById<ImageView>(R.id.btnBackSettings)?.setOnClickListener { finish() }

        spinnerTheme = findViewById(R.id.spinnerTheme)
        spinnerTranslation = findViewById(R.id.spinnerTranslation)
        cvSpinnerCard = findViewById(R.id.cvSpinnerCard)
        cvTranslationCard = findViewById(R.id.cvTranslationCard)

        val rgSeparatorType = findViewById<RadioGroup>(R.id.rgSeparatorType)
        val rbSeparatorKhatma29 = findViewById<RadioButton>(R.id.rbSeparatorKhatma29)
        val rbSeparatorKhatma30 = findViewById<RadioButton>(R.id.rbSeparatorKhatma30)
        val rbSeparatorHizb = findViewById<RadioButton>(R.id.rbSeparatorHizb)
        val rbSeparatorManzil = findViewById<RadioButton>(R.id.rbSeparatorManzil)
        val rbSeparatorNone = findViewById<RadioButton>(R.id.rbSeparatorNone)

        val switchSound = findViewById<SwitchMaterial>(R.id.switchSound)
        val switchVibration = findViewById<SwitchMaterial>(R.id.switchVibration)
        val switchAzan = findViewById<SwitchMaterial>(R.id.switchAzan)
        val switchKeepScreenOn = findViewById<SwitchMaterial>(R.id.switchKeepScreenOn)
        val btnLocationSettings = findViewById<View>(R.id.btnLocationSettings)

        val etApiKey = findViewById<EditText>(R.id.etApiKey)
        val tilApiKey = findViewById<com.google.android.material.textfield.TextInputLayout>(R.id.tilApiKey)
        val tvGetApiKey = findViewById<TextView>(R.id.tvGetApiKey)
        val btnPrivacyPolicy = findViewById<View>(R.id.btnPrivacyPolicy)
        val btnAboutApp = findViewById<View>(R.id.btnAboutApp)
        val btnSave = findViewById<TextView>(R.id.btnSaveSettings)

        val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)

        spinnerTheme.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
                if (isBindingSpinners) return
                val newBg = when (position) {
                    0 -> "#121212"
                    1 -> "#455A64"
                    2 -> "#FDFBF7"
                    3 -> "#E0F2F1"
                    4 -> "#E3F2FD"
                    5 -> "#FFF0F5"
                    6 -> "#FBF3F4"
                    7 -> "#581825"
                    else -> "#121212"
                }
                if (newBg != prefs.getString("bg_color", "#121212")) {
                    when (position) {
                        0 -> applyThemeToPrefs(prefs, "#121212", "#E0E0E0", "#1E1E1E")
                        1 -> applyThemeToPrefs(prefs, "#455A64", "#FDF5E6", "#37474F")
                        2 -> applyThemeToPrefs(prefs, "#FDFBF7", "#212121", "#F9F6F0")
                        3 -> applyThemeToPrefs(prefs, "#E0F2F1", "#004D40", "#B2DFDB")
                        4 -> applyThemeToPrefs(prefs, "#E3F2FD", "#0D47A1", "#BBDEFB")
                        5 -> applyThemeToPrefs(prefs, "#FFF0F5", "#C2185B", "#F8BBD0")
                        6 -> applyThemeToPrefs(prefs, "#FBF3F4", "#9C143A", "#F0D5DA")
                        7 -> applyThemeToPrefs(prefs, "#581825", "#F7E7C4", "#3E0F19")
                    }
                    applyCurrentTheme()
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spinnerTranslation.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, position: Int, id: Long) {
                val lang = when(position) {
                    1 -> "ar"
                    2 -> "en"
                    3 -> "id"
                    else -> "none"
                }
                prefs.edit().putString("translation_lang", lang).apply()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val savedSepStr = prefs.getString("separator_type", "PAGE")
        val currentSep = SeparatorType.fromString(savedSepStr)
        when (currentSep) {
            SeparatorType.RUKOO_KHATMA_29 -> rbSeparatorKhatma29?.isChecked = true
            SeparatorType.RUKOO_KHATMA_30 -> rbSeparatorKhatma30?.isChecked = true
            SeparatorType.HIZB -> rbSeparatorHizb?.isChecked = true
            SeparatorType.MANZIL -> rbSeparatorManzil?.isChecked = true
            SeparatorType.NONE -> rbSeparatorNone?.isChecked = true
            else -> rbSeparatorNone?.isChecked = true
        }

        rgSeparatorType?.setOnCheckedChangeListener { _, checkedId ->
            val selectedType = when (checkedId) {
                R.id.rbSeparatorKhatma29 -> SeparatorType.RUKOO_KHATMA_29
                R.id.rbSeparatorKhatma30 -> SeparatorType.RUKOO_KHATMA_30
                R.id.rbSeparatorHizb -> SeparatorType.HIZB
                R.id.rbSeparatorManzil -> SeparatorType.MANZIL
                R.id.rbSeparatorNone -> SeparatorType.NONE
                else -> SeparatorType.NONE
            }
            prefs.edit()
                .putString("separator_type", selectedType.name)
                .putBoolean("show_hizb", selectedType == SeparatorType.HIZB)
                .putBoolean("show_manzil", selectedType == SeparatorType.MANZIL)
                .apply()
        }

        val repo = com.sabah.bikhushue.data.repository.QuranRepository.getInstance(this)
        val currentReviewMode = repo.getReviewMode()
        val rgReviewMode = findViewById<RadioGroup>(R.id.rgReviewMode)
        when (currentReviewMode) {
            ReviewMode.HIFZ -> findViewById<RadioButton>(R.id.rbReviewModeHifz)?.isChecked = true
            ReviewMode.CONSOLIDATION -> findViewById<RadioButton>(R.id.rbReviewModeConsolidation)?.isChecked = true
            ReviewMode.RECITATION_VISIBLE -> findViewById<RadioButton>(R.id.rbReviewModeRecitationVisible)?.isChecked = true
            ReviewMode.RECITATION_HIDDEN -> findViewById<RadioButton>(R.id.rbReviewModeRecitationHidden)?.isChecked = true
            ReviewMode.MEMORIZATION_TUTOR -> findViewById<RadioButton>(R.id.rbReviewModeTutor)?.isChecked = true
            else -> findViewById<RadioButton>(R.id.rbReviewModeNone)?.isChecked = true
        }

        rgReviewMode?.setOnCheckedChangeListener { _, checkedId ->
            val selectedMode = when (checkedId) {
                R.id.rbReviewModeHifz -> ReviewMode.HIFZ
                R.id.rbReviewModeConsolidation -> ReviewMode.CONSOLIDATION
                R.id.rbReviewModeRecitationVisible -> ReviewMode.RECITATION_VISIBLE
                R.id.rbReviewModeRecitationHidden -> ReviewMode.RECITATION_HIDDEN
                R.id.rbReviewModeTutor -> ReviewMode.MEMORIZATION_TUTOR
                else -> ReviewMode.NONE
            }
            repo.saveReviewMode(selectedMode)
        }

        val soundState = prefs.getBoolean("sound_on", true)
        switchSound.isChecked = soundState
        switchSound.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit()
                .putBoolean("sound_on", isChecked)
                .putBoolean("athan_sound_enabled", isChecked)
                .apply()
        }

        switchKeepScreenOn?.isChecked = prefs.getBoolean("keep_screen_on_reading", true)
        switchKeepScreenOn?.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("keep_screen_on_reading", isChecked).apply()
        }

        switchVibration.isChecked = prefs.getBoolean("vibration_on", true)
        switchVibration.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("vibration_on", isChecked).apply()
        }

        val azanState = prefs.getBoolean("azan_on", true)
        switchAzan.isChecked = azanState
        switchAzan.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("azan_on", isChecked).apply()
            if (isChecked) {
                PermissionHelper.requestNotificationPermission(this, forceShow = true, onGranted = {
                    PermissionHelper.requestExactAlarmPermission(this)
                })
            }
        }

        btnLocationSettings?.setOnClickListener {
            startActivity(Intent(this, AthanActivity::class.java))
        }

        val userCustomKey = SecurePreferences.getUserApiKey(this) ?: ""
        etApiKey.setText(userCustomKey)

        val btnDeleteApiKey = findViewById<View>(R.id.btnDeleteApiKey)
        val btnTestSaveApiKey = findViewById<View>(R.id.btnTestSaveApiKey)

        fun updateKeyStatusUi(key: String) {
            if (key.isNotEmpty()) {
                tilApiKey?.helperText = "مفتاحك الشخصي محفوظ ومشفّر محلياً على جهازك 🔒"
                btnDeleteApiKey?.visibility = View.VISIBLE
            } else {
                tilApiKey?.helperText = "تدبر ذكي اختياري: ألصق مفتاح Gemini الخاص بك لتفعيل المساعد الذكي."
                btnDeleteApiKey?.visibility = View.GONE
            }
        }

        updateKeyStatusUi(userCustomKey)

        btnTestSaveApiKey?.setOnClickListener {
            val key = etApiKey.text.toString().trim()
            if (key.isEmpty()) {
                Toast.makeText(this, "الرجاء إدخال المفتاح أولاً", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            SecurePreferences.saveUserApiKey(this, key)
            updateKeyStatusUi(key)

            val dialog = AlertDialog.Builder(this)
                .setTitle("اختبار المفتاح")
                .setMessage("جاري الاتصال واختبار المفتاح...")
                .setCancelable(false)
                .create()
            dialog.show()
            lifecycleScope.launch(Dispatchers.Main) {
                val (success, msg) = GeminiHelper.testApiKey(this@SettingsActivity, key)
                dialog.dismiss()
                AlertDialog.Builder(this@SettingsActivity)
                    .setTitle(if (success) "نجاح الاتصال والتحقق ✅" else "تنبيه الاتصال ⚠️")
                    .setMessage(if (success) "تم حفظ وتفعيل مفتاحك بنجاح محلياً على جهازك!" else msg)
                    .setPositiveButton("حسناً", null)
                    .show()
            }
        }

        btnDeleteApiKey?.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("حذف المفتاح الشخصي")
                .setMessage("هل تريد بالتأكيد حذف مفتاحك الشخصي نهائياً من ذاكرة هذا الجهاز؟")
                .setPositiveButton("نعم، احذف") { _, _ ->
                    SecurePreferences.deleteUserApiKey(this)
                    etApiKey.setText("")
                    updateKeyStatusUi("")
                    Toast.makeText(this, "تم حذف المفتاح بأمان من الجهاز ✅", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("إلغاء", null)
                .show()
        }

        tvGetApiKey?.setOnClickListener {
            val instructions = "للحصول على مفتاح جُمني (Gemini API Key) مجاناً، اتبع الخطوات البسيطة التالية:\n\n" +
                    "1- تأكد من تسجيل الدخول بحساب جوجل (Google) الخاص بك.\n" +
                    "2- اضغط على زر 'الانتقال للموقع' بالأسفل.\n" +
                    "3- في الموقع، اضغط على الزر الأزرق 'Create API key'.\n" +
                    "4- قم بنسخ المفتاح الذي يظهر لك.\n" +
                    "5- ارجع إلى هذا التطبيق والصق المفتاح في الحقل المخصص.\n\n" +
                    "هل تود الانتقال إلى الموقع الآن؟"

            AlertDialog.Builder(this)
                .setTitle("خطوات الحصول على المفتاح")
                .setMessage(instructions)
                .setPositiveButton("الانتقال للموقع") { _, _ ->
                    val intent = Intent(Intent.ACTION_VIEW)
                    intent.data = Uri.parse("https://aistudio.google.com/app/apikey")
                    startActivity(intent)
                }
                .setNegativeButton("تراجع", null)
                .show()
        }

        findViewById<View>(R.id.btnOpenCarMode)?.setOnClickListener {
            com.sabah.bikhushue.utils.DeviceProfileHelper.setSavedMode(this, "car_lite")
            startActivity(Intent(this, CarModeActivity::class.java))
            finish()
        }

        findViewById<View>(R.id.btnOpenWatchMode)?.setOnClickListener {
            startActivity(Intent(this, WatchModeActivity::class.java))
        }

        findViewById<View>(R.id.btnProgressBackup)?.setOnClickListener {
            val options = arrayOf(
                "💾 حفظ نسخة احتياطية الآن على الجهاز",
                "📋 نسخ بيانات تقدم الأوراد للحافظة (لنقلها أو حفظها)",
                "♻️ استعادة تقدم الأوراد من الحافظة"
            )
            AlertDialog.Builder(this)
                .setTitle("حماية تقدم الأوراد 🛡️")
                .setItems(options) { _, which ->
                    when (which) {
                        0 -> {
                            val file = com.sabah.bikhushue.utils.UserProgressBackupManager.saveLocalSnapshot(this)
                            if (file != null) {
                                Toast.makeText(this, "تم حفظ نسخة تقدم الأوراد بنجاح ✓", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(this, "تعذر حفظ النسخة الاحتياطية", Toast.LENGTH_SHORT).show()
                            }
                        }
                        1 -> {
                            val json = com.sabah.bikhushue.utils.UserProgressBackupManager.exportProgressJson(this)
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("SabbehBackup", json))
                            Toast.makeText(this, "تم نسخ نسخة الأوراد للحافظة ✓ احفظها في ملاحظاتك", Toast.LENGTH_LONG).show()
                        }
                        2 -> {
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val clip = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                            if (clip.isNotBlank() && com.sabah.bikhushue.utils.UserProgressBackupManager.importProgressJson(this, clip)) {
                                Toast.makeText(this, "تمت استعادة تقدم أورادك بنجاح ✓✨", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(this, "لم يُعثر على نسخة احتياطية صالحة في الحافظة", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
                .setNegativeButton("إغلاق", null)
                .show()
        }

        findViewById<View>(R.id.btnUserGuide)?.setOnClickListener {
            OnboardingHelper.showOnboardingDialog(this, com.sabah.bikhushue.data.repository.SettingsRepository.getInstance(this), isFromSettings = true)
        }

        btnPrivacyPolicy?.setOnClickListener {
            val webView = WebView(this).apply {
                loadUrl("file:///android_asset/privacy_policy.html")
            }
            AlertDialog.Builder(this)
                .setTitle("سياسة الخصوصية")
                .setView(webView)
                .setPositiveButton("حسناً", null)
                .show()
        }

        findViewById<View>(R.id.btnDesktopStore)?.setOnClickListener {
            SupportHelper.openDesktopStore(this)
        }

        findViewById<View>(R.id.btnDesktopDirect)?.setOnClickListener {
            SupportHelper.openDirectDownload(this)
        }

        findViewById<View>(R.id.btnWhatsAppChannel)?.setOnClickListener {
            SupportHelper.openWhatsAppChannel(this)
        }

        findViewById<View>(R.id.btnCheckAppUpdate)?.setOnClickListener {
            AppUpdateHelper.checkForUpdate(this, isManual = true)
        }

        btnAboutApp?.setOnClickListener {
            val aboutText = "1- (¼ ح) وما يشابهها تدل على الأحزاب حيث يُقسم القرآن إلى 60 حزباً.\n\n" +
                    "2- (ع) هو اختصار لكلمة ركوع حيث يستطيع المصلي التوقف عندها لاكتمال المعنى وهي محببة.\n\n" +
                    "3- المنزل هي طريقة لتقسيم القرآن لقراءته في 7 أيام أي مشابه للأجزاء.\n\n" +
                    "4- الألوان وضعت لتمييز أحكام التجويد وفق معايير معتمدة.\n\n" +
                    "5- يمكنك الاستفادة من البحث في شريط البحث لتجد كل ما تبحث عنه من أذكار وتفسير لأن التطبيق مزود بقاعدة بيانات محلية.\n\n" +
                    "6- يمكن الاستزادة والبحث الذكي باستخدام مساعد جُمني (Gemini) بعد إحضار وإضافة مفتاحك الخاص (API Key) في الإعدادات. التطبيق لا يشارك هذا المفتاح مع أي جهة خارجية ويتم حفظه محلياً على جهازك فقط لضمان خصوصيتك.\n\n" +
                    "7- نرجو أن تستفيد من التطبيق فينالك الأجر العظيم من ذكر الله.\n\n" +
                    "8- التزام الملكية: النص القرآني المستخدم والخطوط مأخوذة من مصادر عامة ومفتوحة مثل مجمع الملك فهد، ولا تنتهك أي حقوق نشر.\n\n" +
                    "9- يمكنك الاستماع لتلاوة الآيات أو السور عبر الإنترنت، مع إمكانية التحميل للاستماع لاحقاً بدون إنترنت.\n\n" +
                    "10- للتواصل والمقترحات عبر البريد:\n" +
                    "vcol42@gmail.com\n\n" +
                    "11- نسخة أجهزة الكمبيوتر (سطح المكتب):\n" +
                    "تطبيق «سبح بخشوع» متاح رسمياً لنظام Windows لأجهزة الحاسوب مجاناً تماماً وبدون أي إعلانات عبر متجر مايكروسوفت أو التنزيل المباشر.\n\n" +
                    "12- قناة الدعم الفني والتحديثات:\n" +
                    "انضم لقناتنا الرسمية على واتساب للاطلاع على التحديثات والدعم."

            val tv = TextView(this).apply {
                text = aboutText
                textSize = 14f
                setPadding(40, 40, 40, 40)
                setTextColor(Color.parseColor("#3D2B1F"))
                setTextIsSelectable(true)
            }
            AlertDialog.Builder(this)
                .setTitle("حول التطبيق")
                .setView(
                    ScrollView(this).apply {
                        addView(tv)
                    }
                )
                .setPositiveButton("حسناً", null)
                .setNeutralButton("نسخة الكمبيوتر 💻") { _, _ ->
                    SupportHelper.showDesktopAndSupportDialog(this)
                }
                .setNegativeButton("قناة واتساب 💬") { _, _ ->
                    SupportHelper.openWhatsAppChannel(this)
                }
                .show()
        }

        btnSave?.setOnClickListener {
            SecurePreferences.saveUserApiKey(this, etApiKey.text.toString().trim())
            Toast.makeText(this, "تم حفظ الإعدادات بنجاح", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun applyThemeToPrefs(prefs: android.content.SharedPreferences, bg: String, txt: String, bar: String) {
        prefs.edit()
            .putString("bg_color", bg)
            .putString("txt_color", txt)
            .putString("bar_color", bar)
            .apply()
        // تحديث الودجت الخارجي فوراً ليطابق الثيم الجديد
        PrayerWidgetProvider.refreshAllWidgets(this)
    }
}
