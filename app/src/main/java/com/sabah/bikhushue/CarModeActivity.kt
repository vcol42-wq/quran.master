package com.sabah.bikhushue

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.TextViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.sabah.bikhushue.data.repository.PrayerTimesRepository
import com.sabah.bikhushue.utils.DeviceProfileHelper
import com.sabah.bikhushue.utils.HapticUtils
import com.sabah.bikhushue.utils.QuranAudioManager
import com.sabah.bikhushue.utils.QuranAudioSheetHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * واجهة القيادة الآمنة والخفيفة لشاشات السيارات (Car Lite Mode):
 * - شاشة واحدة متكاملة بالكامل دون أي حاجة للتمرير (Zero-Scroll Full-Screen) في الوضع الأفقي لشاشة السيارة والوضع العمودي للهاتف.
 * - تتكيف تلقائياً مع ارتفاع وعرض الشاشة (بما فيها شاشات السيارات 800×480 و1024×600 و1280×720).
 * - 4 بطاقات كبيرة عالية التباين تشمل مسبحة خرزات دائرية مضيئة تفاعلية تتبع الثيم وتبديل الأذكار بلمسة واحدة.
 */
class CarModeActivity : AppCompatActivity() {

    private data class CarDhikr(val title: String, val target: Int)

    private val dhikrList = listOf(
        CarDhikr("صلِّ على النبي ﷺ", 100),
        CarDhikr("سُبْحَانَ اللَّهِ", 33),
        CarDhikr("الْحَمْدُ لِلَّهِ", 33),
        CarDhikr("اللَّهُ أَكْبَرُ", 34),
        CarDhikr("أَسْتَغْفِرُ اللَّهَ", 100)
    )

    private lateinit var tvNextPrayerBanner: TextView
    private lateinit var tvQuranAudioSub: TextView
    private lateinit var tvCarDhikrTitle: TextView
    private lateinit var tvCarTasbeehMeta: TextView
    private lateinit var tasbeehRingView: CarTasbeehRingView
    private lateinit var prayerRepo: PrayerTimesRepository

    private var carDhikrIndex = 0
    private var carTasbeehCount = 0
    private var carTasbeehRounds = 0
    private var lastBannerText: String = "جاري حساب الصلاة القادمة..."

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        prayerRepo = PrayerTimesRepository.getInstance(this)

        val sp = AppPreferences.salawatProgress(this)
        carTasbeehCount = sp.getInt("salawat_count", 0)
        carTasbeehRounds = sp.getInt("salawat_rounds", 0)
        carDhikrIndex = sp.getInt("car_dhikr_idx", 0).coerceIn(0, dhikrList.lastIndex)

