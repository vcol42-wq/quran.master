package com.sabah.bikhushue

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.sabah.bikhushue.data.repository.QuranRepository
import kotlinx.coroutines.*

object GlobalSearchHelper {

    private var allVerses: List<VerseModel>? = null
    private var searchJob: Job? = null

    fun show(activity: AppCompatActivity) {
        val dialog = BottomSheetDialog(activity)
        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_modern_search, null)
        dialog.setContentView(view)

        val et = view.findViewById<EditText>(R.id.etModernSearch)
        val rv = view.findViewById<RecyclerView>(R.id.rvSearchResults)
        val llEmpty = view.findViewById<View>(R.id.llSearchEmptyState)
        val tvEmpty = view.findViewById<TextView>(R.id.tvEmptyState)
        val pb = view.findViewById<ProgressBar>(R.id.pbSearchLoading)

        val btnQuran = view.findViewById<MaterialButton>(R.id.btnSearchQuran)
        val btnTafseer = view.findViewById<MaterialButton>(R.id.btnSearchTafseer)
        val btnHadith = view.findViewById<MaterialButton>(R.id.btnSearchHadith)
        val btnAzkar = view.findViewById<MaterialButton>(R.id.btnSearchAzkar)

        rv.layoutManager = LinearLayoutManager(activity)

        // 0 = Quran, 1 = Tafseer, 2 = Hadith, 3 = Azkar
        var currentSearchType = 0

        fun updateTabStyles() {
            val theme = ThemeHelper.getThemeColors(activity)
            val activeBg = if (theme.isDark) Color.parseColor("#2E5B42") else Color.parseColor("#2E5B42")
            val activeText = Color.WHITE
            val inactiveBg = Color.TRANSPARENT
            val inactiveText = if (theme.isDark) Color.parseColor("#B0BEC5") else Color.parseColor("#5D4037")

            val buttons = listOf(btnQuran, btnTafseer, btnHadith, btnAzkar)
            for ((idx, btn) in buttons.withIndex()) {
                if (idx == currentSearchType) {
                    btn.setBackgroundColor(activeBg)
                    btn.setTextColor(activeText)
                    btn.strokeColor = android.content.res.ColorStateList.valueOf(activeBg)
                } else {
                    btn.setBackgroundColor(inactiveBg)
                    btn.setTextColor(inactiveText)
                    btn.strokeColor = android.content.res.ColorStateList.valueOf(if (theme.isDark) Color.parseColor("#455A64") else Color.parseColor("#D2B48C"))
                }
            }
        }

        updateTabStyles()

        val quranRepo = QuranRepository.getInstance(activity)

        if (allVerses == null) {
            pb.visibility = View.VISIBLE
            activity.lifecycleScope.launch(Dispatchers.IO) {
                val verses = quranRepo.getAllVerses()
                allVerses = verses
                withContext(Dispatchers.Main) {
                    pb.visibility = View.GONE
                    if (et.text.toString().trim().isNotEmpty()) {
                        performSearch(et.text.toString().trim(), currentSearchType, activity, rv, llEmpty, tvEmpty, pb, dialog)
                    }
                }
            }
        }

