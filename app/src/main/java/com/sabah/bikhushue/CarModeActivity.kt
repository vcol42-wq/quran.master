package com.sabah.bikhushue

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
 * - تصميم متجاوب بالكامل يعمل بوضوح تام في الوضع الأفقي (شاشة السيارة) والوضع العمودي (الهاتف) بدون تقطيع أي كلمة.
 * - 4 بطاقات كبيرة عالية التباين (القرآن الصوتي أوفلاين • تنزيل وتغيير القارئ • مسبحة لمس فوري • مواقيت الصلاة والأذكار).
 */
class CarModeActivity : AppCompatActivity() {

    private lateinit var tvNextPrayerBanner: TextView
    private lateinit var tvQuranAudioSub: TextView
    private lateinit var tvCarTasbeehCount: TextView
    private lateinit var prayerRepo: PrayerTimesRepository
    private var carTasbeehCount = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        prayerRepo = PrayerTimesRepository.getInstance(this)
        carTasbeehCount = AppPreferences.salawatProgress(this).getInt("salawat_count", 0)

        buildCarUi()
        startPrayerTicker()
    }

    private fun buildCarUi() {
        val theme = ThemeHelper.getThemeColors(this)
        ThemeHelper.applySystemWindowsColors(this)
        val density = resources.displayMetrics.density
        val accent = if (theme.isDark && ColorUtils.calculateLuminance(theme.stroke) < 0.22) {
            Color.parseColor("#E6D5A7")
        } else {
            theme.stroke
        }
        val mutedText = ColorUtils.setAlphaComponent(theme.txt, 200)

        val outerScroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(theme.bg)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(theme.bg)
            setPadding((14 * density).toInt(), (12 * density).toInt(), (14 * density).toInt(), (14 * density).toInt())
        }

        ViewCompat.setOnApplyWindowInsetsListener(outerScroll) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // الشريط العلوي المرتب بصفّين مستقلين لمنع تداخل أو تقطيع النصوص في أي قياس شاشة
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * density).toInt(), (12 * density).toInt(), (14 * density).toInt(), (12 * density).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (12 * density).toInt()
            }
            background = GradientDrawable().apply {
                cornerRadius = 18 * density
                setColor(theme.cardBg)
                setStroke((1.5f * density).toInt(), accent)
            }
        }

        // الصف العلوي: الساعة + زر العودة للوضع الكامل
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

        val tcClock = TextClock(this).apply {
            format12Hour = "hh:mm a"
            format24Hour = "HH:mm"
            textSize = 22f
            maxLines = 1
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        topRow1.addView(tcClock)

        val btnFullMode = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "الوضع الكامل"
            textSize = 13f
            maxLines = 1
            cornerRadius = (12 * density).toInt()
            setTextColor(theme.txt)
            strokeColor = ColorStateList.valueOf(accent)
            insetTop = 0
            insetBottom = 0
            minimumHeight = (40 * density).toInt()
            setPadding((14 * density).toInt(), 0, (14 * density).toInt(), 0)
            setOnClickListener {
                DeviceProfileHelper.setSavedMode(this@CarModeActivity, "phone")
                startActivity(Intent(this@CarModeActivity, HomeActivity::class.java))
                finish()
            }
        }
        topRow1.addView(btnFullMode)
        topBar.addView(topRow1)

        // الصف الثاني: شريط الصلاة القادمة بعرض كامل ووضوح تام بدون اقتطاع
        tvNextPrayerBanner = TextView(this).apply {
            text = "جاري حساب الصلاة القادمة..."
            textSize = 14f
            maxLines = 2
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.txt)
            gravity = Gravity.CENTER
            setPadding((10 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            background = GradientDrawable().apply {
                cornerRadius = 12 * density
                setColor(ColorUtils.setAlphaComponent(accent, 28))
            }
        }
        topBar.addView(tvNextPrayerBanner)
        root.addView(topBar)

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
                minimumHeight = (152 * density).toInt()
                setPadding((12 * density).toInt(), (14 * density).toInt(), (12 * density).toInt(), (14 * density).toInt())
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins((5 * density).toInt(), (5 * density).toInt(), (5 * density).toInt(), (5 * density).toInt())
                }
                background = GradientDrawable().apply {
                    cornerRadius = 20 * density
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
                textSize = 30f
                gravity = Gravity.CENTER
            })
            card.addView(TextView(this).apply {
                text = title
                textSize = 15.5f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.txt)
                gravity = Gravity.CENTER
                setPadding(0, (6 * density).toInt(), 0, (4 * density).toInt())
            })
            val tvSub = TextView(this).apply {
                text = subtitle
                textSize = 12f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(mutedText)
                gravity = Gravity.CENTER
            }
            subtitleViewOut?.invoke(tvSub)
            card.addView(tvSub)
            return card
        }

        // شبكة 2 × 2 من البطاقات الواضحة والمقروءة بالكامل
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

        root.addView(row1)
        root.addView(row2)
        outerScroll.addView(root)
        setContentView(outerScroll)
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
                        tvNextPrayerBanner.text = "الوقت المتبقي لصلاة $cleanName: $cleanTime"
                    } catch (_: Exception) {
                        tvNextPrayerBanner.text = "سبّح بخشوع • وضع السيارة"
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