        buildCarUi()
        startPrayerTicker()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        buildCarUi()
    }

    private fun buildCarUi() {
        val theme = ThemeHelper.getThemeColors(this)
        ThemeHelper.applySystemWindowsColors(this)
        val density = resources.displayMetrics.density
        val cfg = resources.configuration
        val isLandscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE || cfg.screenWidthDp >= 560
        val isCompactHeight = cfg.screenHeightDp < 480

        val accent = if (theme.isDark && ColorUtils.calculateLuminance(theme.stroke) < 0.22) {
            Color.parseColor("#E6D5A7")
        } else {
            theme.stroke
        }
        val mutedText = ColorUtils.setAlphaComponent(theme.txt, 200)

        val outerPadH = ((if (isLandscape) 12 else 14) * density).toInt()
        val outerPadV = ((if (isCompactHeight) 8 else 12) * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(theme.bg)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
            setPadding(outerPadH, outerPadV, outerPadH, outerPadV)
        }

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val tcClock = TextClock(this).apply {
            format12Hour = "hh:mm a"
            format24Hour = "HH:mm"
            textSize = if (isCompactHeight) 18f else if (isLandscape) 20f else 22f
            maxLines = 1
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
        }

        val btnFullMode = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "الوضع الكامل"
            textSize = if (isCompactHeight) 12f else 13f
            maxLines = 1
            cornerRadius = (12 * density).toInt()
            setTextColor(theme.txt)
            strokeColor = ColorStateList.valueOf(accent)
            insetTop = 0
            insetBottom = 0
            minHeight = 0
            minimumHeight = ((if (isCompactHeight) 34 else 38) * density).toInt()
            setPadding((12 * density).toInt(), 0, (12 * density).toInt(), 0)
            setOnClickListener {
                DeviceProfileHelper.setSavedMode(this@CarModeActivity, "phone")
                startActivity(Intent(this@CarModeActivity, HomeActivity::class.java))
                finish()
            }
        }

        tvNextPrayerBanner = TextView(this).apply {
            text = lastBannerText
            textSize = if (isCompactHeight) 13f else 14f
            maxLines = if (isLandscape) 1 else 2
            ellipsize = TextUtils.TruncateAt.END
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.txt)
            gravity = Gravity.CENTER
            setPadding(
                (10 * density).toInt(),
                ((if (isCompactHeight) 5 else 7) * density).toInt(),
                (10 * density).toInt(),
                ((if (isCompactHeight) 5 else 7) * density).toInt()
            )
            background = GradientDrawable().apply {
                cornerRadius = 12 * density
                setColor(ColorUtils.setAlphaComponent(accent, 28))
            }
            if (isLandscape) {
                TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                    this, 11, if (isCompactHeight) 14 else 16, 1, TypedValue.COMPLEX_UNIT_SP
                )
            }
        }

        // الشريط العلوي: صف أفقي واحد أنيق في شاشة السيارة (Landscape) لتوفير الارتفاع، وصفّين واضحين في الهاتف العمودي
        val topBar = LinearLayout(this).apply {
            orientation = if (isLandscape) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                (12 * density).toInt(),
                ((if (isCompactHeight) 7 else 10) * density).toInt(),
                (12 * density).toInt(),
                ((if (isCompactHeight) 7 else 10) * density).toInt()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = ((if (isCompactHeight) 8 else 10) * density).toInt()
            }
            background = GradientDrawable().apply {
                cornerRadius = 16 * density
                setColor(theme.cardBg)
                setStroke((1.5f * density).toInt(), accent)
            }
        }

        if (isLandscape) {
            tcClock.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            tvNextPrayerBanner.layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginStart = (12 * density).toInt()
                marginEnd = (12 * density).toInt()
            }
            topBar.addView(tcClock)
            topBar.addView(tvNextPrayerBanner)
            topBar.addView(btnFullMode)
        } else {
            val topRow1 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (8 * density).toInt()
                }
            }
            tcClock.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            topRow1.addView(tcClock)
            topRow1.addView(btnFullMode)
            topBar.addView(topRow1)

            tvNextPrayerBanner.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            topBar.addView(tvNextPrayerBanner)
        }

        content.addView(topBar)

        val cardPadV = ((if (isCompactHeight) 6 else 12) * density).toInt()
        val cardPadH = ((if (isCompactHeight) 8 else 12) * density).toInt()
        val cardMargin = ((if (isCompactHeight) 4 else 5) * density).toInt()

        fun createBigCarCard(
            icon: String,
            title: String,
            subtitle: String,
            highlightAccent: Boolean = false,
            onClick: () -> Unit,
            subtitleViewOut: ((TextView) -> Unit)? = null
        ): LinearLayout {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(cardPadH, cardPadV, cardPadH, cardPadV)
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(cardMargin, cardMargin, cardMargin, cardMargin)
                }
                background = GradientDrawable().apply {
                    cornerRadius = 18 * density
                    setColor(
                        if (highlightAccent) ColorUtils.blendARGB(theme.cardBg, accent, 0.14f)
                        else theme.cardBg
                    )
                    setStroke(((if (highlightAccent) 2.0f else 1.3f) * density).toInt(), accent)
                }
                setOnClickListener {
                    HapticUtils.vibrateTick(this@CarModeActivity)
                    onClick()
                }
            }

            card.addView(TextView(this).apply {
                text = icon
                textSize = if (isCompactHeight) 22f else if (isLandscape) 26f else 30f
                gravity = Gravity.CENTER
            })
            card.addView(TextView(this).apply {
                text = title
                textSize = if (isCompactHeight) 14f else if (isLandscape) 15.5f else 16f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.txt)
                gravity = Gravity.CENTER
                setPadding(
                    0,
                    ((if (isCompactHeight) 2 else 6) * density).toInt(),
                    0,
                    ((if (isCompactHeight) 2 else 4) * density).toInt()
                )
            })
            val tvSub = TextView(this).apply {
                text = subtitle
                textSize = if (isCompactHeight) 11f else 12.5f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(mutedText)
                gravity = Gravity.CENTER
            }
            subtitleViewOut?.invoke(tvSub)
            card.addView(tvSub)
            return card
        }

        // بطاقة المسبحة الاحترافية الدائرية المضيئة بالخرزات المتدرجة
        fun createEnhancedTasbeehCard(): FrameLayout {
            val currentDhikr = dhikrList[carDhikrIndex]

            val cardFrame = FrameLayout(this).apply {
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins(cardMargin, cardMargin, cardMargin, cardMargin)
                }
                background = GradientDrawable().apply {
                    cornerRadius = 18 * density
                    setColor(ColorUtils.blendARGB(theme.cardBg, accent, 0.08f))
                    setStroke((1.8f * density).toInt(), accent)
                }
            }

            val innerCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(cardPadH, ((if (isCompactHeight) 4 else 8) * density).toInt(), cardPadH, ((if (isCompactHeight) 4 else 8) * density).toInt())
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }

            // شريط علوي مدمج داخل بطاقة المسبحة: اسم الذكر + زر صغير لتبديل الذكر
            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            tvCarDhikrTitle = TextView(this).apply {
                text = currentDhikr.title
                textSize = if (isCompactHeight) 11.5f else 12.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.txt)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = (4 * density).toInt()
                }
            }
            headerRow.addView(tvCarDhikrTitle)

            val btnCycleDhikr = TextView(this).apply {
                text = "🔄"
                textSize = if (isCompactHeight) 10.5f else 11.5f
                gravity = Gravity.CENTER
                setPadding((5 * density).toInt(), (2 * density).toInt(), (5 * density).toInt(), (2 * density).toInt())
                background = GradientDrawable().apply {
                    cornerRadius = 8 * density
                    setColor(ColorUtils.setAlphaComponent(accent, 34))
                    setStroke((1f * density).toInt(), ColorUtils.setAlphaComponent(accent, 140))
                }
                setOnClickListener {
                    cycleCarDhikr()
                }
            }
            headerRow.addView(btnCycleDhikr)
            innerCol.addView(headerRow)

            // حلقة الخرزات المضيئة مع العداد الكبير في الوسط (تتمدد تلقائياً لملء المساحة المتاحة بدون تمرير)
            tasbeehRingView = CarTasbeehRingView(this).apply {
                setColors(accent = accent, textColor = theme.txt, cardBg = theme.cardBg)
                updateProgress(carTasbeehCount, currentDhikr.target)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                ).apply {
                    topMargin = ((if (isCompactHeight) 2 else 4) * density).toInt()
                    bottomMargin = ((if (isCompactHeight) 2 else 4) * density).toInt()
                }
            }
            innerCol.addView(tasbeehRingView)

            // سطر سفلي أنيق يوضح الدورات
            tvCarTasbeehMeta = TextView(this).apply {
                text = formatTasbeehMeta(isCompactHeight)
                textSize = if (isCompactHeight) 10.5f else 11.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(mutedText)
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            innerCol.addView(tvCarTasbeehMeta)

            cardFrame.addView(innerCol)

            cardFrame.setOnClickListener {
                incrementCarTasbeeh(isCompactHeight)
            }
            cardFrame.setOnLongClickListener {
                cycleCarDhikr()
                true
            }

            return cardFrame
        }

        // شبكة 2 × 2 تملأ الشاشة بالكامل بدون تمرير نهائياً (weight = 1 لكل صف ولكل بطاقة)
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        row1.addView(
            createBigCarCard(
                icon = "🎧",
                title = "القرآن الصوتي",
                subtitle = getReciterSummaryText(),
                highlightAccent = true,
                onClick = {
                    startActivity(Intent(this, MainActivity::class.java))
                },
                subtitleViewOut = { tvQuranAudioSub = it }
            )
        )

        row1.addView(
            createBigCarCard(
                icon = "⬇️",
                title = "القراء والتنزيل",
                subtitle = "باقة السيارة • أوفلاين",
                onClick = {
                    val suraNames = QuranAudioManager.getAllSurahNamesArray(this)
                    QuranAudioSheetHelper.show(
                        context = this,
                        currentSura = 18,
                        currentSuraName = QuranAudioManager.getSurahNameAr(this, 18),
                        suraNames = suraNames,
                        promptChooseToPlay = false
                    ) { reciter ->
                        tvQuranAudioSub.text = getReciterSummaryText()
                        Toast.makeText(this, "القارئ المختار: ${reciter.nameAr}", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        )

        row2.addView(createEnhancedTasbeehCard())

        row2.addView(
            createBigCarCard(
                icon = "🕌",
                title = "المواقيت والأذكار",
                subtitle = "المواقيت • مطولاً للأذكار",
                onClick = {
                    startActivity(Intent(this, AthanActivity::class.java))
                }
            ).apply {
                setOnLongClickListener {
                    startActivity(Intent(this@CarModeActivity, AzkarActivity::class.java))
                    true
                }
            }
        )

        content.addView(row1)
        content.addView(row2)
        root.addView(content)
        setContentView(root)
    }

    private fun incrementCarTasbeeh(isCompactHeight: Boolean) {
        val target = dhikrList[carDhikrIndex].target
        carTasbeehCount++
        when {
            carTasbeehCount >= 100 && target >= 100 -> {
                HapticUtils.vibrateHundred(this)
                carTasbeehCount = 0
                carTasbeehRounds++
            }
            carTasbeehCount >= target -> {
                HapticUtils.vibrateGoal(this)
                carTasbeehCount = 0
                carTasbeehRounds++
            }
            else -> {
                HapticUtils.vibrateTick(this)
            }
        }
        AppPreferences.salawatProgress(this).edit()
            .putInt("salawat_count", carTasbeehCount)
            .putInt("salawat_rounds", carTasbeehRounds)
            .apply()

        tasbeehRingView.updateProgress(carTasbeehCount, target)
        tasbeehRingView.animate().cancel()
        tasbeehRingView.scaleX = 0.94f
        tasbeehRingView.scaleY = 0.94f
        tasbeehRingView.animate().scaleX(1f).scaleY(1f).setDuration(130L).start()
        tvCarTasbeehMeta.text = formatTasbeehMeta(isCompactHeight)
    }

    private fun cycleCarDhikr() {
        carDhikrIndex = (carDhikrIndex + 1) % dhikrList.size
        carTasbeehCount = 0
        val current = dhikrList[carDhikrIndex]
        AppPreferences.salawatProgress(this).edit()
            .putInt("car_dhikr_idx", carDhikrIndex)
            .putInt("salawat_count", 0)
            .apply()
        HapticUtils.vibrateSoftConfirm(this)
        tvCarDhikrTitle.text = current.title
        tasbeehRingView.updateProgress(0, current.target)
        val isCompactHeight = resources.configuration.screenHeightDp < 480
        tvCarTasbeehMeta.text = formatTasbeehMeta(isCompactHeight)
    }

    private fun formatTasbeehMeta(isCompactHeight: Boolean): String {
        return "الدورات: $carTasbeehRounds"
    }

    private fun getReciterSummaryText(): String {
        val r = QuranAudioManager.getSelectedReciter(this)
        val storageTag = if (QuranAudioManager.isUseExternalStorage(this)) "USB/SD" else {
            val cap = QuranAudioManager.getStorageCapMb(this)
            if (cap > 0) "سقف ${cap}MB" else "أوفلاين"
        }
        return if (r != null) "${r.nameAr} • $storageTag" else "اختر القارئ • $storageTag"
    }

    private fun startPrayerTicker() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    try {
                        val next = prayerRepo.getNextPrayerInfo()
                        val cleanName = next.arabicName.replace("صلاة ", "")
                        val cleanTime = next.countdownText.replace("متبقي ", "").trim()
                        lastBannerText = "الوقت المتبقي لصلاة $cleanName: $cleanTime"
                        tvNextPrayerBanner.text = lastBannerText
                    } catch (_: Exception) {
                        lastBannerText = "سبّح بخشوع • وضع السيارة"
                        tvNextPrayerBanner.text = lastBannerText
                    }
                    delay(1000L)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::tvQuranAudioSub.isInitialized) {
            tvQuranAudioSub.text = getReciterSummaryText()
        }
    }

    /**
     * رسم فيكتور خفيف جداً (Canvas) لحلقة مسبحة دائرية مضيئة بـ 33 خرزة لؤلؤية وهالة للخرزة النشطة
     * بدون أي صور نقطية (Zero Bitmap Memory) ومتناسقة مع كافة ثيمات التطبيق ومقاسات شاشات السيارات.
     */
    private class CarTasbeehRingView(context: Context) : View(context) {
        private var count = 0
        private var target = 100
        private var accentColor = Color.parseColor("#E6D5A7")
        private var primaryTextColor = Color.WHITE
        private var surfaceBg = Color.parseColor("#263238")

        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val beadOffPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val beadOnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val beadShinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = ColorUtils.setAlphaComponent(Color.WHITE, 175)
        }
        private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val innerCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val arcRect = RectF()

        fun setColors(accent: Int, textColor: Int, cardBg: Int) {
            val luminousAccent = ColorUtils.blendARGB(accent, Color.parseColor("#E6C87A"), 0.35f)
            accentColor = luminousAccent
            primaryTextColor = textColor
            surfaceBg = cardBg
            trackPaint.color = ColorUtils.setAlphaComponent(luminousAccent, 46)
            arcPaint.color = ColorUtils.setAlphaComponent(luminousAccent, 210)
            beadOffPaint.color = ColorUtils.setAlphaComponent(textColor, 62)
            beadOnPaint.color = luminousAccent
            haloPaint.color = ColorUtils.setAlphaComponent(luminousAccent, 90)
            innerCirclePaint.color = ColorUtils.blendARGB(cardBg, luminousAccent, 0.11f)
            countPaint.color = textColor
            targetPaint.color = ColorUtils.setAlphaComponent(luminousAccent, 235)
            invalidate()
        }

        fun updateProgress(newCount: Int, newTarget: Int) {
            count = newCount.coerceAtLeast(0)
            target = newTarget.coerceAtLeast(1)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val cx = w / 2f
            val cy = h / 2f
            val minSide = min(w, h)
            val beadRadius = (minSide * 0.036f).coerceIn(3f, 8.5f)
            val ringRadius = (minSide / 2f) - beadRadius * 2.2f
            if (ringRadius <= 12f) return

            // قرص داخلي ناعم يعطي عمقاً فاخراً للعداد
            canvas.drawCircle(cx, cy, ringRadius - beadRadius * 1.45f, innerCirclePaint)

            // مسار الحلقة الخلفي + قوس التقدم السلس
            trackPaint.strokeWidth = beadRadius * 0.8f
            arcPaint.strokeWidth = beadRadius * 0.9f
            arcRect.set(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius)
            canvas.drawCircle(cx, cy, ringRadius, trackPaint)

            val ratio = (count.toFloat() / target.toFloat()).coerceIn(0f, 1f)
            if (ratio > 0f) {
                canvas.drawArc(arcRect, -90f, 360f * ratio, false, arcPaint)
            }

            // رسم 33 خرزة لؤلؤية متناسقة حول الحلقة
            val totalBeads = 33
            val litBeads = if (count == 0) 0 else ((ratio * totalBeads).toInt()).coerceIn(1, totalBeads)
            for (i in 0 until totalBeads) {
                val angleRad = Math.toRadians((-90.0) + (360.0 * i / totalBeads))
                val bx = cx + (ringRadius * cos(angleRad)).toFloat()
                val by = cy + (ringRadius * sin(angleRad)).toFloat()
                val isLit = i < litBeads
                val isActive = isLit && i == litBeads - 1

                if (isActive) {
                    canvas.drawCircle(bx, by, beadRadius * 1.9f, haloPaint)
                    canvas.drawCircle(bx, by, beadRadius * 1.25f, beadOnPaint)
                    canvas.drawCircle(bx - beadRadius * 0.3f, by - beadRadius * 0.3f, beadRadius * 0.35f, beadShinePaint)
                } else if (isLit) {
                    canvas.drawCircle(bx, by, beadRadius, beadOnPaint)
                    canvas.drawCircle(bx - beadRadius * 0.25f, by - beadRadius * 0.25f, beadRadius * 0.28f, beadShinePaint)
                } else {
                    canvas.drawCircle(bx, by, beadRadius * 0.72f, beadOffPaint)
                }
            }

            // الرقم الكبير الواضح في مركز الحلقة + الهدف أسفله
            countPaint.textSize = (ringRadius * 0.72f).coerceIn(18f, 110f)
            targetPaint.textSize = (ringRadius * 0.26f).coerceIn(10f, 38f)

            val countMetrics = countPaint.fontMetrics
            val countBaseline = cy - (countMetrics.ascent + countMetrics.descent) / 2f - ringRadius * 0.10f
            canvas.drawText(count.toString(), cx, countBaseline, countPaint)

            val targetBaseline = countBaseline + targetPaint.textSize * 1.28f
            canvas.drawText("/ $target", cx, targetBaseline, targetPaint)
        }
    }
}