        btnQuran.setOnClickListener {
            currentSearchType = 0
            updateTabStyles()
            performSearch(et.text.toString().trim(), currentSearchType, activity, rv, llEmpty, tvEmpty, pb, dialog)
        }
        btnTafseer.setOnClickListener {
            currentSearchType = 1
            updateTabStyles()
            performSearch(et.text.toString().trim(), currentSearchType, activity, rv, llEmpty, tvEmpty, pb, dialog)
        }
        btnHadith.setOnClickListener {
            currentSearchType = 2
            updateTabStyles()
            val hadithHelper = HadithDatabaseHelper(activity)
            if (!hadithHelper.isDatabaseReady()) {
                AlertDialog.Builder(activity)
                    .setTitle("تنزيل قاعدة بيانات الأحاديث 📥")
                    .setMessage("تتطلب ميزة البحث في الأحاديث النبوية تنزيل قاعدة البيانات لمرة واحدة فقط للعمل دون إنترنت.\n\nهل ترغب في فتح نافذة التنزيل الآن؟")
                    .setPositiveButton("تنزيل الآن") { _, _ ->
                        val intent = Intent(activity, FortiesHadithActivity::class.java)
                        activity.startActivity(intent)
                        dialog.dismiss()
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
            }
            performSearch(et.text.toString().trim(), currentSearchType, activity, rv, llEmpty, tvEmpty, pb, dialog)
        }
        btnAzkar.setOnClickListener {
            currentSearchType = 3
            updateTabStyles()
            val q = et.text.toString().trim()
            if (q.isNotEmpty()) {
                val intentAzkar = Intent(activity, AzkarActivity::class.java)
                intentAzkar.putExtra("search_query", q)
                activity.startActivity(intentAzkar)
                dialog.dismiss()
            } else {
                Toast.makeText(activity, "يرجى كتابة كلمة للبحث في الأذكار", Toast.LENGTH_SHORT).show()
            }
        }

        et.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (currentSearchType != 3) {
                    searchJob?.cancel()
                    searchJob = activity.lifecycleScope.launch {
                        delay(200)
                        performSearch(s.toString().trim(), currentSearchType, activity, rv, llEmpty, tvEmpty, pb, dialog)
                    }
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        dialog.show()
    }

    private fun performSearch(
        q: String,
        type: Int,
        activity: AppCompatActivity,
        rv: RecyclerView,
        llEmpty: View?,
        tvEmpty: TextView?,
        pb: ProgressBar?,
        dialog: BottomSheetDialog
    ) {
        if (q.isEmpty()) {
            rv.visibility = View.GONE
            llEmpty?.visibility = View.VISIBLE
            tvEmpty?.text = "ابحث في القرآن، التفسير، الأحاديث النبوية، أو الأذكار..."
            return
        }

        rv.visibility = View.GONE
        llEmpty?.visibility = View.GONE
        pb?.visibility = View.VISIBLE

        activity.lifecycleScope.launch(Dispatchers.IO) {
            val resultsList = mutableListOf<UnifiedSearchItem>()

            if (type == 0 || type == 1) {
                // 1 & 2: Quran or Tafseer Search
                val verses = allVerses
                if (verses != null) {
                    val qClean = HadithDatabaseHelper.normalizeArabic(q)
                    for (v in verses) {
                        val match = if (type == 0) {
                            HadithDatabaseHelper.normalizeArabic(v.textClean).contains(qClean) ||
                            HadithDatabaseHelper.normalizeArabic(v.textTajweed).contains(qClean)
                        } else {
                            HadithDatabaseHelper.normalizeArabic(v.textClean).contains(qClean) ||
                            HadithDatabaseHelper.normalizeArabic(v.textTajweed).contains(qClean) ||
                            HadithDatabaseHelper.normalizeArabic(v.tafsirAr).contains(qClean)
                        }
                        if (match) {
                            resultsList.add(UnifiedSearchItem.QuranItem(v, v.textTajweed, -1))
                        }
                    }
                }
            } else if (type == 2) {
                // 3: Hadith Search
                val hadithHelper = HadithDatabaseHelper(activity)
                if (hadithHelper.isDatabaseReady()) {
                    val hadiths = hadithHelper.searchHadiths(query = q, limit = 50)
                    for (h in hadiths) {
                        resultsList.add(UnifiedSearchItem.HadithSearchItem(h, q))
                    }
                }
            }

            withContext(Dispatchers.Main) {
                pb?.visibility = View.GONE
                if (resultsList.isNotEmpty()) {
                    rv.visibility = View.VISIBLE
                    rv.adapter = SearchAdapter(
                        results = resultsList,
                        onVerseAction = { verse, action ->
                            val intent = Intent(activity, MainActivity::class.java)
                            intent.putExtra("SCROLL_TO_SURA", verse.sura)
                            intent.putExtra("SCROLL_TO_AYA", verse.aya)
                            if (action == "audio") intent.putExtra("ACTION_AUDIO", true)
                            else if (action == "gemini") intent.putExtra("ACTION_GEMINI", true)
                            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            activity.startActivity(intent)
                            dialog.dismiss()
                        },
                        onVerseNavigate = { _, verse ->
                            val intent = Intent(activity, MainActivity::class.java)
                            intent.putExtra("SCROLL_TO_SURA", verse.sura)
                            intent.putExtra("SCROLL_TO_AYA", verse.aya)
                            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            activity.startActivity(intent)
                            dialog.dismiss()
                        },
                        onHadithClick = { hadith ->
                            showHadithDetailDialog(activity, hadith)
                        }
                    )
                } else {
                    llEmpty?.visibility = View.VISIBLE
                    if (type == 2 && !HadithDatabaseHelper(activity).isDatabaseReady()) {
                        tvEmpty?.text = "موسوعة الأحاديث غير مثبتة بعد. انقر على تبويب الحديث لتحميلها 📥"
                    } else {
                        tvEmpty?.text = "لا توجد نتائج لـ '$q'"
                    }
                }
            }
        }
    }

    private fun showHadithDetailDialog(activity: AppCompatActivity, hadith: HadithItem) {
        val theme = ThemeHelper.getThemeColors(activity)
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 36, 48, 20)
        }

        val tvBook = TextView(activity).apply {
            text = "${hadith.bookName} • حديث رقم ${hadith.hadithNumber}"
            textSize = 14f
            setTextColor(if (theme.isDark) Color.parseColor("#80CBC4") else Color.parseColor("#2E5B42"))
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 12)
        }
        container.addView(tvBook)

        if (hadith.chapterName.isNotEmpty() && hadith.chapterName != hadith.bookName) {
            val tvChapter = TextView(activity).apply {
                text = "باب: " + hadith.chapterName
                textSize = 12.5f
                setTextColor(if (theme.isDark) Color.parseColor("#B0BEC5") else Color.parseColor("#8B7355"))
                setPadding(0, 0, 0, 16)
            }
            container.addView(tvChapter)
        }

        val tvArabic = TextView(activity).apply {
            text = hadith.arabicText
            textSize = 17f
            setTextColor(if (theme.isDark) Color.WHITE else Color.parseColor("#1A1A1A"))
            setLineSpacing(12f, 1f)
            typeface = androidx.core.content.res.ResourcesCompat.getFont(activity, R.font.uthman_taha_naskh_bold)
            setPadding(0, 8, 0, 16)
        }
        val scrollView = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(tvArabic)
        }
        container.addView(scrollView)

        AlertDialog.Builder(activity)
            .setTitle("الحديث الشريف")
            .setView(container)
            .setPositiveButton("نسخ 📋") { _, _ ->
                val clip = ClipData.newPlainText("hadith", "${hadith.arabicText}\n[${hadith.bookName} - رقم ${hadith.hadithNumber}]")
                val cm = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(clip)
                Toast.makeText(activity, "تم نسخ الحديث الشريف 📋", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("مشاركة 📤") { _, _ ->
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "${hadith.arabicText}\n[${hadith.bookName} - رقم ${hadith.hadithNumber}]")
                }
                activity.startActivity(Intent.createChooser(shareIntent, "مشاركة الحديث"))
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }
}
