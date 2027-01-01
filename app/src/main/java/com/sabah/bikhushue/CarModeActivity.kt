package com.sabah.bikhushue

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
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
 * - 4 بطاقات ضخمة عالية التباين (القرآن الصوتي أوفلاين • مواقيت الأذان • مسبحة لمس فوري • أذكار الركوب والصباح والمساء)
 * - لا تحمّل قاعدة الأحاديث الضخمة ولا الحركات الثقيلة حفاظاً على عتاد ومساحة شاشة السيارة.
 * - تتيح التبديل في أي وقت للوضع الكامل بالضغط على زر «الوضع الكامل».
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
        val mutedText = ColorUtils.setAlphaComponent(theme.txt, 195)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(theme.bg)
            setPadding((18 * density).toInt(), (14 * density).toInt(), (18 * density).toInt(), (16 * density).toInt())
        }

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(
                bars.left + (18 * density).toInt(),
                bars.top + (12 * density).toInt(),
                bars.right + (18 * density).toInt(),
                bars.bottom + (14 * density).toInt()
            )
            insets
        }

        // الشريط العلوي للسيارة: الساعة الحية + الصلاة القادمة + زر الوضع الكامل
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((14 * density).toInt(), (10 * density).toInt(), (14 * density).toInt(), (10 * density).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (14 * density).toInt()
            }
            background = GradientDrawable().apply {
                cornerRadius = 18 * density
                setColor(theme.cardBg)
                setStroke((1.5f * density).toInt(), accent)
            }
        }

        val tcClock = TextClock(this).apply {
            format12Hour = "hh:mm a"
            format24Hour = "HH:mm"
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
        }
        topBar.addView(tcClock)

        tvNextPrayerBanner = TextView(this).apply {
            text = "جاري حساب الصلاة القادمة..."
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.txt)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (12 * density).toInt()
                marginEnd = (12 * density).toInt()
            }
        }
        topBar.addView(tvNextPrayerBanner)

        val btnFullMode = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "الوضع الكامل"
            textSize = 13f
            cornerRadius = (12 * density).toInt()
            setTextColor(theme.txt)
            strokeColor = ColorStateList.valueOf(accent)
            minimumHeight = (44 * density).toInt()
            setOnClickListener {
                DeviceProfileHelper.setSavedMode(this@CarModeActivity, "phone")
                startActivity(Intent(this@CarModeActivity, HomeActivity::class.java))
                finish()
            }
        }
        topBar.addView(btnFullMode)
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
                setPadding((16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt(), (16 * density).toInt())
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    setMargins((6 * density).toInt(), (6 * density).toInt(), (6 * density).toInt(), (6 * density).toInt())
                }
                background = GradientDrawable().apply {
                    cornerRadius = 22 * density
                    setColor(
                        if (highlightAccent) ColorUtils.blendARGB(theme.cardBg, accent, 0.14f)
                        else theme.cardBg
                    )
                    setStroke(((if (highlightAccent) 2.2f else 1.4f) * density).toInt(), accent)
                }
                setOnClickListener {
                    HapticUtils.vibrateTick(this@CarModeActivity)
                    onClick()
                }
            }

            card.addView(TextView(this).apply {
                text = icon
                textSize = 36f
                gravity = Gravity.CENTER
            })
            card.addView(TextView(this).apply {
                text = title
                textSize = 20f
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.txt)
                gravity = Gravity.CENTER
                setPadding(0, (6 * density).toInt(), 0, (4 * density).toInt())
            })
            val tvSub = TextView(this).apply {
                text = subtitle
                textSize = 13.5f
                setTextColor(mutedText)
                gravity = Gravity.CENTER
            }
            subtitleViewOut?.invoke(tvSub)
            card.addView(tvSub)
            return card
        }

        // شبكة 2 × 2 من البطاقات الضخمة للقيادة الآمنة
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        // 1. القرآن الصوتي والمصحف أوفلاين
        row1.addView(
            createBigCarCard(
                icon = "🎧",
                title = "القرآن الصوتي أوفلاين",
                subtitle = getReciterSummaryText(),
                highlightAccent = true,
                onClick = {
                    val intent = Intent(this, MainActivity::class.java)
                    startActivity(intent)
                },
                subtitleViewOut = { tvQuranAudioSub = it }
            )
        )

        // 2. إدارة القراء وتنزيل باقة السيارة (USB/SD + سقف ذكي)
        row1.addView(
            createBigCarCard(
                icon = "⬇️",
                title = "تنزيل وتغيير القارئ",
                subtitle = "باقة السيارة • USB/SD • كاش ذكي",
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

        // 3. مسبحة اللمس المباشر في السيارة (لمس كامل البطاقة بدون النظر)
        row2.addView(
            createBigCarCard(
                icon = "📿",
                title = "سبّح / صلِّ على النبي ﷺ",
                subtitle = "العدد الحالي: $carTasbeehCount (اضغط للتسبيح)",
                onClick = {
                    carTasbeehCount++
                    if (carTasbeehCount > 100) {
                        carTasbeehCount = 1
                        HapticUtils.vibrateHundred(this)
                    }
                    AppPreferences.salawatProgress(this).edit().putInt("salawat_count", carTasbeehCount).apply()
                    tvCarTasbeehCount.text = "العدد الحالي: $carTasbeehCount / 100 (اضغط للتسبيح)"
                },
                subtitleViewOut = { tvCarTasbeehCount = it }
            )
        )

        // 4. مواقيت الصلاة والأذان + الأذكار
        row2.addView(
            createBigCarCard(
                icon = "🕌",
                title = "مواقيت الصلاة والأذكار",
                subtitle = "اضغط لمواقيت الصلاة (أو مطولاً للأذكار)",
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
        setContentView(root)
    }

    private fun getReciterSummaryText(): String {
        val r = QuranAudioManager.getSelectedReciter(this)
        val storageTag = if (QuranAudioManager.isUseExternalStorage(this)) "USB/SD" else {
            val cap = QuranAudioManager.getStorageCapMb(this)
            if (cap > 0) "سقف ${cap}MB" else "ذاكرة الجهاز"
        }
        return if (r != null) "${r.nameAr} • $storageTag" else "اختر القارئ المفضل • $storageTag"
    }

    private fun startPrayerTicker() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    try {
                        val next = prayerRepo.getNextPrayerInfo()
                        val cleanName = next.arabicName.replace("صلاة ", "")
                        tvNextPrayerBanner.text = "الوقت المتبقي لصلاة $cleanName: ${next.countdownText}"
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
