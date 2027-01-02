package com.sabah.bikhushue

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.view.InputDevice
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.RecyclerView

class QuranAdapter(
    private val blocks: ArrayList<VerseBlock>,
    private val onBlockClickListener: () -> Unit,
    private val onVerseClickListener: (VerseModel) -> Unit
) : RecyclerView.Adapter<QuranAdapter.VerseViewHolder>() {

    var quranFontSize = 26f
    var highlightedSura = -1
    var highlightedAya = -1
    var showHizb = false
    var showManzil = false
    var currentSeparator: SeparatorType = SeparatorType.PAGE
    
    var currentBgColor = "#F4ECD8"
    var currentTextColor = "#000000"

    // أنماط المراجعة والتسميع والتحفيظ
    var reviewMode: ReviewMode = ReviewMode.NONE
    val hifzRevealedWords = mutableMapOf<Int, Int>() // AyahId -> Number of revealed words
    val consolidationRevealedState = mutableMapOf<Int, Int>() // AyahId -> 0: None, 1: First, 2: Both

    // متغيرات التسميع الصوتي والمحفظ الآلي
    var recitingSura: Int = -1
    var recitingAya: Int = -1
    var recitedWordsCount: Int = 0
    var isRecitingTutorPlaying: Boolean = false
    val completedRecitedVerses = mutableSetOf<String>() // Sura:Aya of all completed verses in session
    var onSelectRecitationVerse: ((VerseModel) -> Unit)? = null

    private var cachedAyahDigitTypeface: Typeface? = null
    private var cachedQuranTypeface: Typeface? = null
    private var cachedNeedsFallbackOrnament: Boolean? = null
    private var cachedIsCarOrLowRam: Boolean? = null

    private fun getQuranTypeface(context: Context): Typeface? {
        if (cachedQuranTypeface == null) {
            cachedQuranTypeface = try {
                ResourcesCompat.getFont(context, R.font.amiri_quran)
            } catch (_: Exception) {
                null
            }
        }
        return cachedQuranTypeface
    }

    private fun isCarOrLowRamDevice(context: Context): Boolean {
        cachedIsCarOrLowRam?.let { return it }
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val result = isCarHeadUnit(context) || (am?.isLowRamDevice == true)
        cachedIsCarOrLowRam = result
        return result
    }

    /**
     * تحديث تظليل الآية المستهدفة فقط بدون إعادة رسم كامل صفحات المصحف (يمنع التقطيع وثقل اللمس)
     */
    fun updateAudioHighlight(newSura: Int, newAya: Int) {
        val oldSura = highlightedSura
        val oldAya = highlightedAya
        if (oldSura == newSura && oldAya == newAya) return
        highlightedSura = newSura
        highlightedAya = newAya

        val oldIdx = if (oldSura > 0 && oldAya > 0) {
            blocks.indexOfFirst { b -> b.verses.any { it.sura == oldSura && it.aya == oldAya } }
        } else -1
        val newIdx = if (newSura > 0 && newAya > 0) {
            blocks.indexOfFirst { b -> b.verses.any { it.sura == newSura && it.aya == newAya } }
        } else -1

        if (oldIdx != -1) notifyItemChanged(oldIdx)
        if (newIdx != -1 && newIdx != oldIdx) notifyItemChanged(newIdx)
    }

    private fun getAyahDigitTypeface(context: Context): Typeface? {
        if (cachedAyahDigitTypeface == null) {
            cachedAyahDigitTypeface = try {
                ResourcesCompat.getFont(context, R.font.uthman_taha_naskh_bold)
            } catch (_: Exception) {
                null
            }
        }
        return cachedAyahDigitTypeface
    }

    /**
     * يحافظ على شكل مجسّم رقم الآية الأصلي (۝) في خط amiri_quran على الهواتف التي تعرضه بسلاسة،
     * ويُفعّل الرسم البديل (AyahOrnamentSpan) فقط على أجهزة Android TV أو الأجهزة التي يُكتشف فيها
     * برمجياً خروج الأرقام عن إطار الزخرفة.
     */
    private fun needsFallbackAyahOrnament(context: Context): Boolean {
        cachedNeedsFallbackOrnament?.let { return it }
        if (isTelevisionDevice(context)) {
            cachedNeedsFallbackOrnament = true
            return true
        }
        val detectedBroken = try {
            val tf = ResourcesCompat.getFont(context, R.font.amiri_quran)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = tf
                textSize = 48f
                fontFeatureSettings = "'cv01' 1, 'calt' 1"
            }
            val wMarker = paint.measureText("\u06DD")
            val wDigit = paint.measureText("\u0661")
            val wCombined = paint.measureText("\u06DD\u0661")
            wMarker > 0f && wDigit > 0f && wCombined > (wMarker + wDigit * 0.55f)
        } catch (_: Exception) {
            false
        }
        cachedNeedsFallbackOrnament = detectedBroken
        return detectedBroken
    }

    class VerseViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val topSeparatorContainer: ViewGroup? = view.findViewById(R.id.topSeparatorContainer)
        val quranVerseText: TextView? = view.findViewById(R.id.quranVerseText)
        val versesContainer: ViewGroup? = view.findViewById(R.id.versesContainer)
        val sectionTitleText: TextView = view.findViewById(R.id.sectionTitleText)
        val indicatorLeft: View? = view.findViewById(R.id.indicatorLeft)
        val indicatorRight: View? = view.findViewById(R.id.indicatorRight)
        val suraHeaderLayout: View = view.findViewById(R.id.suraHeaderLayout)
        val basmalahCard: com.google.android.material.card.MaterialCardView? = view.findViewById(R.id.basmalahCard)
        val basmalahText: TextView = view.findViewById(R.id.basmalahText)
        val suraTypeAndAyahsText: TextView? = view.findViewById(R.id.suraTypeAndAyahsText)
        val suraNameAndNumberText: TextView? = view.findViewById(R.id.suraNameAndNumberText)
        val khatmQuranCard: com.google.android.material.card.MaterialCardView? = view.findViewById(R.id.khatmQuranCard)
        val khatmTitleText: TextView? = view.findViewById(R.id.khatmTitleText)
        val khatmBodyText: TextView? = view.findViewById(R.id.khatmBodyText)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VerseViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_verse, parent, false)
        return VerseViewHolder(view)
    }

    override fun onBindViewHolder(holder: VerseViewHolder, position: Int) {
        val block = blocks[position]
        val context = holder.itemView.context
        val theme = ThemeHelper.getThemeColors(context)
        val isDarkMode = theme.isDark || isColorDark(currentBgColor)
        val textColorInt = if (isDarkMode) Color.WHITE else try { Color.parseColor(currentTextColor) } catch (_: Exception) { Color.BLACK }

        val isHizbActive = currentSeparator == SeparatorType.HIZB
        val isRukooActive = currentSeparator == SeparatorType.RUKOO_KHATMA_29 || currentSeparator == SeparatorType.RUKOO_KHATMA_30
        val isKhatma30 = currentSeparator == SeparatorType.RUKOO_KHATMA_30
        val isManzilActive = currentSeparator == SeparatorType.MANZIL

        holder.itemView.setBackgroundColor(Color.TRANSPARENT)
        holder.topSeparatorContainer?.removeAllViews()
        holder.topSeparatorContainer?.visibility = View.GONE
        
        holder.sectionTitleText.text = "ص ${block.pageNumber}"
        holder.sectionTitleText.setTextColor(if (isDarkMode) Color.parseColor("#FEF3C7") else textColorInt)
        
        val pageNum = block.pageNumber
        holder.indicatorLeft?.visibility = View.INVISIBLE
        holder.indicatorRight?.visibility = View.INVISIBLE
        if (pageNum >= 3) {
            if (pageNum % 2 != 0) holder.indicatorRight?.visibility = View.VISIBLE
            else holder.indicatorLeft?.visibility = View.VISIBLE
        }

        val (cardBg, cardStroke, cardText) = when {
            currentBgColor.contains("#581825", true) || currentBgColor.contains("#4a0e17", true) || currentBgColor.contains("#800020", true) ->
                Triple(Color.parseColor("#360912"), Color.parseColor("#D4AF37"), Color.parseColor("#FEF3C7"))
            currentBgColor.contains("#455a64", true) || currentBgColor.contains("#37474f", true) || currentBgColor.contains("#263238", true) || currentBgColor.contains("#d4cec4", true) ->
                Triple(Color.parseColor("#212D33"), Color.parseColor("#78909C"), Color.parseColor("#FEF3C7"))
            isDarkMode ->
                Triple(Color.parseColor("#212121"), Color.parseColor("#555555"), Color.parseColor("#FEF3C7"))
            else ->
                Triple(Color.parseColor("#FAF3E0"), Color.parseColor("#D2B48C"), Color.parseColor("#1B5E20"))
        }

        if (block.showHeader) {
            holder.suraHeaderLayout.visibility = View.VISIBLE
            holder.basmalahText.setTextColor(if (isDarkMode) Color.WHITE else textColorInt)
            holder.suraNameAndNumberText?.text = "۞ سورة ${block.suraName.replace("سورة ", "")} (${block.suraNumber}) ۞"
            val suraInfo = getSuraInfo(block.suraNumber)
            holder.suraTypeAndAyahsText?.text = "${suraInfo.first} - ${suraInfo.second} آية - (${getManzilAbbr(block.suraNumber)})"
            if (isManzilActive || showManzil) {
                val manzilTitle = getManzilHeaderInfo(block.suraNumber)
                if (manzilTitle != null) {
                    holder.topSeparatorContainer?.apply { addView(createManzilSeparator(context, isDarkMode, manzilTitle)); visibility = View.VISIBLE }
                }
            }
            holder.basmalahText.apply { text = if (block.suraNumber == 9) "" else "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"; visibility = if (text.isBlank()) View.GONE else View.VISIBLE }
            
            holder.basmalahCard?.setCardBackgroundColor(cardBg)
            holder.basmalahCard?.strokeColor = cardStroke
            holder.suraNameAndNumberText?.setTextColor(cardText)
            holder.suraTypeAndAyahsText?.setTextColor(cardText)
        } else holder.suraHeaderLayout.visibility = View.GONE

        if (position == blocks.size - 1) {
            holder.khatmQuranCard?.visibility = View.VISIBLE
            holder.khatmQuranCard?.setCardBackgroundColor(cardBg)
            holder.khatmQuranCard?.strokeColor = cardStroke
            holder.khatmTitleText?.setTextColor(if (isDarkMode) Color.parseColor("#FEF3C7") else Color.parseColor("#1B5E20"))
            holder.khatmBodyText?.setTextColor(if (isDarkMode) Color.WHITE else Color.parseColor("#3D2B1F"))
        } else holder.khatmQuranCard?.visibility = View.GONE

        val container = holder.versesContainer ?: return

        val firstVerse = block.verses.firstOrNull()
        if (firstVerse != null && isHizbActive && firstVerse.hizbQuarterDisplay.isNotBlank() && block.showHeader) {
            val (fraction, hizbNum) = getHizbValues(firstVerse)
            holder.topSeparatorContainer?.apply { addView(createSeparatorView(context, isDarkMode, "ح", fraction, hizbNum)); visibility = View.VISIBLE }
        }

        if (reviewMode != ReviewMode.NONE) {
            container.removeAllViews()
            for (v in block.verses) renderSingleVerseWithReview(v, container, isRukooActive, isKhatma30)
        } else {
            val ssb = SpannableStringBuilder()
            val verseRanges = mutableListOf<Triple<Int, Int, VerseModel>>()
            for ((idx, v) in block.verses.withIndex()) {
                val start = ssb.length
                appendVerseDecorations(ssb, v, isDarkMode)
                val vStart = ssb.length
                val textT = if (v.sura == 1 && v.aya == 1) {
                    v.textTajweed.replace(Regex("^بِسۡ?مِ\\s+ٱللَّهِ\\s+ٱلرَّحۡ?مَـٰنِ\\s+ٱلرَّحِیمِ\\s*"), "")
                        .replace(Regex("^بِسْمِ\\s+اللَّهِ\\s+الرَّحْمَٰنِ\\s+الرَّحِيمِ\\s*"), "")
                } else v.textTajweed
                val raw = formatAyahEndMarker(textT)
                ssb.append(raw)
                applyVerseMarkerColoring(context, ssb, v, vStart, ssb.length, isDarkMode)
                appendRukooMarkerIfNeeded(ssb, v, isRukooActive, isKhatma30, isDarkMode)
                if (idx < block.verses.lastIndex) {
                    ssb.append(" ")
                }
                verseRanges.add(Triple(start, ssb.length, v))
            }
            // إعادة استخدام TextView المُنشأ برمجياً فقط (واستبعاد العنصر الافتراضي من XML الذي يفتقد خط المصحف والرصّ)
            val existingChild = if (container.childCount == 1) container.getChildAt(0) else null
            val reusedTv = if (existingChild is TextView && existingChild.id != R.id.quranVerseText && existingChild.getTag(R.id.versesContainer) == "MUSHAF_TV") {
                existingChild
            } else {
                container.removeAllViews()
                createVerseTextView(context, textColorInt).also {
                    it.setTag(R.id.versesContainer, "MUSHAF_TV")
                    container.addView(it)
                }
            }
            reusedTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, quranFontSize)
            reusedTv.setTextColor(textColorInt)
            getQuranTypeface(context)?.let { if (reusedTv.typeface !== it) reusedTv.typeface = it }
            applyVerseHighlighting(ssb, verseRanges, getHighlightColor(), isDarkMode)
            reusedTv.text = ssb
            reusedTv.tag = verseRanges

            val directInstantTap = isDirectVerseClickContext(context, null)
            val gd = androidx.core.view.GestureDetectorCompat(context, object : android.view.GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean = true
                override fun onSingleTapUp(e: MotionEvent): Boolean {
                    // استجابة فورية بدون تأخير 300ms على شاشات السيارة والشاشات الأفقية والماوس
                    if (directInstantTap || isDirectVerseClickContext(context, e)) {
                        openVerseOptionsAt(e, reusedTv, verseRanges)
                        return true
                    }
                    return false
                }
                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    if (!directInstantTap && !isDirectVerseClickContext(context, e)) {
                        reusedTv.performClick()
                        onBlockClickListener()
                    }
                    return true
                }
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    if (!directInstantTap) {
                        openVerseOptionsAt(e, reusedTv, verseRanges)
                    }
                    return true
                }
                override fun onLongPress(e: MotionEvent) {
                    openVerseOptionsAt(e, reusedTv, verseRanges)
                }
            })
            if (directInstantTap) {
                // تعطيل انتظار النقر المزدوج يزيل تأخير 300ms بالكامل ويجعل اللمس لحظياً على شاشة السيارة
                gd.setOnDoubleTapListener(null)
            }
            reusedTv.setOnTouchListener { _, ev ->
                if (ev.actionMasked == MotionEvent.ACTION_DOWN && (ev.buttonState and MotionEvent.BUTTON_SECONDARY) != 0) {
                    openVerseOptionsAt(ev, reusedTv, verseRanges)
                    return@setOnTouchListener true
                }
                gd.onTouchEvent(ev)
                true
            }

            // دعم كامل لريموت Android TV (التنقل بالأسهم والضغط على زر OK/Enter لفتح خيارات الآية)
            if (isTelevisionDevice(context)) {
                reusedTv.isFocusable = true
                reusedTv.isFocusableInTouchMode = false
                reusedTv.setOnFocusChangeListener { v, hasFocus ->
                    if (hasFocus) {
                        v.background = GradientDrawable().apply {
                            cornerRadius = 12f * context.resources.displayMetrics.density
                            setStroke((2 * context.resources.displayMetrics.density).toInt(), Color.parseColor("#D4AF37"))
                            setColor(if (isDarkMode) Color.parseColor("#1AD4AF37") else Color.parseColor("#14C5A059"))
                        }
                    } else {
                        v.background = null
                    }
                }
                reusedTv.setOnKeyListener { _, keyCode, event ->
                    if (event.action == KeyEvent.ACTION_UP &&
                        (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)
                    ) {
                        showTvBlockVerseSelector(context, block.verses)
                        true
                    } else {
                        false
                    }
                }
            }
        }
    }

    private fun appendVerseDecorations(ssb: SpannableStringBuilder, v: VerseModel, isDarkMode: Boolean) {
        if ((currentSeparator == SeparatorType.HIZB || showHizb) && currentSeparator != SeparatorType.NONE && v.hizbQuarterDisplay.isNotBlank()) {
            val hMarker = " ۞ " + formatHizbDisplay(v.hizbQuarterDisplay) + " ۞ "
            val hStart = ssb.length
            ssb.append(hMarker)
            val hColor = if (isDarkMode) Color.parseColor("#FFD700") else Color.parseColor("#00A86B")
            ssb.setSpan(ForegroundColorSpan(hColor), hStart, hStart + hMarker.length, 33)
            ssb.setSpan(RelativeSizeSpan(0.75f), hStart, hStart + hMarker.length, 33)
        }
    }

    private fun applyVerseMarkerColoring(
        context: Context,
        ssb: SpannableStringBuilder,
        v: VerseModel,
        vStart: Int,
        vEnd: Int,
        isDarkMode: Boolean
    ) {
        val raw = ssb.substring(vStart, vEnd)
        val markerIdx = raw.indexOfFirst { it == '\u06DD' || it == '۝' }
        if (markerIdx != -1) {
            val color = if (isDarkMode) (if (v.aya % 5 == 0) Color.parseColor("#FFD700") else Color.parseColor("#00E676"))
                        else (if (v.aya % 5 == 0) Color.parseColor("#D4AF37") else Color.parseColor("#059669"))
            var endIdx = markerIdx + 1
            while (endIdx < raw.length && (raw[endIdx] == '\u00A0' || raw[endIdx] == ' ')) {
                endIdx++
            }
            val digitsStart = endIdx
            while (endIdx < raw.length && (raw[endIdx] in '0'..'9' || raw[endIdx] in '\u0660'..'\u0669' || raw[endIdx] in '\u06F0'..'\u06F9')) {
                endIdx++
            }
            val spanEnd = if (endIdx > digitsStart) endIdx else (markerIdx + 1)
            if (needsFallbackAyahOrnament(context)) {
                val extractedDigits = if (endIdx > digitsStart) raw.substring(digitsStart, endIdx) else v.aya.toString()
                ssb.safeSetSpan(
                    AyahOrnamentSpan(extractedDigits, color, isDarkMode, getAyahDigitTypeface(context)),
                    vStart + markerIdx,
                    vStart + spanEnd,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            } else {
                ssb.safeSetSpan(
                    ForegroundColorSpan(color),
                    vStart + markerIdx,
                    vStart + spanEnd,
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
    }

    private fun appendRukooMarkerIfNeeded(ssb: SpannableStringBuilder, v: VerseModel, active: Boolean, isK30: Boolean, isDark: Boolean) {
        if (active && currentSeparator != SeparatorType.NONE) {
            val isRuku = if (isK30) {
                v.rukooShTotal > 0
            } else {
                v.rukooArTotal > 0
            }
            if (isRuku) {
                val start = ssb.length
                val marker = " ۞(ع)۞ "
                ssb.append(marker)
                val color = if (isDark) Color.parseColor("#FFD700") else Color.parseColor("#00A86B")
                ssb.setSpan(ForegroundColorSpan(color), start, start + marker.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                ssb.setSpan(RelativeSizeSpan(0.75f), start, start + marker.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    private fun getHighlightColor(): Int {
        val bg = currentBgColor.lowercase()
        return when {
            bg.contains("#581825") || bg.contains("#4a0e17") || bg.contains("#800020") -> Color.parseColor("#7E1E30")
            bg in listOf("#121212", "#2d2d2d", "#455a64", "#37474f", "#263238") -> Color.parseColor("#4D3D1F")
            else -> Color.parseColor("#FFF8E1")
        }
    }

    private fun applyVerseHighlighting(ssb: SpannableStringBuilder, ranges: List<Triple<Int, Int, VerseModel>>, color: Int, isDark: Boolean) {
        val plain = ssb.toString()
        for (range in ranges) {
            if (range.third.sura == highlightedSura && range.third.aya == highlightedAya) {
                val vText = range.third.textTajweed
                val s = plain.indexOf(vText, range.first)
                if (s != -1) {
                    ssb.setSpan(android.text.style.BackgroundColorSpan(color), s, s + vText.length, 33)
                    if (isDark || color == Color.parseColor("#7E1E30")) ssb.setSpan(ForegroundColorSpan(Color.WHITE), s, s + vText.length, 33)
                }
            }
        }
    }

    private fun createVerseTextView(context: android.content.Context, color: Int): TextView {
        val hPad = (10 * context.resources.displayMetrics.density).toInt()
        return TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            textDirection = View.TEXT_DIRECTION_RTL
            gravity = android.view.Gravity.START
            textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START
            setPadding(hPad, 0, hPad, 0)
            textSize = quranFontSize
            setTextColor(color)
            setLineSpacing(0f, 1.0f)
            includeFontPadding = false
            fontFeatureSettings = "'cv01' 1, 'calt' 1"
            setShadowLayer(0f, 0f, 0f, 0)
            breakStrategy = android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY
            hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                justificationMode = android.text.Layout.JUSTIFICATION_MODE_INTER_WORD
            }
            getQuranTypeface(context)?.let { typeface = it }
        }
    }

    private fun openVerseOptionsAt(e: MotionEvent, tv: TextView, ranges: List<Triple<Int, Int, VerseModel>>) {
        val targetVerse = findVerseAtMotionEvent(e, tv, ranges) ?: return
        updateAudioHighlight(targetVerse.sura, targetVerse.aya)
        onVerseClickListener(targetVerse)
    }

    private fun findVerseAtMotionEvent(
        e: MotionEvent,
        tv: TextView,
        ranges: List<Triple<Int, Int, VerseModel>>
    ): VerseModel? {
        if (ranges.isEmpty()) return null
        val layout = tv.layout ?: return ranges.first().third
        val adjustedX = (e.x - tv.totalPaddingLeft + tv.scrollX).coerceIn(0f, layout.width.toFloat())
        val adjustedY = (e.y - tv.totalPaddingTop + tv.scrollY).toInt().coerceIn(0, (layout.height - 1).coerceAtLeast(0))
        val line = layout.getLineForVertical(adjustedY)
        val offset = layout.getOffsetForHorizontal(line, adjustedX)
        return ranges.firstOrNull { offset in it.first..it.second }?.third
            ?: ranges.minByOrNull { r ->
                when {
                    offset < r.first -> r.first - offset
                    offset > r.second -> offset - r.second
                    else -> 0
                }
            }?.third
    }

    private fun showTvBlockVerseSelector(context: Context, verses: List<VerseModel>) {
        if (verses.isEmpty()) return
        if (verses.size == 1) {
            val v = verses.first()
            highlightedSura = v.sura
            highlightedAya = v.aya
            notifyDataSetChanged()
            onVerseClickListener(v)
            return
        }
        val labels = verses.map { v ->
            val cleanPreview = v.textTajweed
                .replace(Regex("[\\u06DD۝][0-9\\u0660-\\u0669\\u06F0-\\u06F9]*"), "")
                .trim()
                .take(48)
            "${v.suraName} - آية ${v.aya}: $cleanPreview"
        }.toTypedArray()

        AlertDialog.Builder(context)
            .setTitle("اختر الآية للتفسير أو الاستماع")
            .setItems(labels) { dialog, which ->
                dialog.dismiss()
                val selected = verses[which]
                highlightedSura = selected.sura
                highlightedAya = selected.aya
                notifyDataSetChanged()
                onVerseClickListener(selected)
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun SpannableStringBuilder.safeSetSpan(span: Any, start: Int, end: Int, flags: Int = Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) {
        val s = start.coerceIn(0, length)
        val e = end.coerceIn(s, length)
        if (s < e) {
            try {
                setSpan(span, s, e, flags)
            } catch (_: Exception) {}
        }
    }

    private fun renderSingleVerseWithReview(v: VerseModel, container: ViewGroup, isRukooActive: Boolean, isKhatma30: Boolean) {
        val context = container.context
        val isDarkMode = isColorDark(currentBgColor)
        val txtColor = try { Color.parseColor(currentTextColor) } catch (e: Exception) { Color.BLACK }
        val ssb = SpannableStringBuilder()
        appendVerseDecorations(ssb, v, isDarkMode)
        val vStart = ssb.length
        
        // تنظيف النص وتجهيز الكلمات
        val textT = if (v.sura != 1 && v.aya == 1) {
            v.textTajweed.replace(Regex("^بِسۡ?مِ\\s+ٱللَّهِ\\s+ٱلرَّحۡ?مَـٰنِ\\s+ٱلرَّحِیمِ\\s*"), "")
                .replace(Regex("^بِسْمِ\\s+اللَّهِ\\s+الرَّحْمَٰنِ\\s+الرَّحِيمِ\\s*"), "")
        } else v.textTajweed
        val raw = formatAyahEndMarker(textT)
        val words = raw.split(Regex("[\\s\\u00A0]+")).filter { it.isNotBlank() }
        val wordRanges = mutableListOf<IntRange>()
        var offset = 0
        for (w in words) {
            val s = raw.indexOf(w, offset)
            if (s != -1) {
                wordRanges.add(s until (s + w.length))
                offset = s + w.length
            }
        }
        
        ssb.append(raw)
        
        // منطق الإخفاء والتلوين حسب وضع المراجعة أو التسميع
        val isCurrentRecitingVerse = (v.sura == recitingSura && v.aya == recitingAya)
        val successColor = if (isDarkMode) Color.parseColor("#4ADE80") else Color.parseColor("#15803D")
        val activeTargetBgColor = if (isDarkMode) Color.parseColor("#4D3D1F") else Color.parseColor("#FEF3C7")

        when (reviewMode) {
            ReviewMode.HIFZ -> {
                val revealed = hifzRevealedWords[v.id] ?: 0
                if (revealed != -1) {
                    for (i in revealed until wordRanges.size) {
                        if (i < wordRanges.size && !words[i].any { it == '\u06DD' || it == '۝' }) {
                            val range = wordRanges[i]
                            ssb.safeSetSpan(ForegroundColorSpan(Color.TRANSPARENT), vStart + range.first, vStart + range.last + 1)
                        }
                    }
                }
            }
            ReviewMode.CONSOLIDATION -> {
                val state = consolidationRevealedState[v.id] ?: 0
                if (wordRanges.isNotEmpty()) {
                    if (state == 0) {
                        val range = wordRanges.first()
                        if (!words.first().any { it == '\u06DD' || it == '۝' }) {
                            ssb.safeSetSpan(ForegroundColorSpan(Color.TRANSPARENT), vStart + range.first, vStart + range.last + 1)
                        }
                    }
                    if (state < 2 && wordRanges.size > 1) {
                        val lastR = wordRanges.last()
                        val markerPos = words.last().indexOfFirst { it == '\u06DD' || it == '۝' }
                        val endIdx = if (markerPos != -1) lastR.first + markerPos else lastR.last + 1
                        if (endIdx > lastR.first) {
                            ssb.safeSetSpan(ForegroundColorSpan(Color.TRANSPARENT), vStart + lastR.first, vStart + endIdx)
                        }
                    }
                }
            }
            ReviewMode.RECITATION_VISIBLE -> {
                val isVerseCompleted = completedRecitedVerses.contains("${v.sura}:${v.aya}") || 
                    (recitingSura != -1 && (v.sura < recitingSura || (v.sura == recitingSura && v.aya < recitingAya)))
                if (isVerseCompleted) {
                    // الآيات المكتملة السابقة تظل ملونة وظاهرة بشكل دائم
                    for (i in 0 until wordRanges.size) {
                        if (!words[i].any { it == '\u06DD' || it == '۝' }) {
                            val range = wordRanges[i]
                            ssb.safeSetSpan(ForegroundColorSpan(successColor), vStart + range.first, vStart + range.last + 1)
                            ssb.safeSetSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), vStart + range.first, vStart + range.last + 1)
                        }
                    }
                } else if (isCurrentRecitingVerse) {
                    val count = recitedWordsCount.coerceAtMost(wordRanges.size)
                    for (i in 0 until count) {
                        if (i < wordRanges.size && !words[i].any { it == '\u06DD' || it == '۝' }) {
                            val range = wordRanges[i]
                            ssb.safeSetSpan(ForegroundColorSpan(successColor), vStart + range.first, vStart + range.last + 1)
                            ssb.safeSetSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), vStart + range.first, vStart + range.last + 1)
                        }
                    }
                    if (count < wordRanges.size && !words[count].any { it == '\u06DD' || it == '۝' }) {
                        val range = wordRanges[count]
                        ssb.safeSetSpan(android.text.style.BackgroundColorSpan(activeTargetBgColor), vStart + range.first, vStart + range.last + 1)
                    }
                }
            }
            ReviewMode.RECITATION_HIDDEN -> {
                val isVerseCompleted = completedRecitedVerses.contains("${v.sura}:${v.aya}") || 
                    (recitingSura != -1 && (v.sura < recitingSura || (v.sura == recitingSura && v.aya < recitingAya)))
                if (isVerseCompleted) {
                    // الآيات التي تم الانتهاء من تسميعها تبقى ثابتة وظاهرة ولا تمحى
                    for (i in 0 until wordRanges.size) {
                        if (!words[i].any { it == '\u06DD' || it == '۝' }) {
                            val range = wordRanges[i]
                            ssb.safeSetSpan(ForegroundColorSpan(successColor), vStart + range.first, vStart + range.last + 1)
                            ssb.safeSetSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), vStart + range.first, vStart + range.last + 1)
                        }
                    }
                } else if (isCurrentRecitingVerse) {
                    val count = recitedWordsCount.coerceAtMost(wordRanges.size)
                    for (i in 0 until count) {
                        if (i < wordRanges.size && !words[i].any { it == '\u06DD' || it == '۝' }) {
                            val range = wordRanges[i]
                            ssb.safeSetSpan(ForegroundColorSpan(successColor), vStart + range.first, vStart + range.last + 1)
                            ssb.safeSetSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), vStart + range.first, vStart + range.last + 1)
                        }
                    }
                    for (i in count until wordRanges.size) {
                        if (i < wordRanges.size && !words[i].any { it == '\u06DD' || it == '۝' }) {
                            val range = wordRanges[i]
                            ssb.safeSetSpan(ForegroundColorSpan(Color.TRANSPARENT), vStart + range.first, vStart + range.last + 1)
                        }
                    }
                } else {
                    // الآيات القادمة غير المقروءة تكون مخفية
                    for (i in 0 until wordRanges.size) {
                        if (!words[i].any { it == '\u06DD' || it == '۝' }) {
                            val range = wordRanges[i]
                            ssb.safeSetSpan(ForegroundColorSpan(Color.TRANSPARENT), vStart + range.first, vStart + range.last + 1)
                        }
                    }
                }
            }
            ReviewMode.MEMORIZATION_TUTOR -> {
                val isVerseCompleted = completedRecitedVerses.contains("${v.sura}:${v.aya}") || 
                    (recitingSura != -1 && (v.sura < recitingSura || (v.sura == recitingSura && v.aya < recitingAya)))
                if (isVerseCompleted) {
                    // الآيات المكتملة في التحفيظ تبقى ثابتة وظاهرة
                    for (i in 0 until wordRanges.size) {
                        if (!words[i].any { it == '\u06DD' || it == '۝' }) {
                            val range = wordRanges[i]
                            ssb.safeSetSpan(ForegroundColorSpan(successColor), vStart + range.first, vStart + range.last + 1)
                            ssb.safeSetSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), vStart + range.first, vStart + range.last + 1)
                        }
                    }
                } else if (isCurrentRecitingVerse) {
                    if (isRecitingTutorPlaying) {
                        // أثناء قراءة المحفظ الآلي: الآية ظاهرة بالكامل ومميزة
                        ssb.safeSetSpan(android.text.style.BackgroundColorSpan(activeTargetBgColor), vStart, vStart + raw.length)
                    } else {
                        // دور المستخدم للتسميع: إظهار الكلمات المنطوقة وإخفاء الباقي
                        val count = recitedWordsCount.coerceAtMost(wordRanges.size)
                        for (i in 0 until count) {
                            if (i < wordRanges.size && !words[i].any { it == '\u06DD' || it == '۝' }) {
                                val range = wordRanges[i]
                                ssb.safeSetSpan(ForegroundColorSpan(successColor), vStart + range.first, vStart + range.last + 1)
                                ssb.safeSetSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), vStart + range.first, vStart + range.last + 1)
                            }
                        }
                        for (i in count until wordRanges.size) {
                            if (i < wordRanges.size && !words[i].any { it == '\u06DD' || it == '۝' }) {
                                val range = wordRanges[i]
                                ssb.safeSetSpan(ForegroundColorSpan(Color.TRANSPARENT), vStart + range.first, vStart + range.last + 1)
                            }
                        }
                    }
                } else {
                    // الآيات القادمة مخفية
                    for (i in 0 until wordRanges.size) {
                        if (!words[i].any { it == '\u06DD' || it == '۝' }) {
                            val range = wordRanges[i]
                            ssb.safeSetSpan(ForegroundColorSpan(Color.TRANSPARENT), vStart + range.first, vStart + range.last + 1)
                        }
                    }
                }
            }
            else -> {}
        }
        
        applyVerseMarkerColoring(context, ssb, v, vStart, ssb.length, isDarkMode)
        appendRukooMarkerIfNeeded(ssb, v, isRukooActive, isKhatma30, isDarkMode)
        ssb.append("\u2004")
        
        val tv = createVerseTextView(context, txtColor)
        tv.text = ssb
        tv.tag = v
        
        val gd = androidx.core.view.GestureDetectorCompat(context, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                when (reviewMode) {
                    ReviewMode.HIFZ -> {
                        val cur = hifzRevealedWords[v.id] ?: 0
                        if (cur == -1) {
                            hifzRevealedWords[v.id] = 1
                        } else if (cur < wordRanges.size) {
                            hifzRevealedWords[v.id] = cur + 1
                        } else {
                            hifzRevealedWords[v.id] = 0
                        }
                        notifyDataSetChanged()
                    }
                    ReviewMode.CONSOLIDATION -> {
                        val cur = consolidationRevealedState[v.id] ?: 0
                        if (cur < 2) {
                            consolidationRevealedState[v.id] = cur + 1
                        } else {
                            consolidationRevealedState[v.id] = 0
                        }
                        notifyDataSetChanged()
                    }
                    ReviewMode.RECITATION_VISIBLE,
                    ReviewMode.RECITATION_HIDDEN,
                    ReviewMode.MEMORIZATION_TUTOR -> {
                        onSelectRecitationVerse?.invoke(v)
                    }
                    else -> {}
                }
                return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (reviewMode == ReviewMode.HIFZ) {
                    val cur = hifzRevealedWords[v.id] ?: 0
                    hifzRevealedWords[v.id] = if (cur == -1) 0 else -1
                    notifyDataSetChanged()
                } else if (reviewMode == ReviewMode.CONSOLIDATION) {
                    val cur = consolidationRevealedState[v.id] ?: 0
                    consolidationRevealedState[v.id] = if (cur == 2) 0 else 2
                    notifyDataSetChanged()
                } else if (reviewMode in listOf(ReviewMode.RECITATION_VISIBLE, ReviewMode.RECITATION_HIDDEN, ReviewMode.MEMORIZATION_TUTOR)) {
                    onSelectRecitationVerse?.invoke(v)
                }
                return true
            }
            override fun onLongPress(e: MotionEvent) {
                highlightedSura = v.sura; highlightedAya = v.aya; notifyDataSetChanged()
                onVerseClickListener(v)
            }
        })
        
        tv.setOnTouchListener { _, ev -> gd.onTouchEvent(ev); true }
        container.addView(tv)
    }

    override fun getItemCount(): Int = blocks.size

    private fun getHizbValues(v: VerseModel): Pair<String, String> {
        val raw = v.hizbQuarterDisplay
        val frac = when { raw.contains("¼") -> "¼"; raw.contains("½") -> "½"; raw.contains("¾") -> "¾"; else -> "" }
        return Pair(frac, if (v.hizbQuarter > 0) (((v.hizbQuarter - 1) / 4) + 1).toString() else "1")
    }

    private fun createSeparatorView(context: android.content.Context, isDark: Boolean, sym: String, right: String, left: String): View {
        val v = LayoutInflater.from(context).inflate(R.layout.view_rukoo_separator, null, false)
        v.findViewById<TextView>(R.id.tvRightValue)?.text = right; v.findViewById<TextView>(R.id.tvSymbol)?.text = sym; v.findViewById<TextView>(R.id.tvLeftValue)?.text = left
        val color = if (isDark) Color.parseColor("#81C784") else Color.parseColor("#00A86B")
        v.findViewById<com.google.android.material.card.MaterialCardView>(R.id.rukooSeparatorRoot)?.setCardBackgroundColor(if (isDark) Color.parseColor("#1A3025") else Color.parseColor("#FAF3E0"))
        v.findViewById<TextView>(R.id.tvRightValue)?.setTextColor(color); v.findViewById<TextView>(R.id.tvSymbol)?.setTextColor(color); v.findViewById<TextView>(R.id.tvLeftValue)?.setTextColor(color)
        return v
    }

    private fun getSuraInfo(sura: Int): Pair<String, Int> {
        val types = arrayOf("مكية", "مدنية", "مدنية", "مدنية", "مدنية", "مكية", "مكية", "مدنية", "مدنية", "مكية", "مكية", "مكية", "مدنية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مدنية", "مكية", "مدنية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مدنية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مدنية", "مدنية", "مدنية", "مكية", "مكية", "مكية", "مكية", "مكية", "مدنية", "مكية", "مدنية", "مدنية", "مدنية", "مدنية", "مدنية", "مدنية", "مدنية", "مدنية", "مدنية", "مدنية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مدنية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مدنية", "مدنية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مكية", "مدنية", "مكية", "مكية", "مكية", "مكية")
        val ayahs = intArrayOf(7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98, 135, 112, 78, 118, 64, 77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88, 75, 85, 54, 53, 89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29, 22, 24, 13, 14, 11, 11, 18, 12, 12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31, 50, 40, 46, 42, 29, 19, 36, 25, 22, 17, 19, 26, 30, 20, 15, 21, 11, 8, 8, 19, 5, 8, 8, 11, 11, 8, 3, 9, 5, 4, 7, 3, 6, 3, 5, 4, 5, 6)
        return if (sura in 1..114) Pair(types[sura - 1], ayahs[sura - 1]) else Pair("مكية", 0)
    }

    private fun formatHizbDisplay(raw: String): String {
        if (raw.isBlank()) return ""
        val clean = raw.replace("(*", "").replace("*)", "").trim()
        val frac = when {
            clean.contains("¼") || clean.contains("1/4") -> "1/4"
            clean.contains("½") || clean.contains("1/2") -> "1/2"
            clean.contains("¾") || clean.contains("3/4") -> "3/4"
            else -> ""
        }
        val digits = clean.filter { it.isDigit() }
        val hizbNum = if (digits.isNotEmpty()) digits else "1"
        return if (frac.isNotEmpty()) "${frac}ح${hizbNum}" else "ح${hizbNum}"
    }

    private fun getManzilAbbr(sura: Int): String {
        return when (sura) { in 1..4 -> "ف 1"; in 5..9 -> "م 2"; in 10..16 -> "ي 3"; in 17..25 -> "ب 4"; in 26..36 -> "ش 5"; in 37..49 -> "و 6"; in 50..114 -> "ق 7"; else -> "" }
    }

    private fun getManzilHeaderInfo(sura: Int): String? {
        return when (sura) {
            1 -> "المنزل الأول"
            5 -> "المنزل الثاني"
            10 -> "المنزل الثالث"
            17 -> "المنزل الرابع"
            26 -> "المنزل الخامس"
            37 -> "المنزل السادس"
            50 -> "المنزل السابع"
            else -> null
        }
    }

    private fun createManzilSeparator(context: android.content.Context, isDark: Boolean, title: String): View {
        val v = LayoutInflater.from(context).inflate(R.layout.view_rukoo_separator, null, false)
        v.findViewById<TextView>(R.id.tvRightValue)?.text = title
        v.findViewById<TextView>(R.id.tvSymbol)?.text = "۞"
        v.findViewById<TextView>(R.id.tvLeftValue)?.text = ""
        val color = if (isDark) Color.parseColor("#81C784") else Color.parseColor("#00A86B")
        v.findViewById<com.google.android.material.card.MaterialCardView>(R.id.rukooSeparatorRoot)?.setCardBackgroundColor(if (isDark) Color.parseColor("#1A3025") else Color.parseColor("#FAF3E0"))
        v.findViewById<TextView>(R.id.tvRightValue)?.setTextColor(color)
        v.findViewById<TextView>(R.id.tvSymbol)?.setTextColor(color)
        v.findViewById<TextView>(R.id.tvLeftValue)?.setTextColor(color)
        return v
    }

    companion object {
        fun isTelevisionDevice(context: Context): Boolean {
            val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
            val isTvUiMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
            val pm = context.packageManager
            val hasLeanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
                pm.hasSystemFeature("android.software.leanback_only")
            val noTouchscreen = !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
            return isTvUiMode || hasLeanback || noTouchscreen
        }

        fun isCarHeadUnit(context: Context): Boolean {
            val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
            val isCarUiMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_CAR
            val pm = context.packageManager
            val isAutomotive = pm.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)
            return isCarUiMode || isAutomotive
        }

        fun isDirectVerseClickContext(context: Context, ev: MotionEvent?): Boolean {
            if (isTelevisionDevice(context) || isCarHeadUnit(context)) return true
            if (ev != null) {
                val toolType = try { ev.getToolType(0) } catch (_: Exception) { MotionEvent.TOOL_TYPE_UNKNOWN }
                if (toolType == MotionEvent.TOOL_TYPE_MOUSE ||
                    ev.isFromSource(InputDevice.SOURCE_MOUSE) ||
                    ev.isFromSource(InputDevice.SOURCE_TOUCHPAD) ||
                    ev.isFromSource(InputDevice.SOURCE_DPAD)
                ) {
                    return true
                }
            }
            val cfg = context.resources.configuration
            // شاشات السيارات اللمسية (مثل 1024x600 و 1280x720) تكون أفقية بعرض 600dp فأكثر
            val isWideLandscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE && cfg.screenWidthDp >= 600
            return isWideLandscape
        }

        fun isColorDark(colorHex: String): Boolean {
            val hex = colorHex.lowercase()
            return hex in listOf("#121212", "#455a64", "#37474f", "#263238", "#d4cec4", "#581825", "#4a0e17", "#800020") ||
                    hex.startsWith("#1") || hex.startsWith("#2") || hex.startsWith("#3") || hex.startsWith("#4") || hex.startsWith("#5") || hex.startsWith("#80")
        }

        fun formatAyahEndMarker(text: String): String {
            if (text.isBlank()) return text
            // Remove narrow no-break space and zero-width spacers (such as before dagger alif \u0670 in Uthmani script)
            val cleaned = text
                .replace("\u202F", "")
                .replace("\u200B", "")
                .replace("\u200C", "")
                .replace("\u200D", "")
                .replace("\uFEFF", "")
            // Ensure non-breaking space before marker \u06DD or ۝
            // Keep \u06DD and digits directly connected so font renders numbers inside the ornament
            return cleaned.replace(Regex("[\\s\\u00A0\\u2000-\\u200F\\uFEFF]+([\\u06DD۝])"), "\u00A0$1")
        }
    }
}
