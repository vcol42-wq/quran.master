package com.sabah.bikhushue

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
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
import com.sabah.bikhushue.data.repository.PrayerTimesRepository
import com.sabah.bikhushue.utils.HapticUtils
import com.sabah.bikhushue.utils.QuranAudioManager
import com.sabah.bikhushue.utils.QuranAudioPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * واجهة الساعة الذكية والشاشات فائقة الصغر (Watch Lite Mode):
 * - خفيفة جداً ولا تستهلك مساحة أو عتاد الساعة، ومتوافقة مع الشاشات الدائرية والمربعة.
 * - مسبحة المعصم: اللمس في أي مكان أو تدوير التاج/الإطار (Rotary Crown) مع اهتزاز مميز عند 33 و100.
 * - عرض الوقت المتبقي للصلاة القادمة + تلاوة أوفلاين سريعة بضغطة واحدة.
 */
class WatchModeActivity : AppCompatActivity() {

    private val phrases = listOf(
        Pair("سُبْحَانَ اللَّهِ", 33),
        Pair("الْحَمْدُ لِلَّهِ", 33),
        Pair("اللَّهُ أَكْبَرُ", 34),
        Pair("اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ", 100),
        Pair("أَسْتَغْفِرُ اللَّهَ الْعَظِيمَ", 100)
    )

    private var phraseIndex = 0
    private var count = 0
    private var totalRounds = 0
    private var rotaryAccumulator = 0f

    private lateinit var tvPrayerTop: TextView
    private lateinit var tvPhrase: TextView
    private lateinit var tvCount: TextView
    private lateinit var tvMeta: TextView
    private lateinit var btnAudioQuick: TextView
    private lateinit var prayerRepo: PrayerTimesRepository

    private var watchPlayer: QuranAudioPlayer? = null
    private var watchAudioPlaying = false
    private var watchSura = 1
    private var watchAya = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        prayerRepo = PrayerTimesRepository.getInstance(this)

        val sp = AppPreferences.salawatProgress(this)
        count = sp.getInt("salawat_count", 0)
        totalRounds = sp.getInt("salawat_rounds", 0)

