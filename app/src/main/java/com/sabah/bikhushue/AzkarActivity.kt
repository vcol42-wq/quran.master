package com.sabah.bikhushue

import android.content.Context
import android.app.AlertDialog
import android.text.Editable
import android.text.TextWatcher
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.card.MaterialCardView

class AzkarActivity : AppCompatActivity() {

    private lateinit var dbHelper: AzkarDatabaseHelper
    private lateinit var rvAzkar: RecyclerView
    private lateinit var azkarList: MutableList<AzkarItem>
    private lateinit var adapter: AzkarAdapter

    private var currentCategory = "أذكار الصباح والمساء"
    private var txtColorInt = Color.BLACK
    private var barColorInt = Color.GRAY
    private var cardBgColorInt = Color.WHITE
    private var isBottomBarVisible = true

    private fun getCurrentSessionKey(): String {
        val cal = java.util.Calendar.getInstance()
        val date = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(cal.time)
        val period = if (cal.get(java.util.Calendar.HOUR_OF_DAY) < 12) "MORNING" else "EVENING"
        return "${date}_$period"
    }

    /**
     * مفتاح ثابت يعتمد على محتوى الذكر لا على رقم الصف في قاعدة البيانات،
     * حتى لا يضيع تقدم المستخدم في الأوراد أبداً عند تحديث التطبيق أو ترقية قاعدة البيانات.
     */
    private fun getStableZikrKey(item: AzkarItem): String {
        val fingerprint = "${item.category}|${item.title}|${item.text.take(40)}".hashCode()
        return "count_k_$fingerprint"
    }

    private fun readSavedZikrCount(prefs: android.content.SharedPreferences, item: AzkarItem): Int {
        val stableKey = getStableZikrKey(item)
        if (prefs.contains(stableKey)) return prefs.getInt(stableKey, item.targetCount)
        val legacyKey = "count_${item.id}"
        if (prefs.contains(legacyKey)) return prefs.getInt(legacyKey, item.targetCount)
        return item.targetCount
    }

    private fun saveZikrCount(prefs: android.content.SharedPreferences, item: AzkarItem, category: String? = null, position: Int? = null) {
        val editor = prefs.edit()
            .putInt(getStableZikrKey(item), item.currentCount)
            .putInt("count_${item.id}", item.currentCount)
        if (category != null && position != null) {
            editor.putInt("last_pos_$category", position)
        }
        editor.apply()
    }

    private fun checkAndResetSessionIfNeeded() {
        val prefs = AppPreferences.azkarProgress(this)
        val currentSession = getCurrentSessionKey()
        val lastSession = prefs.getString("last_session_key", "")
        if (lastSession != currentSession) {
            // لا نمسح جميع تفضيلات الأوراد عند تغيّر الفترة (صباح/مساء)، بل نصفر فقط عدادات أذكار الصباح والمساء
            // ونُبقي تقدم الأوراد الأخرى (دعاء المحزون، أذكاري الخاصة، ومواضع التوقف) محفوظاً بالكامل!
            val editor = prefs.edit()
            val morningItems = try { dbHelper.getAzkarByCategory("أذكار الصباح والمساء") } catch (_: Exception) { emptyList() }
            for (item in morningItems) {
                editor.remove(getStableZikrKey(item))
                editor.remove("count_${item.id}")
            }
            editor.putString("last_session_key", currentSession).apply()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_azkar)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.azkarRoot)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        dbHelper = AzkarDatabaseHelper(this)
        rvAzkar = findViewById(R.id.rvAzkar)
        rvAzkar.layoutManager = LinearLayoutManager(this)
        
        applyTheme()
        BottomBarHelper.setupBottomBar(this)
        
        val initialCategory = intent.getStringExtra("category")
        if (!initialCategory.isNullOrEmpty()) {
            currentCategory = initialCategory
        } else {
            currentCategory = "أذكار الصباح والمساء"
        }

