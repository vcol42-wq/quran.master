package com.sabah.bikhushue

import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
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

/**
 * واجهة القيادة الآمنة والخفيفة لشاشات السيارات (Car Lite Mode):
 * - شاشة واحدة متكاملة بالكامل دون أي حاجة للتمرير (Zero-Scroll Full-Screen) في الوضع الأفقي لشاشة السيارة والوضع العمودي للهاتف.
 * - تتكيف تلقائياً مع ارتفاع وعرض الشاشة (بما فيها شاشات السيارات 800×480 و1024×600 و1280×720).
 * - 4 بطاقات كبيرة عالية التباين (القرآن الصوتي أوفلاين • القراء والتنزيل • مسبحة لمس فوري • المواقيت والأذكار).
 */
class CarModeActivity : AppCompatActivity() {

    private lateinit var tvNextPrayerBanner: TextView
    private lateinit var tvQuranAudioSub: TextView
    private lateinit var tvCarTasbeehCount: TextView
    private lateinit var prayerRepo: PrayerTimesRepository
    private var carTasbeehCount = 0
    private var lastBannerText: String = "جاري حساب الصلاة القادمة..."

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        prayerRepo = PrayerTimesRepository.getInstance(this)
        carTasbeehCount = AppPreferences.salawatProgress(this).getInt("salawat_count", 0)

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
            setPadding((10 * density).toInt(), ((if (isCompactHeight) 5 else 7) * density).toInt(), (10 * density).toInt(), ((if (isCompactHeight) 5 else 7) * density).toInt())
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

        fun createBigCarCard(
            icon: String,
            title: String,
            subtitle: String,
            highlightAccent: Boolean = false,
            onClick: () -> Unit,
            subtitleViewOut: ((TextView) -> Unit)? = null
        ): LinearLayout {
            val cardPadV = ((if (isCompactHeight) 6 else 12) * density).toInt()
            val cardPadH = ((if (isCompactHeight) 8 else 12) * density).toInt()
            val cardMargin = ((if (isCompactHeight) 4 else 5) * density).toInt()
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
                setPadding(0, ((if (isCompactHeight) 2 else 6) * density).toInt(), 0, ((if (isCompactHeight) 2 else 4) * density).toInt())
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

        row2.addView(
            createBigCarCard(
                icon = "📿",
                title = "سبّح / صلِّ ﷺ",
                subtitle = "العدد: $carTasbeehCount / 100",
                onClick = {
                    carTasbeehCount++
                    if (carTasbeehCount > 100) {
                        carTasbeehCount = 1
                        HapticUtils.vibrateHundred(this)
                    }
                    AppPreferences.salawatProgress(this).edit().putInt("salawat_count", carTasbeehCount).apply()
                    tvCarTasbeehCount.text = "العدد: $carTasbeehCount / 100"
                },
                subtitleViewOut = { tvCarTasbeehCount = it }
            )
        )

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
}