        setupAudioPlayer()
        buildWatchUi()
        startPrayerTicker()
    }

    private fun setupAudioPlayer() {
        watchPlayer = QuranAudioPlayer(
            context = this,
            onTrackPrepared = { _, _ ->
                watchAudioPlaying = true
                if (::btnAudioQuick.isInitialized) btnAudioQuick.text = "⏸ إيقاف"
            },
            onTrackCompleted = { s, a ->
                val maxA = QuranAudioManager.getAyahCount(s)
                if (a < maxA) playWatchAudio(s, a + 1)
                else if (s < 114) playWatchAudio(s + 1, 1)
                else stopWatchAudio()
            },
            onPlaybackStateChanged = { playing ->
                watchAudioPlaying = playing
                if (::btnAudioQuick.isInitialized) btnAudioQuick.text = if (playing) "⏸ إيقاف" else "🎧 تلاوة"
            },
            onError = { _, _, _ ->
                stopWatchAudio()
                Toast.makeText(this, "نزّل سورة أوفلاين من القراء أولاً", Toast.LENGTH_SHORT).show()
            }
        )
    }

    private fun playWatchAudio(sura: Int, aya: Int) {
        val reciter = QuranAudioManager.getSelectedReciter(this)
            ?: QuranAudioManager.RECITERS.firstOrNull { QuranAudioManager.getDownloadedSurahCount(this, it.id) > 0 }
        if (reciter == null) {
            Toast.makeText(this, "اختر قارئاً من المصحف أولاً 🎧", Toast.LENGTH_SHORT).show()
            return
        }
        watchSura = sura
        watchAya = aya
        val resolved = QuranAudioManager.resolveAudioSource(this, reciter.id, sura, aya) ?: return
        watchPlayer?.play(sura, aya, resolved.first)
    }

    private fun stopWatchAudio() {
        watchPlayer?.stop()
        watchAudioPlaying = false
        if (::btnAudioQuick.isInitialized) btnAudioQuick.text = "🎧 تلاوة"
    }

    private fun buildWatchUi() {
        val theme = ThemeHelper.getThemeColors(this)
        ThemeHelper.applySystemWindowsColors(this)
        val density = resources.displayMetrics.density
        val isRound = try { resources.configuration.isScreenRound } catch (_: Exception) { false }
        val pad = ((if (isRound) 24 else 12) * density).toInt()
        val accent = if (theme.isDark && ColorUtils.calculateLuminance(theme.stroke) < 0.22) {
            Color.parseColor("#E6D5A7")
        } else {
            theme.stroke
        }

        val outerScroll = android.widget.ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(theme.bg)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(theme.bg)
            setPadding(pad, pad, pad, pad)
            isClickable = true
            isFocusable = true
            setOnClickListener { incrementCount() }
        }

        // امتثال تام لمعيار Edge-to-Edge على أندرويد 15/16 وشاشات الساعات الدائرية والمربعة
        ViewCompat.setOnApplyWindowInsetsListener(outerScroll) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // الصلاة القادمة في الأعلى
        tvPrayerTop = TextView(this).apply {
            text = "الصلاة القادمة..."
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
            gravity = Gravity.CENTER
            setPadding((10 * density).toInt(), (3 * density).toInt(), (10 * density).toInt(), (3 * density).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 14 * density
                setColor(ColorUtils.setAlphaComponent(accent, 30))
            }
        }
        root.addView(tvPrayerTop)

        // الذكر الحالي
        tvPhrase = TextView(this).apply {
            text = phrases[phraseIndex].first
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(theme.txt)
            gravity = Gravity.CENTER
            setPadding(0, (8 * density).toInt(), 0, (2 * density).toInt())
        }
        root.addView(tvPhrase)

        // العداد الكبير
        tvCount = TextView(this).apply {
            text = count.toString()
            textSize = 42f
            setTypeface(null, Typeface.BOLD)
            setTextColor(accent)
            gravity = Gravity.CENTER
        }
        root.addView(tvCount)

        tvMeta = TextView(this).apply {
            text = "الهدف: ${phrases[phraseIndex].second} • الدورات: $totalRounds"
            textSize = 10.5f
            setTextColor(ColorUtils.setAlphaComponent(theme.txt, 185))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, (10 * density).toInt())
        }
        root.addView(tvMeta)

        // أزرار سريعة مدمجة في الأسفل
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        fun makeMiniPill(label: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(theme.txt)
                gravity = Gravity.CENTER
                setPadding((10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt())
                background = GradientDrawable().apply {
                    cornerRadius = 14 * density
                    setColor(theme.cardBg)
                    setStroke((1 * density).toInt(), accent)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins((3 * density).toInt(), 0, (3 * density).toInt(), 0)
                }
                setOnClickListener { onClick() }
            }
        }

        actionRow.addView(makeMiniPill("🔄 ذكر") {
            phraseIndex = (phraseIndex + 1) % phrases.size
            count = 0
            updateCounterUi()
            HapticUtils.vibrateSoftConfirm(this)
        })

        btnAudioQuick = makeMiniPill("🎧 تلاوة") {
            if (watchAudioPlaying) stopWatchAudio()
            else playWatchAudio(watchSura, watchAya)
        }
        actionRow.addView(btnAudioQuick)

        actionRow.addView(makeMiniPill("🌅 أذكار") {
            startActivity(Intent(this, AzkarActivity::class.java))
        })

        root.addView(actionRow)

        val btnReturnFull = makeMiniPill("↩ الوضع الكامل") {
            com.sabah.bikhushue.utils.DeviceProfileHelper.setSavedMode(this, "phone")
            startActivity(Intent(this, HomeActivity::class.java))
            finish()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (10 * density).toInt()
            }
        }
        root.addView(btnReturnFull)

        outerScroll.addView(root)
        setContentView(outerScroll)
    }

    private fun incrementCount() {
        val target = phrases[phraseIndex].second
        count++
        when {
            count >= 100 && target >= 100 -> {
                HapticUtils.vibrateHundred(this)
                count = 0
                totalRounds++
            }
            count >= target -> {
                HapticUtils.vibrateGoal(this)
                count = 0
                totalRounds++
            }
            else -> {
                HapticUtils.vibrateTick(this)
            }
        }
        AppPreferences.salawatProgress(this).edit()
            .putInt("salawat_count", count)
            .putInt("salawat_rounds", totalRounds)
            .apply()
        updateCounterUi()
    }

    private fun updateCounterUi() {
        tvPhrase.text = phrases[phraseIndex].first
        tvCount.text = count.toString()
        tvMeta.text = "الهدف: ${phrases[phraseIndex].second} • الدورات: $totalRounds"
    }

    /**
     * دعم تدوير التاج الدوّار أو الإطار (Rotary Crown / Bezel) في الساعات الذكية للتسبيح بدون لمس الشاشة
     */
    override fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        if (event != null &&
            event.action == MotionEvent.ACTION_SCROLL &&
            event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)
        ) {
            val delta = event.getAxisValue(MotionEvent.AXIS_SCROLL)
            rotaryAccumulator += kotlin.math.abs(delta)
            if (rotaryAccumulator >= 1f) {
                rotaryAccumulator = 0f
                incrementCount()
            }
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun startPrayerTicker() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    try {
                        val next = prayerRepo.getNextPrayerInfo()
                        val clean = next.arabicName.replace("صلاة ", "")
                        val cleanTime = next.countdownText.replace("متبقي ", "").trim()
                        tvPrayerTop.text = "🕌 $clean: $cleanTime"
                    } catch (_: Exception) {
                        tvPrayerTop.text = "سبّح بخشوع"
                    }
                    delay(1000L)
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        watchPlayer?.release()
        watchPlayer = null
    }
}
