package com.sabah.bikhushue.utils

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.ColorUtils
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.sabah.bikhushue.ThemeHelper

/**
 * واجهة احترافية سريعة الاستجابة ومتوافقة مع شاشات السيارات والهواتف لإدارة القراء والتنزيل أوفلاين.
 * - لا تفرض أي قارئ افتراضي.
 * - تحمّل إحصائيات التخزين في الخلفية (0ms تجميد للمس).
 * - توفر باقات تنزيل سريعة بضغطة واحدة (السورة الحالية / باقة السيارة 6 سور / جزء عمّ / المصحف كاملاً)
 *   مع أزرار كبيرة مريحة لشاشة اللمس في السيارة.
 */
object QuranAudioSheetHelper {

    fun show(
        context: Context,
        currentSura: Int,
        currentSuraName: String,
        suraNames: Array<String>,
        promptChooseToPlay: Boolean = false,
        onReciterSelected: (QuranReciter) -> Unit
    ) {
        val theme = ThemeHelper.getThemeColors(context)
        val density = context.resources.displayMetrics.density
        val accent = if (theme.isDark && ColorUtils.calculateLuminance(theme.stroke) < 0.22) {
            Color.parseColor("#E6D5A7")
        } else {
            theme.stroke
        }
        val textOnAccent = if (ColorUtils.calculateLuminance(accent) > 0.45) {
            Color.parseColor("#1A1A1A")
        } else {
            Color.WHITE
        }
        val softSurface = ColorUtils.blendARGB(theme.cardBg, theme.bg, 0.42f)
        val mutedText = ColorUtils.setAlphaComponent(theme.txt, 190)
        val offlineGreen = if (theme.isDark) Color.parseColor("#4ADE80") else Color.parseColor("#15803D")

        val dialog = BottomSheetDialog(context)
        var filterDownloadedOnly = false
        var latestStats: Map<String, ReciterOfflineStats> = emptyMap()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * density).toInt(), (14 * density).toInt(), (18 * density).toInt(), (18 * density).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(24 * density, 24 * density, 24 * density, 24 * density, 0f, 0f, 0f, 0f)
                setColor(theme.cardBg)
                setStroke((1.4f * density).toInt(), accent)
            }
        }

        // المقبض العلوي
        root.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams((44 * density).toInt(), (4 * density).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (10 * density).toInt()
            }
            background = GradientDrawable().apply {
                cornerRadius = 4 * density
                setColor(ColorUtils.setAlphaComponent(theme.txt, 80))
            }
        })

        // العنوان الرئيسي
        root.addView(TextView(context).apply {
            text = if (promptChooseToPlay) "🎧 اختر القارئ لبدء التلاوة" else "🎧 مكتبة القرآن الصوتي (أوفلاين)"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.txt)
            gravity = Gravity.CENTER
        })

        root.addView(TextView(context).apply {
            text = if (promptChooseToPlay) {
                "لا يوجد قارئ مفروض افتراضياً — اختر قارئك بحرية ثم نزّل بضغطة واحدة للسيارة والعمل أوفلاين"
            } else {
                "نزّل بضغطة واحدة للاستماع بدون إنترنت في السيارة أو أي مكان • يستمر التنزيل في الخلفية عند إغلاق النافذة"
            }
            textSize = 12f
            setTextColor(mutedText)
            gravity = Gravity.CENTER
            setPadding(0, (4 * density).toInt(), 0, (10 * density).toInt())
        })

        // شريط حالة التنزيل النشط
        val activeProgressCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding((14 * density).toInt(), (10 * density).toInt(), (14 * density).toInt(), (10 * density).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * density).toInt()
            }
            background = GradientDrawable().apply {
                cornerRadius = 14 * density
                setColor(ColorUtils.setAlphaComponent(accent, 34))
                setStroke((1.2f * density).toInt(), accent)
            }
        }
        val activeHeaderRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvActiveProgressTitle = TextView(context).apply {
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.txt)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnCancelDownload = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "إيقاف"
            textSize = 12f
            setTextColor(Color.parseColor("#EF4444"))
            strokeColor = ColorStateList.valueOf(Color.parseColor("#EF4444"))
            cornerRadius = (10 * density).toInt()
            insetTop = 0
            insetBottom = 0
            minimumHeight = (36 * density).toInt()
            setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0)
            setOnClickListener {
                QuranAudioManager.cancelActiveDownload()
                Toast.makeText(context, "تم إيقاف التنزيل (تُحفظ الآيات المنزّلة للاستكمال لاحقاً)", Toast.LENGTH_SHORT).show()
            }
        }
        activeHeaderRow.addView(tvActiveProgressTitle)
        activeHeaderRow.addView(btnCancelDownload)
        activeProgressCard.addView(activeHeaderRow)

        val pbActive = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = ColorStateList.valueOf(accent)
            progressBackgroundTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(theme.txt, 60))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (8 * density).toInt()
            ).apply {
                topMargin = (8 * density).toInt()
                bottomMargin = (4 * density).toInt()
            }
        }
        activeProgressCard.addView(pbActive)

        val tvActiveProgressMeta = TextView(context).apply {
            textSize = 11.5f
            setTextColor(mutedText)
        }
        activeProgressCard.addView(tvActiveProgressMeta)
        root.addView(activeProgressCard)

        // بطاقة باقات التنزيل السريع بضغطة واحدة للسيارة (تظهر بمجرد اختيار قارئ)
        val quickPacksCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding((12 * density).toInt(), (10 * density).toInt(), (12 * density).toInt(), (10 * density).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * density).toInt()
            }
            background = GradientDrawable().apply {
                cornerRadius = 16 * density
                setColor(softSurface)
                setStroke((1.2f * density).toInt(), ColorUtils.setAlphaComponent(accent, 170))
            }
        }
        val tvQuickPackTitle = TextView(context).apply {
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.txt)
            setPadding(0, 0, 0, (8 * density).toInt())
        }
        quickPacksCard.addView(tvQuickPackTitle)

        fun makeQuickBtn(label: String, isPrimary: Boolean, onClick: () -> Unit): MaterialButton {
            return if (isPrimary) {
                MaterialButton(context).apply {
                    text = label
                    textSize = 12f
                    cornerRadius = (12 * density).toInt()
                    insetTop = 0
                    insetBottom = 0
                    backgroundTintList = ColorStateList.valueOf(accent)
                    setTextColor(textOnAccent)
                    layoutParams = LinearLayout.LayoutParams(0, (44 * density).toInt(), 1f).apply {
                        setMargins((3 * density).toInt(), 0, (3 * density).toInt(), 0)
                    }
                    setOnClickListener { onClick() }
                }
            } else {
                MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    text = label
                    textSize = 12f
                    cornerRadius = (12 * density).toInt()
                    insetTop = 0
                    insetBottom = 0
                    setTextColor(theme.txt)
                    strokeColor = ColorStateList.valueOf(accent)
                    layoutParams = LinearLayout.LayoutParams(0, (44 * density).toInt(), 1f).apply {
                        setMargins((3 * density).toInt(), 0, (3 * density).toInt(), 0)
                    }
                    setOnClickListener { onClick() }
                }
            }
        }

        val quickRow1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (6 * density).toInt()
            }
        }
        val quickRow2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        quickPacksCard.addView(quickRow1)
        quickPacksCard.addView(quickRow2)
        root.addView(quickPacksCard)

        // بطاقة إدارة المساحة الذكية (الذاكرة الخارجية USB/SD إن توفرت + سقف الكاش الذكي للذاكرة الداخلية)
        val storageCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((12 * density).toInt(), (9 * density).toInt(), (12 * density).toInt(), (9 * density).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * density).toInt()
            }
            background = GradientDrawable().apply {
                cornerRadius = 14 * density
                setColor(softSurface)
                setStroke((1 * density).toInt(), ColorUtils.setAlphaComponent(theme.txt, 60))
            }
        }
        val tvStorageHeader = TextView(context).apply {
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.txt)
            setPadding(0, 0, 0, (6 * density).toInt())
        }
        storageCard.addView(tvStorageHeader)

        val storageChipsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        storageCard.addView(storageChipsRow)
        root.addView(storageCard)

        // أزرار التصفية (الكل / المنزّلة أوفلاين)
        val filterRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * density).toInt()
            }
        }
        val btnFilterAll = MaterialButton(context).apply {
            textSize = 13f
            cornerRadius = (12 * density).toInt()
            insetTop = 0
            insetBottom = 0
            layoutParams = LinearLayout.LayoutParams(0, (44 * density).toInt(), 1f).apply {
                marginEnd = (6 * density).toInt()
            }
        }
        val btnFilterOffline = MaterialButton(context).apply {
            textSize = 13f
            cornerRadius = (12 * density).toInt()
            insetTop = 0
            insetBottom = 0
            layoutParams = LinearLayout.LayoutParams(0, (44 * density).toInt(), 1f).apply {
                marginStart = (6 * density).toInt()
            }
        }
        filterRow.addView(btnFilterAll)
        filterRow.addView(btnFilterOffline)
        root.addView(filterRow)

        val scrollView = ScrollView(context).apply {
            val maxH = (context.resources.displayMetrics.heightPixels * 0.56f).toInt()
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, maxH)
        }
        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollView.addView(listContainer)
        root.addView(scrollView)

        lateinit var refreshStatsAsync: () -> Unit

        fun startPackDownload(reciter: QuranReciter, surahs: List<Int>, label: String, isFull: Boolean) {
            QuranAudioManager.setSelectedReciter(context, reciter.id)
            Toast.makeText(context, "بدأ تنزيل $label في الخلفية (${reciter.nameAr}) ⬇️", Toast.LENGTH_SHORT).show()
            QuranAudioManager.downloadSurahs(
                context = context,
                reciter = reciter,
                surahs = surahs,
                isFullQuran = isFull
            ) { success, _, failed ->
                if (success) {
                    Toast.makeText(context, "اكتمل تنزيل $label أوفلاين ✓", Toast.LENGTH_LONG).show()
                    onReciterSelected(reciter)
                } else if (failed > 0) {
                    Toast.makeText(context, "توقف التنزيل مع تعذر $failed آية — يمكنك الاستكمال في أي وقت", Toast.LENGTH_LONG).show()
                }
                refreshStatsAsync()
            }
        }

        fun updateQuickPacksSection() {
            val selectedReciter = QuranAudioManager.getSelectedReciter(context)
            if (selectedReciter == null) {
                quickPacksCard.visibility = View.GONE
                return
            }
            quickPacksCard.visibility = View.VISIBLE
            tvQuickPackTitle.text = "🚗 تنزيل سريع أوفلاين بضغطة واحدة (${selectedReciter.nameAr}):"
            quickRow1.removeAllViews()
            quickRow2.removeAllViews()

            quickRow1.addView(makeQuickBtn("⬇️ $currentSuraName", true) {
                if (currentSura in 1..114) {
                    startPackDownload(selectedReciter, listOf(currentSura), currentSuraName, false)
                }
            })
            quickRow1.addView(makeQuickBtn("🚗 باقة السيارة (6 سور)", false) {
                startPackDownload(
                    selectedReciter,
                    QuranAudioManager.PACK_CAR_DAILY_SURAHS,
                    "باقة السيارة (الكهف، السجدة، يس، الرحمن، الواقعة، الملك)",
                    false
                )
            })
            quickRow2.addView(makeQuickBtn("📖 جزء عمّ (37 سورة)", false) {
                startPackDownload(selectedReciter, QuranAudioManager.PACK_JUZ_AMMA_SURAHS, "جزء عمّ كاملاً", false)
            })
            quickRow2.addView(makeQuickBtn("📚 المصحف كاملاً (114)", false) {
                AlertDialog.Builder(context)
                    .setTitle("تنزيل المصحف كاملاً أوفلاين")
                    .setMessage("تنزيل 114 سورة بصوت ${selectedReciter.nameAr} (≈ ${selectedReciter.approxFullSizeMb} MB) لمرة واحدة.\nيمكنك إغلاق هذه النافذة ومتابعة القراءة أو القيادة أثناء التنزيل.")
                    .setPositiveButton("بدء التنزيل") { _, _ ->
                        startPackDownload(selectedReciter, (1..114).toList(), "المصحف كاملاً", true)
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
            })
        }

        fun styleFilterButtons(offlineCount: Int) {
            btnFilterAll.text = "جميع القراء (${QuranAudioManager.RECITERS.size})"
            btnFilterOffline.text = "المنزّلة أوفلاين ($offlineCount)"

            if (!filterDownloadedOnly) {
                btnFilterAll.backgroundTintList = ColorStateList.valueOf(accent)
                btnFilterAll.setTextColor(textOnAccent)
                btnFilterAll.strokeWidth = 0

                btnFilterOffline.backgroundTintList = ColorStateList.valueOf(softSurface)
                btnFilterOffline.setTextColor(theme.txt)
                btnFilterOffline.strokeWidth = (1 * density).toInt()
                btnFilterOffline.strokeColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 140))
            } else {
                btnFilterOffline.backgroundTintList = ColorStateList.valueOf(accent)
                btnFilterOffline.setTextColor(textOnAccent)
                btnFilterOffline.strokeWidth = 0

                btnFilterAll.backgroundTintList = ColorStateList.valueOf(softSurface)
                btnFilterAll.setTextColor(theme.txt)
                btnFilterAll.strokeWidth = (1 * density).toInt()
                btnFilterAll.strokeColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, 140))
            }
        }

        fun showSurahPickerDialog(reciter: QuranReciter) {
            val labels = Array(114) { i ->
                val suraNum = i + 1
                val name = suraNames.getOrNull(i) ?: "سورة $suraNum"
                "$suraNum. سورة $name"
            }
            val checked = BooleanArray(114) { i -> (i + 1) == currentSura }

            AlertDialog.Builder(context)
                .setTitle("اختر السور للتنزيل (${reciter.nameAr})")
                .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                    checked[which] = isChecked
                }
                .setPositiveButton("تنزيل المختار ⬇️") { _, _ ->
                    val chosen = mutableListOf<Int>()
                    for (i in 0 until 114) if (checked[i]) chosen.add(i + 1)
                    if (chosen.isEmpty()) {
                        Toast.makeText(context, "يرجى اختيار سورة واحدة على الأقل", Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    startPackDownload(reciter, chosen, "${chosen.size} سورة", chosen.size == 114)
                }
                .setNegativeButton("إلغاء", null)
                .show()
        }

        fun updateStorageSection() {
            val extDir = QuranAudioManager.getAvailableExternalStorageDir(context)
            val useExt = QuranAudioManager.isUseExternalStorage(context)
            val capMb = QuranAudioManager.getStorageCapMb(context)

            val locationText = if (useExt && extDir != null) {
                "💾 الذاكرة الخارجية USB/SD (متاح ${QuranAudioManager.formatSize(QuranAudioManager.getFreeSpaceBytes(extDir))})"
            } else {
                "📱 ذاكرة الجهاز (متاح ${QuranAudioManager.formatSize(QuranAudioManager.getFreeSpaceBytes(context.filesDir))})"
            }
            val capText = if (capMb > 0) "سقف ذكي: ${capMb}MB" else "بلا حد"
            tvStorageHeader.text = "$locationText • $capText"

            storageChipsRow.removeAllViews()

            fun addSmallChip(label: String, selected: Boolean, onClick: () -> Unit) {
                val btn = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    text = label
                    textSize = 11f
                    cornerRadius = (10 * density).toInt()
                    insetTop = 0
                    insetBottom = 0
                    setPadding((6 * density).toInt(), 0, (6 * density).toInt(), 0)
                    backgroundTintList = ColorStateList.valueOf(
                        if (selected) accent else Color.TRANSPARENT
                    )
                    setTextColor(if (selected) textOnAccent else theme.txt)
                    strokeColor = ColorStateList.valueOf(
                        if (selected) accent else ColorUtils.setAlphaComponent(theme.txt, 85)
                    )
                    layoutParams = LinearLayout.LayoutParams(0, (36 * density).toInt(), 1f).apply {
                        setMargins((2 * density).toInt(), 0, (2 * density).toInt(), 0)
                    }
                    setOnClickListener { onClick() }
                }
                storageChipsRow.addView(btn)
            }

            if (extDir != null) {
                addSmallChip(if (useExt) "💾 USB ✓" else "💾 USB/SD", useExt) {
                    QuranAudioManager.setUseExternalStorage(context, !useExt)
                    Toast.makeText(
                        context,
                        if (!useExt) "تم التبديل للذاكرة الخارجية (USB / SD) ✓" else "تم التبديل لذاكرة الجهاز الداخلية",
                        Toast.LENGTH_SHORT
                    ).show()
                    refreshStatsAsync()
                }
            }

            listOf(50 to "50MB", 100 to "100MB", 200 to "200MB", 0 to "بلا حد").forEach { (mb, label) ->
                addSmallChip(label, capMb == mb) {
                    QuranAudioManager.setStorageCapMb(context, mb)
                    if (mb > 0) {
                        QuranAudioManager.enforceStorageCapIfNeeded(context)
                    }
                    Toast.makeText(
                        context,
                        if (mb > 0) "تم ضبط السقف الذكي على $mb MB (تنظيف تلقائي لأقدم السور)" else "تم فتح سقف التخزين (بلا حد)",
                        Toast.LENGTH_SHORT
                    ).show()
                    refreshStatsAsync()
                }
            }
        }

        fun renderList() {
            updateQuickPacksSection()
            updateStorageSection()
            val selectedId = QuranAudioManager.getSelectedReciterId(context)
            val offlineRecitersCount = latestStats.values.count { it.downloadedSurahs > 0 || it.sizeBytes >= 1024L }
            styleFilterButtons(offlineRecitersCount)

            listContainer.removeAllViews()

            val displayList = QuranAudioManager.RECITERS.filter { r ->
                val st = latestStats[r.id]
                !filterDownloadedOnly || (st != null && (st.downloadedSurahs > 0 || st.sizeBytes >= 1024L))
            }.sortedWith(
                compareByDescending<QuranReciter> { it.id == selectedId }
                    .thenByDescending { latestStats[it.id]?.downloadedSurahs ?: 0 }
            )

            if (displayList.isEmpty()) {
                listContainer.addView(TextView(context).apply {
                    text = "لا توجد تلاوات منزّلة أوفلاين بعد.\nاختر قارئك من «جميع القراء» ثم اضغط «باقة السيارة» أو «السورة الحالية» للتنزيل السريع."
                    textSize = 13.5f
                    setTextColor(mutedText)
                    gravity = Gravity.CENTER
                    setPadding((16 * density).toInt(), (32 * density).toInt(), (16 * density).toInt(), (32 * density).toInt())
                })
                return
            }

            for (reciter in displayList) {
                val st = latestStats[reciter.id] ?: ReciterOfflineStats(0, 0L, false)
                val downloadedSurahs = st.downloadedSurahs
                val sizeBytes = st.sizeBytes
                val isSelected = reciter.id == selectedId
                val isCurrentSuraOffline = st.isCurrentSuraOffline
                val isFullOffline = downloadedSurahs >= 114

                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding((14 * density).toInt(), (12 * density).toInt(), (14 * density).toInt(), (12 * density).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = (10 * density).toInt()
                    }
                    background = GradientDrawable().apply {
                        cornerRadius = 16 * density
                        setColor(if (isSelected) ColorUtils.setAlphaComponent(accent, 34) else softSurface)
                        setStroke(
                            ((if (isSelected) 1.8f else 1f) * density).toInt(),
                            if (isSelected) accent else ColorUtils.setAlphaComponent(theme.txt, 55)
                        )
                    }
                }

                // صف العنوان والحالة
                val topRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val infoCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                infoCol.addView(TextView(context).apply {
                    text = reciter.nameAr
                    textSize = 16f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(theme.txt)
                })
                infoCol.addView(TextView(context).apply {
                    val offlineDetail = when {
                        isFullOffline -> "المصحف كاملاً أوفلاين ✓ (${QuranAudioManager.formatSize(sizeBytes)})"
                        downloadedSurahs > 0 -> "مُنزّل $downloadedSurahs / 114 سورة (${QuranAudioManager.formatSize(sizeBytes)})"
                        else -> "${reciter.styleAr} • الكامل ≈ ${reciter.approxFullSizeMb} MB"
                    }
                    text = offlineDetail
                    textSize = 12f
                    setTextColor(if (downloadedSurahs > 0) offlineGreen else mutedText)
                })
                topRow.addView(infoCol)

                topRow.addView(TextView(context).apply {
                    text = when {
                        isSelected -> "✓ المختار"
                        isFullOffline -> "أوفلاين 100%"
                        downloadedSurahs > 0 -> "$downloadedSurahs سورة"
                        else -> reciter.bitrateLabel
                    }
                    textSize = 11.5f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(if (isSelected) textOnAccent else theme.txt)
                    setPadding((10 * density).toInt(), (5 * density).toInt(), (10 * density).toInt(), (5 * density).toInt())
                    background = GradientDrawable().apply {
                        cornerRadius = 10 * density
                        setColor(if (isSelected) accent else ColorUtils.setAlphaComponent(theme.txt, 26))
                    }
                })
                card.addView(topRow)

                // صف الأزرار الأول (أزرار مريحة 44dp لشاشة السيارة)
                val row1 = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = (10 * density).toInt()
                    }
                }

                val btnSelect = MaterialButton(context).apply {
                    text = if (isSelected && !promptChooseToPlay) "القارئ الحالي ✓" else if (promptChooseToPlay) "اختيار وتشغيل ▶" else "اعتماد القارئ"
                    textSize = 12.5f
                    cornerRadius = (12 * density).toInt()
                    insetTop = 0
                    insetBottom = 0
                    backgroundTintList = ColorStateList.valueOf(if (isSelected) ColorUtils.setAlphaComponent(accent, 185) else accent)
                    setTextColor(textOnAccent)
                    layoutParams = LinearLayout.LayoutParams(0, (44 * density).toInt(), 1.15f).apply {
                        marginEnd = (5 * density).toInt()
                    }
                    setOnClickListener {
                        QuranAudioManager.setSelectedReciter(context, reciter.id)
                        onReciterSelected(reciter)
                        if (promptChooseToPlay) {
                            dialog.dismiss()
                        } else {
                            Toast.makeText(context, "تم اختيار القارئ: ${reciter.nameAr}", Toast.LENGTH_SHORT).show()
                            renderList()
                        }
                    }
                }

                val btnDownloadCurrent = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    text = if (isCurrentSuraOffline) "$currentSuraName ✓" else "⬇️ $currentSuraName"
                    textSize = 12f
                    cornerRadius = (12 * density).toInt()
                    insetTop = 0
                    insetBottom = 0
                    setTextColor(if (isCurrentSuraOffline) offlineGreen else theme.txt)
                    strokeColor = ColorStateList.valueOf(if (isCurrentSuraOffline) offlineGreen else accent)
                    layoutParams = LinearLayout.LayoutParams(0, (44 * density).toInt(), 1f).apply {
                        marginStart = (5 * density).toInt()
                    }
                    setOnClickListener {
                        if (currentSura !in 1..114) return@setOnClickListener
                        if (isCurrentSuraOffline) {
                            QuranAudioManager.setSelectedReciter(context, reciter.id)
                            onReciterSelected(reciter)
                            Toast.makeText(context, "$currentSuraName جاهزة بدون إنترنت بصوت ${reciter.nameAr}", Toast.LENGTH_SHORT).show()
                            dialog.dismiss()
                            return@setOnClickListener
                        }
                        startPackDownload(reciter, listOf(currentSura), currentSuraName, false)
                    }
                }

                row1.addView(btnSelect)
                row1.addView(btnDownloadCurrent)
                card.addView(row1)

                // صف الأزرار الثاني: المصحف كاملاً + اختيار سور + حذف
                val row2 = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = (6 * density).toInt()
                    }
                }

                val btnDownloadFull = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    text = if (isFullOffline) "المصحف كامل ✓" else if (downloadedSurahs > 0) "استكمال الكل ⬇️" else "المصحف كاملاً ⬇️"
                    textSize = 12f
                    cornerRadius = (12 * density).toInt()
                    insetTop = 0
                    insetBottom = 0
                    setTextColor(if (isFullOffline) offlineGreen else theme.txt)
                    strokeColor = ColorStateList.valueOf(if (isFullOffline) offlineGreen else ColorUtils.setAlphaComponent(accent, 170))
                    layoutParams = LinearLayout.LayoutParams(0, (42 * density).toInt(), 1.25f).apply {
                        marginEnd = (4 * density).toInt()
                    }
                    setOnClickListener {
                        if (isFullOffline) {
                            Toast.makeText(context, "المصحف كاملاً منزّل بالفعل لهذا القارئ ✓", Toast.LENGTH_SHORT).show()
                            return@setOnClickListener
                        }
                        AlertDialog.Builder(context)
                            .setTitle("تنزيل المصحف كاملاً أوفلاين")
                            .setMessage("سيتم تنزيل 114 سورة بصوت ${reciter.nameAr} (≈ ${reciter.approxFullSizeMb} MB) لمرة واحدة ليعمل بعدها بدون إنترنت نهائياً.\nيمكنك إغلاق النافذة وسيستمر التنزيل في الخلفية.")
                            .setPositiveButton("بدء التنزيل") { _, _ ->
                                startPackDownload(reciter, (1..114).toList(), "المصحف كاملاً", true)
                            }
                            .setNegativeButton("إلغاء", null)
                            .show()
                    }
                }

                val btnPickSurahs = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    text = "اختيار سور"
                    textSize = 12f
                    cornerRadius = (12 * density).toInt()
                    insetTop = 0
                    insetBottom = 0
                    setTextColor(theme.txt)
                    strokeColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(theme.txt, 90))
                    layoutParams = LinearLayout.LayoutParams(0, (42 * density).toInt(), 0.9f).apply {
                        marginStart = (4 * density).toInt()
                    }
                    setOnClickListener { showSurahPickerDialog(reciter) }
                }

                row2.addView(btnDownloadFull)
                row2.addView(btnPickSurahs)

                if (sizeBytes >= 1024L) {
                    val btnDelete = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                        text = "🗑"
                        textSize = 13f
                        cornerRadius = (12 * density).toInt()
                        insetTop = 0
                        insetBottom = 0
                        setTextColor(Color.parseColor("#EF4444"))
                        strokeColor = ColorStateList.valueOf(Color.parseColor("#EF4444"))
                        layoutParams = LinearLayout.LayoutParams((46 * density).toInt(), (42 * density).toInt()).apply {
                            marginStart = (5 * density).toInt()
                        }
                        setOnClickListener {
                            AlertDialog.Builder(context)
                                .setTitle("حذف الملفات الصوتية")
                                .setMessage("هل تريد حذف الصوتيات المنزّلة للقارئ ${reciter.nameAr} (${QuranAudioManager.formatSize(sizeBytes)})؟")
                                .setPositiveButton("حذف") { _, _ ->
                                    QuranAudioManager.deleteReciterAudio(context, reciter.id) {
                                        Toast.makeText(context, "تم حذف ملفات ${reciter.nameAr}", Toast.LENGTH_SHORT).show()
                                        refreshStatsAsync()
                                    }
                                }
                                .setNegativeButton("إلغاء", null)
                                .show()
                        }
                    }
                    row2.addView(btnDelete)
                }

                card.addView(row2)
                listContainer.addView(card)
            }
        }

        refreshStatsAsync = {
            QuranAudioManager.loadAllReciterStatsAsync(context, currentSura) { stats ->
                latestStats = stats
                renderList()
            }
        }

        btnFilterAll.setOnClickListener {
            filterDownloadedOnly = false
            renderList()
        }
        btnFilterOffline.setOnClickListener {
            filterDownloadedOnly = true
            renderList()
        }

        val progressListener: (AudioDownloadProgress?) -> Unit = { prog ->
            if (prog == null) {
                activeProgressCard.visibility = View.GONE
                refreshStatsAsync()
            } else {
                activeProgressCard.visibility = View.VISIBLE
                val rName = QuranAudioManager.getReciterById(prog.reciterId)?.nameAr ?: ""
                val suraLabel = suraNames.getOrNull(prog.currentSura - 1)?.let { "سورة $it" } ?: "سورة ${prog.currentSura}"
                tvActiveProgressTitle.text = "جاري التنزيل: $rName (${prog.percent}%)"
                pbActive.progress = prog.percent
                tvActiveProgressMeta.text = if (prog.totalTargetSurahs > 1) {
                    "$suraLabel • السور: ${prog.completedSurahs}/${prog.totalTargetSurahs} • الآيات: ${prog.completedItems}/${prog.totalItems}"
                } else {
                    "$suraLabel • الآيات: ${prog.completedItems}/${prog.totalItems}"
                }
            }
        }

        QuranAudioManager.addProgressListener(progressListener)
        progressListener(QuranAudioManager.latestProgress)
        refreshStatsAsync()

        dialog.setContentView(root)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(Color.TRANSPARENT)
            dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
            dialog.behavior.skipCollapsed = true
        }
        dialog.setOnDismissListener {
            QuranAudioManager.removeProgressListener(progressListener)
        }
        dialog.show()
    }
}