        setupCategoryCards()
        checkDatabaseAndLoad()
        setupCloudAzkarBanner()

        rvAzkar.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (dy > 30 && isBottomBarVisible) toggleBottomBar()
                else if (dy < -30 && !isBottomBarVisible) toggleBottomBar()

                val firstPos = (rvAzkar.layoutManager as? LinearLayoutManager)?.findFirstVisibleItemPosition() ?: 0
                if (firstPos >= 0) {
                    AppPreferences.azkarProgress(this@AzkarActivity)
                        .edit()
                        .putInt("last_pos_$currentCategory", firstPos)
                        .apply()
                }
            }
        })

        findViewById<View>(R.id.btnBackAzkar).setOnClickListener { finish() }
        findViewById<View>(R.id.btnAddZikr).setOnClickListener { showAddCustomZikrDialog() }
        
        val etSearchAzkar = findViewById<EditText>(R.id.etSearchAzkar)
        etSearchAzkar.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s.toString().trim()
                if (query.isNotEmpty()) {
                    searchAzkar(query)
                } else {
                    val card = findViewById<View>(R.id.cardAzkarCloudDownload)
                    if (DatabaseDownloader.isAzkarDbReady(this@AzkarActivity)) {
                        card?.visibility = View.GONE
                    }
                    loadAzkar(currentCategory)
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        
        val initialQuery = intent.getStringExtra("search_query")
        if (!initialQuery.isNullOrEmpty()) {
            etSearchAzkar.setText(initialQuery)
            searchAzkar(initialQuery)
        }
    }

    private fun checkDatabaseAndLoad() {
        if (DatabaseDownloader.isAzkarDbReady(this)) {
            dbHelper.reconnectExternalDb()
            loadAzkar(currentCategory)
        } else {
            showDownloadPromptDialog()
        }
    }

    private fun showDownloadPromptDialog() {
        AlertDialog.Builder(this)
            .setTitle("تنزيل قاعدة بيانات الأذكار والأوراد 📥")
            .setMessage("تتطلب موسوعة الأذكار والأدعية تنزيل قاعدة البيانات السحابية لمرة واحدة فقط (حجم خفيف جداً ~115 كيلوبايت) لتعمل معك بدون إنترنت.\n\nهل ترغب في تنزيلها الآن؟")
            .setPositiveButton("تنزيل الآن") { _, _ ->
                startDownloadAzkarDatabase()
            }
            .setNegativeButton("لاحقاً") { _, _ ->
                loadAzkar(currentCategory)
            }
            .setCancelable(true)
            .show()
    }

    private fun startDownloadAzkarDatabase() {
        val dialogView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 36, 48, 28)
        }
        val tvStatus = TextView(this).apply {
            text = "بدء الاتصال بالسحابة..."
            textSize = 13.5f
            setTextColor(Color.parseColor("#2E5B42"))
            setPadding(0, 0, 0, 20)
        }
        val progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            isIndeterminate = false
        }
        dialogView.addView(tvStatus)
        dialogView.addView(progressBar)

        val progressDialog = AlertDialog.Builder(this)
            .setTitle("جاري تنزيل قاعدة بيانات الأذكار 📥")
            .setView(dialogView)
            .setCancelable(false)
            .create()

        progressDialog.show()

        DatabaseDownloader.downloadAzkarDbOnly(
            this,
            onProgress = { msg, pct ->
                tvStatus.text = msg
                progressBar.progress = pct
            },
            onComplete = { success ->
                progressDialog.dismiss()
                if (success && DatabaseDownloader.isAzkarDbReady(this)) {
                    dbHelper.reconnectExternalDb()
                    findViewById<View>(R.id.cardAzkarCloudDownload)?.visibility = View.GONE
                    Toast.makeText(this, "تم تنزيل قاعدة بيانات الأذكار بنجاح! 📿✨", Toast.LENGTH_SHORT).show()
                    loadAzkar(currentCategory)
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("تنبيه")
                        .setMessage("تعذر تنزيل قاعدة بيانات الأذكار. يرجى التحقق من اتصال الإنترنت والمحاولة مجدداً.")
                        .setPositiveButton("إعادة المحاولة") { _, _ -> startDownloadAzkarDatabase() }
                        .setNegativeButton("متابعة") { _, _ -> loadAzkar(currentCategory) }
                        .show()
                }
            }
        )
    }

    private fun setupCloudAzkarBanner() {
        val card = findViewById<View>(R.id.cardAzkarCloudDownload) ?: return
        val btnDownload = findViewById<com.google.android.material.button.MaterialButton>(R.id.btnDownloadAzkarCloud) ?: return
        val pbDownload = findViewById<ProgressBar>(R.id.pbAzkarCloudDownload) ?: return
        val tvDesc = findViewById<TextView>(R.id.tvAzkarCloudDesc)

        if (DatabaseDownloader.isAzkarDbReady(this)) {
            card.visibility = View.GONE
            return
        }

        btnDownload.setOnClickListener {
            btnDownload.isEnabled = false
            pbDownload.visibility = View.VISIBLE
            pbDownload.progress = 0

            DatabaseDownloader.downloadAzkarDbOnly(
                this,
                onProgress = { msg, pct ->
                    tvDesc?.text = msg
                    pbDownload.progress = pct
                },
                onComplete = { success ->
                    btnDownload.isEnabled = true
                    pbDownload.visibility = View.GONE
                    if (success) {
                        dbHelper.reconnectExternalDb()
                        card.visibility = View.GONE
                        Toast.makeText(this, "تم تنزيل قاعدة بيانات الأذكار السحابية بنجاح", Toast.LENGTH_SHORT).show()
                        val q = findViewById<EditText>(R.id.etSearchAzkar)?.text?.toString()?.trim() ?: ""
                        if (q.isNotEmpty()) {
                            searchAzkar(q)
                        } else {
                            loadAzkar(currentCategory)
                        }
                    } else {
                        tvDesc?.text = "فشل التنزيل، يرجى التحقق من الاتصال بالإنترنت والمحاولة مجدداً."
                        Toast.makeText(this, "فشل تنزيل قاعدة بيانات الأذكار", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
        setupCloudAzkarBanner()
        val prefs = AppPreferences.azkarProgress(this)
        val currentSession = getCurrentSessionKey()
        val lastSession = prefs.getString("last_session_key", "")
        if (lastSession != currentSession) {
            checkAndResetSessionIfNeeded()
            loadAzkar(currentCategory)
        }
    }

    private fun searchAzkar(query: String) {
        checkAndResetSessionIfNeeded()
        val rawList = dbHelper.searchAzkar(query)

        val card = findViewById<View>(R.id.cardAzkarCloudDownload)
        if (!DatabaseDownloader.isAzkarDbReady(this)) {
            card?.visibility = View.VISIBLE
        } else {
            card?.visibility = View.GONE
        }
        
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val isMorning = hour < 12
        
        val prefs = AppPreferences.azkarProgress(this)

        azkarList = rawList.map { item ->
            val adjustedText = if (item.category == "أذكار الصباح والمساء" || item.category.contains("الصباح") || item.category.contains("المساء")) {
                adjustZikrTextForTime(item.text, isMorning)
            } else {
                item.text
            }
            val finalCount = readSavedZikrCount(prefs, item)
            item.copy(text = adjustedText, currentCount = finalCount)
        }.toMutableList()
        
        adapter = AzkarAdapter(this, azkarList, txtColorInt, cardBgColorInt, barColorInt) { changedItem, _ ->
            saveZikrCount(prefs, changedItem)
        }
        rvAzkar.adapter = adapter
    }

    private fun applyTheme() {
        val theme = ThemeHelper.getThemeColors(this)
        ThemeHelper.applySystemWindowsColors(this)
        val bgColor = theme.bg
        txtColorInt = theme.txt
        barColorInt = theme.bar
        cardBgColorInt = theme.cardBg

        val root: View = findViewById(R.id.azkarRoot)
        root.setBackgroundColor(bgColor)

                        val windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)
        windowInsetsController.isAppearanceLightStatusBars = !theme.isDark
        windowInsetsController.isAppearanceLightNavigationBars = !theme.isDark

        findViewById<MaterialCardView>(R.id.azkarTopBar).setCardBackgroundColor(barColorInt)
        findViewById<MaterialCardView>(R.id.cardSearch)?.setCardBackgroundColor(cardBgColorInt)
        findViewById<EditText>(R.id.etSearchAzkar)?.let {
            it.setTextColor(if (theme.isDark) Color.WHITE else txtColorInt)
            it.setHintTextColor(if (theme.isDark) Color.parseColor("#A0FFFFFF") else Color.argb(160, Color.red(theme.txt), Color.green(theme.txt), Color.blue(theme.txt)))
        }

        // Theme the newly styled category cards
        val shadowColor = if (theme.isDark) Color.parseColor("#121212") else Color.parseColor("#D2B48C")
        findViewById<MaterialCardView>(R.id.cardMorningEvening)?.setCardBackgroundColor(cardBgColorInt)
        findViewById<MaterialCardView>(R.id.cardSadAzkar)?.setCardBackgroundColor(cardBgColorInt)
        
        // Find their shadow cards (the first child of their FrameLayout parents)
        val parentMorning = findViewById<MaterialCardView>(R.id.cardMorningEvening)?.parent as? android.widget.FrameLayout
        val shadowMorning = parentMorning?.getChildAt(0) as? MaterialCardView
        shadowMorning?.setCardBackgroundColor(shadowColor)

        val parentSad = findViewById<MaterialCardView>(R.id.cardSadAzkar)?.parent as? android.widget.FrameLayout
        val shadowSad = parentSad?.getChildAt(0) as? MaterialCardView
        shadowSad?.setCardBackgroundColor(shadowColor)
    }

    private fun setupCategoryCards() {
        val cardMorning = findViewById<MaterialCardView>(R.id.cardMorningEvening)
        val cardSad = findViewById<MaterialCardView>(R.id.cardSadAzkar)
        
        cardMorning?.setOnClickListener {
            currentCategory = "أذكار الصباح والمساء"
            updateCategorySelection()
            loadAzkar(currentCategory)
        }
        
        cardSad?.setOnClickListener {
            currentCategory = "دعاء المحزون"
            updateCategorySelection()
            loadAzkar(currentCategory)
        }
        
        updateCategorySelection()
    }
    
    private fun updateCategorySelection() {
        val tvMorning = findViewById<TextView>(R.id.tvMorningEvening)
        val tvSad = findViewById<TextView>(R.id.tvSadAzkar)
        
        tvMorning?.setTextColor(txtColorInt)
        tvSad?.setTextColor(txtColorInt)
        
        if (currentCategory == "أذكار الصباح والمساء") {
            tvMorning?.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this, R.font.amiri_quran) ?: android.graphics.Typeface.DEFAULT_BOLD, android.graphics.Typeface.BOLD)
            tvMorning?.alpha = 1f
            tvSad?.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this, R.font.amiri_quran) ?: android.graphics.Typeface.DEFAULT, android.graphics.Typeface.NORMAL)
            tvSad?.alpha = 0.5f
        } else if (currentCategory == "دعاء المحزون") {
            tvSad?.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this, R.font.amiri_quran) ?: android.graphics.Typeface.DEFAULT_BOLD, android.graphics.Typeface.BOLD)
            tvSad?.alpha = 1f
            tvMorning?.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this, R.font.amiri_quran) ?: android.graphics.Typeface.DEFAULT, android.graphics.Typeface.NORMAL)
            tvMorning?.alpha = 0.5f
        } else {
            tvMorning?.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this, R.font.amiri_quran) ?: android.graphics.Typeface.DEFAULT, android.graphics.Typeface.NORMAL)
            tvMorning?.alpha = 0.5f
            tvSad?.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(this, R.font.amiri_quran) ?: android.graphics.Typeface.DEFAULT, android.graphics.Typeface.NORMAL)
            tvSad?.alpha = 0.5f
        }
    }

    private fun adjustZikrTextForTime(text: String, isMorning: Boolean): String {
        var adjusted = text
        // الذكر السادس: معالجة خاصة دقيقة لمنع تكرار "بك أصبحنا" أو "بك أمسينا"
        if (adjusted.contains("بِكَ أَصْبَحْنَا") || adjusted.contains("بِكَ أَمْسَيْنَا") ||
            adjusted.contains("بك أصبحنا") || adjusted.contains("بك أمسينا")) {
            return if (isMorning) {
                "اللَّهُمَّ بِكَ أَصْبَحْنَا، وَبِكَ أَمْسَيْنَا، وَبِكَ نَحْيَا، وَبِكَ نَمُوتُ، وَإِلَيْكَ النُّشُورُ."
            } else {
                "اللَّهُمَّ بِكَ أَمْسَيْنَا، وَبِكَ أَصْبَحْنَا، وَبِكَ نَحْيَا، وَبِكَ نَمُوتُ، وَإِلَيْكَ الْمَصِيرُ."
            }
        }
        if (isMorning) {
            adjusted = adjusted.replace("أَمْسَيْتُ", "أَصْبَحْتُ")
            adjusted = adjusted.replace("أَمْسَيْنَا", "أَصْبَحْنَا")
            adjusted = adjusted.replace("وَأَمْسَى", "وَأَصْبَحَ")
            adjusted = adjusted.replace("أَمْسَى", "أَصْبَحَ")
            adjusted = adjusted.replace("أمسيت", "أصبحت")
            adjusted = adjusted.replace("أمسينا", "أصبحنا")
            adjusted = adjusted.replace("أمسى", "أصبح")
            adjusted = adjusted.replace("هَذِهِ اللَّيْلَةِ", "هَذَا الْيَوْمِ")
            adjusted = adjusted.replace("اللَّيْلَةِ", "الْيَوْمِ")
            adjusted = adjusted.replace("هذه الليلة", "هذا اليوم")
            adjusted = adjusted.replace("ليلتنا", "يومنا")
            adjusted = adjusted.replace("امسى", "اصبح")
            adjusted = adjusted.replace("فَتْحَهَا، وَنَصْرَهَا، وَنُورَهَا، وَبَرَكَتَهَا، وَهُدَاهَا، وَأَعُوذُ بِكَ مِنْ شَرِّ مَا فِيهَا وَشَرِّ مَا بَعْدَهَا", "فَتْحَهُ، وَنَصْرَهُ، وَنُورَهُ، وَبَرَكَتَهُ، وَهُدَاهُ، وَأَعُوذُ بِكَ مِنْ شَرِّ مَا فِيهِ وَشَرِّ مَا بَعْدَهُ")
        } else {
            adjusted = adjusted.replace("أَصْبَحْتُ", "أَمْسَيْتُ")
            adjusted = adjusted.replace("أَصْبَحْنَا", "أَمْسَيْنَا")
            adjusted = adjusted.replace("وَأَصْبَحَ", "وَأَمْسَى")
            adjusted = adjusted.replace("أَصْبَحَ", "أَمْسَى")
            adjusted = adjusted.replace("أصبحت", "أمسيت")
            adjusted = adjusted.replace("أصبحنا", "أمسينا")
            adjusted = adjusted.replace("أصبح", "أمسى")
            adjusted = adjusted.replace("هَذَا الْيَوْمِ", "هَذِهِ اللَّيْلَةِ")
            adjusted = adjusted.replace("الْيَوْمِ", "اللَّيْلَةِ")
            adjusted = adjusted.replace("هذا اليوم", "هذه الليلة")
            adjusted = adjusted.replace("يومنا", "ليلتنا")
            adjusted = adjusted.replace("اصبح", "امسى")
            adjusted = adjusted.replace("فَتْحَهُ، وَنَصْرَهُ، وَنُورَهُ، وَبَرَكَتَهُ، وَهُدَاهُ، وَأَعُوذُ بِكَ مِنْ شَرِّ مَا فِيهِ وَشَرِّ مَا بَعْدَهُ", "فَتْحَهَا، وَنَصْرَهَا، وَنُورَهَا، وَبَرَكَتَهَا، وَهُدَاهَا، وَأَعُوذُ بِكَ مِنْ شَرِّ مَا فِيهَا وَشَرِّ مَا بَعْدَهَا")
        }
        return adjusted
    }

    private fun loadAzkar(category: String) {
        checkAndResetSessionIfNeeded()
        val rawList = dbHelper.getAzkarByCategory(category)
        
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val isMorning = hour < 12
        
        val prefs = AppPreferences.azkarProgress(this)

        azkarList = rawList.map { item ->
            val adjustedText = if (item.category == "أذكار الصباح والمساء") {
                adjustZikrTextForTime(item.text, isMorning)
            } else {
                item.text
            }
            val finalCount = readSavedZikrCount(prefs, item)
            item.copy(text = adjustedText, currentCount = finalCount)
        }.toMutableList()
        
        adapter = AzkarAdapter(this, azkarList, txtColorInt, cardBgColorInt, barColorInt) { changedItem, position ->
            saveZikrCount(prefs, changedItem, category, position)
        }
        rvAzkar.adapter = adapter

        val savedPos = prefs.getInt("last_pos_$category", 0)
        if (savedPos in 0 until azkarList.size && savedPos > 0) {
            rvAzkar.post {
                (rvAzkar.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(savedPos, 20)
            }
        }
    }

    private fun showAddCustomZikrDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle("إضافة ذكر جديد")

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(40, 20, 40, 20)

        val titleInput = EditText(this)
        titleInput.hint = "عنوان الذكر"
        layout.addView(titleInput)

        val textInput = EditText(this)
        textInput.hint = "نص الذكر"
        layout.addView(textInput)

        val countInput = EditText(this)
        countInput.hint = "عدد التكرار (مثال: 33)"
        countInput.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        layout.addView(countInput)

        builder.setView(layout)

        builder.setPositiveButton("حفظ") { _, _ ->
            val title = titleInput.text.toString().trim()
            val text = textInput.text.toString().trim()
            val countStr = countInput.text.toString().trim()

            if (title.isNotEmpty() && text.isNotEmpty() && countStr.isNotEmpty()) {
                val count = countStr.toIntOrNull() ?: 1
                val newItem = AzkarItem(0, "أذكاري الخاصة", title, text, "", count, count, true)
                dbHelper.insertCustomZikr(newItem)
                Toast.makeText(this, "تمت الإضافة بنجاح", Toast.LENGTH_SHORT).show()
                
                if (currentCategory != "أذكاري الخاصة") {
                    currentCategory = "أذكاري الخاصة"
                    updateCategorySelection()
                }
                loadAzkar(currentCategory)
            } else {
                Toast.makeText(this, "يرجى تعبئة جميع الحقول", Toast.LENGTH_SHORT).show()
            }
        }
        builder.setNegativeButton("إلغاء", null)
        builder.show()
    }

    private fun toggleBottomBar() {
        val bottomBarLayout = findViewById<View>(R.id.bottomBarLayout) ?: return
        isBottomBarVisible = !isBottomBarVisible
        bottomBarLayout.animate()
            .translationY(if (isBottomBarVisible) 0f else bottomBarLayout.height.toFloat() + 100f)
            .setDuration(300).start()
    }
}
