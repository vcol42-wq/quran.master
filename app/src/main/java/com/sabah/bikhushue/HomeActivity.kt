package com.sabah.bikhushue

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.card.MaterialCardView
import com.sabah.bikhushue.data.repository.PrayerTimesRepository
import com.sabah.bikhushue.data.repository.QuranRepository
import com.sabah.bikhushue.data.repository.SettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * الشاشة الرئيسية الموحدة لتطبيق سبح بخشوع.
 * تدعم التبديل السلس بين:
 * 1. واجهة البطاقات الكلاسيكية الفاخرة (Cards UI).
 * 2. الواجهة التفاعلية المبتكرة بمسبحة الخرز (Interactive Beaded UI).
 */
class HomeActivity : AppCompatActivity() {

    private var isBottomBarVisible = true
    private val floatingAnimators = mutableListOf<ObjectAnimator>()

    private lateinit var prayerRepo: PrayerTimesRepository
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var quranRepo: QuranRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        prayerRepo = PrayerTimesRepository.getInstance(this)
        settingsRepo = SettingsRepository.getInstance(this)
        quranRepo = QuranRepository.getInstance(this)

        // استعادة تلقائية ذكية لتقدم الأوراد في حال فُقدت البيانات بعد تحديث، دون المساس بالبيانات القائمة
        com.sabah.bikhushue.utils.UserProgressBackupManager.restoreSnapshotIfEmpty(this)

        // على شاشات السيارات أو الساعات فقط: فتح الواجهة المصممة لها مع إبقاء تجربة وبنية الهواتف كاملة 100%
        when (com.sabah.bikhushue.utils.DeviceProfileHelper.resolveProfile(this)) {
            com.sabah.bikhushue.utils.DeviceProfile.CAR_LITE -> {
                startActivity(Intent(this, CarModeActivity::class.java))
                finish()
                return
            }
            com.sabah.bikhushue.utils.DeviceProfile.WATCH_LITE -> {
                startActivity(Intent(this, WatchModeActivity::class.java))
                finish()
                return
            }
            else -> {}
        }

        val isCardsMode = settingsRepo.getHomeStyle() == "cards"
        if (isCardsMode) {
            setContentView(R.layout.activity_home)
            setupCardsHomeUi()
        } else {
            setContentView(R.layout.activity_experimental_home)
            setupInteractiveHomeUi()
        }

        startBackgroundTasks()

        if (!settingsRepo.hasSeenOnboarding()) {
            window.decorView.post {
                OnboardingHelper.showOnboardingDialog(this, settingsRepo)
            }
        }
    }

    // =========================================================================
    // 1. إعداد واجهة البطاقات (Cards Home UI)
    // =========================================================================
    private fun setupCardsHomeUi() {
        val root = findViewById<View>(R.id.homeRoot)
        if (root != null) {
            ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
                val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
                insets
            }
        }

        BottomBarHelper.setupBottomBar(this, onThemeChanged = { applyCardsTheme() })

        val scrollView = findViewById<ScrollView>(R.id.homeScrollView)
        scrollView?.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            val dy = scrollY - oldScrollY
            if (dy > 30 && isBottomBarVisible) toggleBottomBar()
            else if (dy < -30 && !isBottomBarVisible) toggleBottomBar()
        }

        // زر الانتقال للواجهة التفاعلية
        findViewById<View>(R.id.btnSwitchToExpHome)?.setOnClickListener {
            performHapticClick()
            settingsRepo.setHomeStyle("interactive")
            recreate()
        }

        // 1. كارت المتابعة والتدفق الروحي (Dynamic Flow Header Card)
        val openQuranAction = View.OnClickListener {
            performHapticClick()
            if (DatabaseDownloader.isQuranDbReady(this)) {
                startActivity(Intent(this, MainActivity::class.java))
            } else {
                Toast.makeText(this, "جاري تجهيز بيانات المصحف...", Toast.LENGTH_SHORT).show()
                startDatabaseDownload()
            }
        }
        findViewById<View>(R.id.cardDynamicHeader)?.setOnClickListener(openQuranAction)
        findViewById<View>(R.id.cardQuran)?.setOnClickListener(openQuranAction)

        // تحديث نص آخر قراءة في الكارت
        val lastPos = quranRepo.getLastPosition()
        val tvDynamicSubtitle = findViewById<TextView>(R.id.tvDynamicHeaderSubtitle)
        if (tvDynamicSubtitle != null && lastPos.first > 0) {
            tvDynamicSubtitle.text = "انقر للمتابعة من حيث توقفت"
        }

        // 2. كارت الصلاة على النبي (يفتح المسبحة الحلزونية)
        findViewById<View>(R.id.cardSalawat)?.setOnClickListener {
            performHapticClick()
            startActivity(Intent(this, SpiralTasbeehActivity::class.java))
        }

        // 3. بطاقة ففروا إلى الله (صورة فقط)
        findViewById<View>(R.id.cardFafirru)?.setOnClickListener {
            performHapticClick()
            val intent = Intent(this, AzkarActivity::class.java)
            intent.putExtra("category", "دعاء المحزون")
            startActivity(intent)
        }

        // 4. كارت الأذكار والدعاء
        findViewById<View>(R.id.cardAzkar)?.setOnClickListener {
            performHapticClick()
            startActivity(Intent(this, AzkarActivity::class.java))
        }

        // 5. كارت التسبيح (سبح بخشوع)
        findViewById<View>(R.id.cardTasbeeh)?.setOnClickListener {
            performHapticClick()
            startActivity(Intent(this, TasbeehActivity::class.java))
        }

        // 6. كارت الاستغفار
        findViewById<View>(R.id.cardIstighfar)?.setOnClickListener {
            performHapticClick()
            val intent = Intent(this, SpiralTasbeehActivity::class.java)
            intent.putExtra("mode", "istighfar")
            startActivity(intent)
        }

        // 7. كارت مواقيت الصلاة
        findViewById<View>(R.id.cardPrayer)?.setOnClickListener {
            performHapticClick()
            startActivity(Intent(this, AthanActivity::class.java))
        }

        // 7.5 كارت منبه السحور (يفتح قسم ضبط منبه السحور الاحترافي مباشرة)
        findViewById<View>(R.id.cardSuhoor)?.setOnClickListener {
            performHapticClick()
            val intent = Intent(this, AthanActivity::class.java)
            intent.putExtra("open_suhoor_settings", true)
            startActivity(intent)
        }

        // 8. كارت الأحاديث النبوية (الأربعينات النبوية)
        findViewById<View>(R.id.cardHadith)?.setOnClickListener {
            performHapticClick()
            startActivity(Intent(this, FortiesHadithActivity::class.java))
        }

        // 9. كارت نسخة سطح المكتب وقناة الدعم عبر واتساب
        findViewById<View>(R.id.cardDesktopSupport)?.setOnClickListener {
            performHapticClick()
            SupportHelper.showDesktopAndSupportDialog(this)
        }

        // 10. كارت الإعدادات في الأسفل
        findViewById<View>(R.id.cardSettings)?.setOnClickListener {
            performHapticClick()
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        applyCardsTheme()
    }

    private fun applyCardsTheme() {
        val theme = ThemeHelper.getThemeColors(this)
        ThemeHelper.applySystemWindowsColors(this)

        val root = findViewById<View>(R.id.homeRoot) ?: return
        root.setBackgroundColor(theme.bg)

        val windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)
        windowInsetsController.isAppearanceLightStatusBars = !theme.isDark
        windowInsetsController.isAppearanceLightNavigationBars = !theme.isDark

        val cardBg = theme.cardBg
        val strokeColor = theme.stroke
        val titleColor = if (theme.isDark) Color.WHITE else Color.parseColor("#2E5B42")
        val subtitleColor = if (theme.isDark) Color.parseColor("#FEF3C7") else Color.parseColor("#8B7355")
        val cardShadowColor = if (theme.isDark) Color.TRANSPARENT else Color.parseColor("#182E5B42")

        // 1. Dynamic Header Card & Shadow
        findViewById<MaterialCardView>(R.id.cardDynamicHeaderShadow)?.setCardBackgroundColor(cardShadowColor)
        findViewById<MaterialCardView>(R.id.cardDynamicHeader)?.apply {
            setCardBackgroundColor(cardBg)
            this.strokeColor = strokeColor
        }
        findViewById<TextView>(R.id.tvDynamicHeaderTitle)?.setTextColor(titleColor)
        findViewById<TextView>(R.id.tvDynamicHeaderSubtitle)?.setTextColor(subtitleColor)
        findViewById<ImageView>(R.id.ivDynamicHeaderArrow)?.setColorFilter(if (theme.isDark) Color.parseColor("#FEF3C7") else strokeColor)

        // 2. Salawat Card & Shadow
        findViewById<MaterialCardView>(R.id.cardSalawatShadow)?.setCardBackgroundColor(cardShadowColor)
        findViewById<MaterialCardView>(R.id.cardSalawat)?.apply {
            setCardBackgroundColor(cardBg)
            this.strokeColor = strokeColor
        }
        findViewById<TextView>(R.id.tvSalawatBannerTitle)?.setTextColor(if (theme.isDark) Color.parseColor("#FEF3C7") else Color.parseColor("#3D2B1F"))
        findViewById<ImageView>(R.id.ivSalawatArrow)?.setColorFilter(if (theme.isDark) Color.parseColor("#FEF3C7") else strokeColor)

        // 3. Fafirru Card & Shadow
        findViewById<MaterialCardView>(R.id.cardFafirruShadow)?.setCardBackgroundColor(cardShadowColor)
        findViewById<MaterialCardView>(R.id.cardFafirru)?.apply {
            setCardBackgroundColor(cardBg)
            this.strokeColor = strokeColor
        }

        // 4. Grid Cards (Quran, Azkar, Tasbeeh, Istighfar, Prayer, Hadith, DesktopSupport) & Shadows
        val gridShadowIds = listOf(
            R.id.cardQuranShadow, R.id.cardAzkarShadow,
            R.id.cardTasbeehShadow, R.id.cardIstighfarShadow, R.id.cardPrayerShadow,
            R.id.cardSuhoorShadow, R.id.cardHadithShadow, R.id.cardDesktopSupportShadow
        )
        gridShadowIds.forEach { id ->
            findViewById<MaterialCardView>(id)?.setCardBackgroundColor(cardShadowColor)
        }

        val gridCardIds = listOf(
            R.id.cardQuran, R.id.cardAzkar,
            R.id.cardTasbeeh, R.id.cardIstighfar, R.id.cardPrayer,
            R.id.cardSuhoor, R.id.cardHadith, R.id.cardDesktopSupport
        )
        gridCardIds.forEach { id ->
            findViewById<MaterialCardView>(id)?.apply {
                setCardBackgroundColor(cardBg)
                this.strokeColor = strokeColor
            }
        }

        findViewById<TextView>(R.id.tvCardQuranTitle)?.setTextColor(titleColor)
        findViewById<TextView>(R.id.tvCardAzkarTitle)?.setTextColor(titleColor)
        findViewById<TextView>(R.id.tvCardTasbeehTitle)?.setTextColor(titleColor)
        findViewById<TextView>(R.id.tvCardIstighfarTitle)?.setTextColor(titleColor)
        findViewById<TextView>(R.id.tvCardPrayerTitle)?.setTextColor(titleColor)
        findViewById<TextView>(R.id.tvCardPrayerSubtitle)?.setTextColor(subtitleColor)
        findViewById<ImageView>(R.id.ivPrayerArrow)?.setColorFilter(if (theme.isDark) Color.parseColor("#FEF3C7") else strokeColor)

        // Suhoor Alarm Card Theme & Live Status
        findViewById<TextView>(R.id.tvCardSuhoorTitle)?.setTextColor(titleColor)
        findViewById<TextView>(R.id.tvCardSuhoorSubtitle)?.setTextColor(subtitleColor)
        findViewById<ImageView>(R.id.ivSuhoorArrow)?.setColorFilter(if (theme.isDark) Color.parseColor("#FEF3C7") else strokeColor)
        findViewById<MaterialCardView>(R.id.cardSuhoorIconBox)?.apply {
            setCardBackgroundColor(androidx.core.graphics.ColorUtils.setAlphaComponent(strokeColor, if (theme.isDark) 36 else 24))
            this.strokeColor = androidx.core.graphics.ColorUtils.setAlphaComponent(strokeColor, 110)
        }
        updateSuhoorHomeCard(theme)

        // Hadith Card Theme & Live Reading Progress
        findViewById<TextView>(R.id.tvCardHadithTitle)?.setTextColor(titleColor)
        findViewById<TextView>(R.id.tvCardHadithSubtitle)?.setTextColor(subtitleColor)
        findViewById<TextView>(R.id.tvCardHadithBooksBadge)?.setTextColor(if (theme.isDark) Color.parseColor("#FFE082") else Color.parseColor("#8B7355"))
        findViewById<ImageView>(R.id.ivHadithArrow)?.setColorFilter(if (theme.isDark) Color.parseColor("#FEF3C7") else strokeColor)
        findViewById<ImageView>(R.id.ivHadithIcon)?.setColorFilter(if (theme.isDark) Color.parseColor("#80CBC4") else Color.parseColor("#2E5B42"))
        updateHadithLibraryHomeCard(theme)

        // Desktop & Support Card Theme
        findViewById<TextView>(R.id.tvCardDesktopTitle)?.setTextColor(titleColor)
        findViewById<TextView>(R.id.tvCardDesktopSubtitle)?.setTextColor(subtitleColor)
        findViewById<ImageView>(R.id.ivDesktopArrow)?.setColorFilter(if (theme.isDark) Color.parseColor("#FEF3C7") else strokeColor)

        // 5. Switch Button
        val btnSwitchToExpHome = findViewById<MaterialCardView>(R.id.btnSwitchToExpHome)
        btnSwitchToExpHome?.apply {
            setCardBackgroundColor(cardBg)
            this.strokeColor = strokeColor
        }
        findViewById<TextView>(R.id.tvSwitchToExpText)?.setTextColor(titleColor)

        // 6. Footer Card
        findViewById<MaterialCardView>(R.id.cardSettings)?.apply {
            setCardBackgroundColor(cardBg)
            this.strokeColor = strokeColor
        }
        findViewById<TextView>(R.id.tvHomeFooterTitle)?.setTextColor(titleColor)
        findViewById<TextView>(R.id.tvHomeFooterSubtitle)?.setTextColor(subtitleColor)

        BottomBarHelper.setupBottomBar(this, onThemeChanged = { applyCardsTheme() })
    }

    // =========================================================================
    // 2. إعداد الواجهة التفاعلية بالخرز (Interactive Beaded Home UI)
    // =========================================================================
    private fun setupInteractiveHomeUi() {
        val root = findViewById<View>(R.id.expHomeRoot)
        if (root != null) {
            ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
                val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
                insets
            }
        }

        BottomBarHelper.setupBottomBar(this, onThemeChanged = { applyInteractiveTheme() })
        setupScrollAndNavigation()
        setupBeadClickHandlers()
        setupFloatingAnimations()
        startNextPrayerLiveUpdates()
        applyInteractiveTheme()
    }

    private fun setupScrollAndNavigation() {
        val scrollView = findViewById<ScrollView>(R.id.expScrollView)
        scrollView?.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            val dy = scrollY - oldScrollY
            if (dy > 30 && isBottomBarVisible) toggleBottomBar()
            else if (dy < -30 && !isBottomBarVisible) toggleBottomBar()
        }

        // زر الانتقال لواجهة البطاقات
        findViewById<View>(R.id.btnSwitchToStandardHome)?.setOnClickListener {
            performHapticClick()
            settingsRepo.setHomeStyle("cards")
            recreate()
        }

        // Top Header Click: Scroll to bottom
        val scrollToBottomAction = View.OnClickListener {
            scrollView?.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
        }
        findViewById<View>(R.id.btnScrollToTopCard)?.setOnClickListener(scrollToBottomAction)
        findViewById<View>(R.id.btnScrollToTop)?.setOnClickListener(scrollToBottomAction)

        // Footer Card: Scroll to top
        val scrollToTopAction = View.OnClickListener {
            scrollView?.smoothScrollTo(0, 0)
        }
        findViewById<View>(R.id.cardFooterScrollToTop)?.setOnClickListener(scrollToTopAction)
        findViewById<View>(R.id.btnFooterScrollToTop)?.setOnClickListener(scrollToTopAction)

        // Footer Article Card
        findViewById<View>(R.id.cardFooterGhg)?.setOnClickListener {
            performHapticClick()
            startActivity(Intent(this, ArticleActivity::class.java))
        }

        // Top Panel: Duaa Al-Mahzoon
        findViewById<MaterialCardView>(R.id.panelTopHeader)?.setOnClickListener {
            animateBeadSlideAndOpen(it, directionUp = true) {
                val intent = Intent(this, AzkarActivity::class.java)
                intent.putExtra("category", "دعاء المحزون")
                startActivity(intent)
            }
        }
    }

    private fun setupBeadClickHandlers() {
        // Goal 1: Settings
        findViewById<View>(R.id.cardAg)?.setOnClickListener {
            animateBeadSlideAndOpen(it, directionUp = true) {
                startActivity(Intent(this, SettingsActivity::class.java))
            }
        }

        // Goal 2: Quran
        findViewById<View>(R.id.cardMushaf)?.setOnClickListener {
            animateBeadSlideAndOpen(it, directionUp = true) {
                if (DatabaseDownloader.isQuranDbReady(this)) {
                    startActivity(Intent(this, MainActivity::class.java))
                } else {
                    Toast.makeText(this, "جاري تنزيل بيانات المصحف، يرجى الانتظار قليلاً...", Toast.LENGTH_SHORT).show()
                    if (!DatabaseDownloader.isDownloading) {
                        startDatabaseDownload()
                    }
                }
            }
        }

        // Goal 3: Azkar
        findViewById<View>(R.id.cardAzkar)?.setOnClickListener {
            animateBeadSlideAndOpen(it, directionUp = false) {
                startActivity(Intent(this, AzkarActivity::class.java))
            }
        }

        // Goal 4: Prayer Times
        val openPrayerAction = View.OnClickListener {
            animateBeadSlideAndOpen(it, directionUp = true) {
                startActivity(Intent(this, AthanActivity::class.java))
            }
        }
        findViewById<View>(R.id.cardPrayer)?.setOnClickListener(openPrayerAction)
        findViewById<View>(R.id.cardNextPrayerBead)?.setOnClickListener(openPrayerAction)

        // Goal 5: Tasbeeh
        findViewById<View>(R.id.cardTasbeeh)?.setOnClickListener {
            animateBeadSlideAndOpen(it, directionUp = false) {
                startActivity(Intent(this, TasbeehActivity::class.java))
            }
        }

        // Goal Fafirru
        findViewById<View>(R.id.cardFafirru)?.setOnClickListener {
            animateBeadSlideAndOpen(it, directionUp = true) {
                val intent = Intent(this, AzkarActivity::class.java)
                intent.putExtra("category", "دعاء المحزون")
                startActivity(intent)
            }
        }

        // Goal Salawat / Spiral Tasbeeh
        findViewById<View>(R.id.cardSalawat)?.setOnClickListener {
            animateBeadSlideAndOpen(it, directionUp = true) {
                startActivity(Intent(this, SpiralTasbeehActivity::class.java))
            }
        }

        // Goal Hadith (الأربعينات النبوية)
        findViewById<View>(R.id.cardHadithInteractive)?.setOnClickListener {
            animateBeadSlideAndOpen(it, directionUp = false) {
                startActivity(Intent(this, FortiesHadithActivity::class.java))
            }
        }

        // Small separator beads -> Istighfar
        val openIstighfarGoal = View.OnClickListener { beadView ->
            animateBeadSlideAndOpen(beadView, directionUp = true) {
                val intent = Intent(this, SpiralTasbeehActivity::class.java)
                intent.putExtra("mode", "istighfar")
                startActivity(intent)
            }
        }

        val smallBeads = listOfNotNull(
            findViewById<View>(R.id.topConnectedBead),
            findViewById<View>(R.id.topHeadBeadInner),
            findViewById<View>(R.id.smallBead1),
            findViewById<View>(R.id.smallBead2),
            findViewById<View>(R.id.smallBead3),
            findViewById<View>(R.id.smallBeadHadith),
            findViewById<View>(R.id.smallBead4),
            findViewById<View>(R.id.smallBeadNextPrayer),
            findViewById<View>(R.id.smallBead5),
            findViewById<View>(R.id.smallBead6),
            findViewById<View>(R.id.freeDanglingBead)
        )
        smallBeads.forEach { it.setOnClickListener(openIstighfarGoal) }
    }

    private fun updateSuhoorHomeCard(theme: ThemeColors) {
        val tvSubtitle = findViewById<TextView>(R.id.tvCardSuhoorSubtitle) ?: return
        val tvBadge = findViewById<TextView>(R.id.tvCardSuhoorBadge)
        try {
            val schedule = prayerRepo.getTodayPrayersSchedule()
            val suhoorItem = schedule.items.find { it.key.equals("SUHOOR", ignoreCase = true) }
            if (suhoorItem != null) {
                val minsBeforeFajr = (60 - suhoorItem.offsetMinutes).coerceIn(10, 180)
                val h = minsBeforeFajr / 60
                val m = minsBeforeFajr % 60
                val durationLabel = when {
                    h == 0 -> "$m دقيقة"
                    h == 1 && m == 0 -> "ساعة"
                    h == 1 -> "ساعة و $m د"
                    m == 0 -> "$h ساعات"
                    else -> "$h س و $m د"
                }
                if (suhoorItem.isSoundEnabled) {
                    tvBadge?.text = "مُفعّل ⏰"
                    tvBadge?.setTextColor(if (theme.isDark) Color.parseColor("#FFE082") else theme.txt)
                    tvSubtitle.text = "موعده ${suhoorItem.formattedTime} • قبل الفجر بـ $durationLabel"
                } else {
                    tvBadge?.text = "متوقف"
                    tvBadge?.setTextColor(if (theme.isDark) Color.parseColor("#CCCCCC") else Color.parseColor("#8B7355"))
                    tvSubtitle.text = "التوقيت ${suhoorItem.formattedTime} • اضغط للتفعيل والضبط"
                }
            }
        } catch (_: Exception) {
            tvSubtitle.text = "منبه خاص بصوت أعلى قبل الفجر بساعة"
        }
    }

    private fun startBackgroundTasks() {
        startDatabaseDownload()

        if (settingsRepo.isFirstTimeApp()) {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("مرحباً بك!")
                .setMessage("هذا التطبيق يساعدك على قراءة القرآن الكريم والمداومة على الأذكار بطريقة سهلة وميسرة.\n\nنرجو لك الفائدة والأجر العظيم.")
                .setPositiveButton("فهمت") { dialog, _ -> dialog.dismiss() }
                .setCancelable(false)
                .show()
            settingsRepo.setFirstTimeApp(false)
        }
    }

    private fun startDatabaseDownload() {
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            DatabaseHelper(this@HomeActivity).checkAndCopyDatabase()
            AzkarDatabaseHelper(this@HomeActivity)
        }
    }

    private fun startNextPrayerLiveUpdates() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    updateNextPrayerUI()
                    delay(1000)
                }
            }
        }
    }

    private fun updateNextPrayerUI() {
        val tvName = findViewById<TextView>(R.id.tvHomeNextPrayerName) ?: return
        val tvTime = findViewById<TextView>(R.id.tvHomeNextPrayerTime) ?: return
        val tvRemaining = findViewById<TextView>(R.id.tvHomeNextPrayerRemaining) ?: return

        try {
            val nextInfo = prayerRepo.getNextPrayerInfo()
            tvName.text = nextInfo.arabicName
            tvTime.text = nextInfo.formattedTime
            tvRemaining.text = nextInfo.countdownText
        } catch (e: Exception) {
            tvName.text = "مواقيت الصلاة"
            tvTime.text = "اضغط للمشاهدة"
            tvRemaining.text = ""
        }
    }

    private fun isCarOrLowRamScreen(): Boolean {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val cfg = resources.configuration
        val isWideLandscape = cfg.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE && cfg.screenWidthDp >= 600
        return QuranAdapter.isCarHeadUnit(this) || isWideLandscape || (am?.isLowRamDevice == true)
    }

    private fun setupFloatingAnimations() {
        // تعطيل الحركات اللانهائية الـ 16 على شاشات السيارة والأجهزة محدودة الذاكرة لجعل اللمس لحظياً وخفيفاً
        if (isCarOrLowRamScreen()) return
        val targets = listOf(
            Pair(findViewById<View>(R.id.unifiedGoalNextPrayer), 2500L),
            Pair(findViewById<View>(R.id.unifiedGoal2), 2600L),
            Pair(findViewById<View>(R.id.unifiedGoal3), 3100L),
            Pair(findViewById<View>(R.id.unifiedGoal4), 2400L),
            Pair(findViewById<View>(R.id.unifiedGoalHadith), 2750L),
            Pair(findViewById<View>(R.id.unifiedGoal5), 2900L),
            Pair(findViewById<View>(R.id.unifiedGoalFafirru), 2800L),
            Pair(findViewById<View>(R.id.unifiedGoal6), 2700L),
            Pair(findViewById<View>(R.id.unifiedGoal1), 2500L)
        )

        targets.forEachIndexed { index, (piece, duration) ->
            piece?.let {
                val floatDistance = if (index % 2 == 0) -12f else -18f
                val yAnim = ObjectAnimator.ofFloat(piece, "translationY", 0f, floatDistance).apply {
                    this.duration = duration
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.REVERSE
                    interpolator = AccelerateDecelerateInterpolator()
                    startDelay = index * 150L
                }
                yAnim.start()
                floatingAnimators.add(yAnim)
            }
        }

        // Top Header Panel floating shadow motion
        val panelTopHeader = findViewById<View>(R.id.panelTopHeader)
        val panelTopHeaderShadow = findViewById<View>(R.id.panelTopHeaderShadow)
        panelTopHeader?.let { panel ->
            val panelYAnim = ObjectAnimator.ofFloat(panel, "translationY", 0f, -8f).apply {
                duration = 3000L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
            }
            panelYAnim.start()
            floatingAnimators.add(panelYAnim)

            panelTopHeaderShadow?.let { shadow ->
                val shadowYAnim = ObjectAnimator.ofFloat(shadow, "translationY", 0f, -4f).apply {
                    duration = 3000L
                    repeatCount = ValueAnimator.INFINITE
                    repeatMode = ValueAnimator.REVERSE
                    interpolator = AccelerateDecelerateInterpolator()
                }
                shadowYAnim.start()
                floatingAnimators.add(shadowYAnim)
            }
        }

        // Dangling animations
        val topBead = findViewById<View>(R.id.topConnectedBead)
        topBead?.let {
            val topAnim = ObjectAnimator.ofFloat(it, "translationY", 0f, -8f).apply {
                duration = 2300L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
            }
            topAnim.start()
            floatingAnimators.add(topAnim)
        }

        val bottomDanglingContainer = findViewById<View>(R.id.bottomDanglingBeadContainer)
        bottomDanglingContainer?.let { container ->
            container.post {
                container.pivotX = container.width / 2f
                container.pivotY = 0f
            }
            val swayAnim = ObjectAnimator.ofFloat(container, "rotation", -12f, 12f).apply {
                duration = 3200L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
            }
            swayAnim.start()
            floatingAnimators.add(swayAnim)
        }

        // Ribbons animation
        val ribbonLeft = findViewById<View>(R.id.ribbonLeft)
        val ribbonRight = findViewById<View>(R.id.ribbonRight)
        val ribbonCenter = findViewById<View>(R.id.ribbonCenter)

        ribbonLeft?.let {
            val anim = ObjectAnimator.ofFloat(it, "rotation", -6f, 10f).apply {
                duration = 1700L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
            }
            anim.start()
            floatingAnimators.add(anim)
        }

        ribbonRight?.let {
            val anim = ObjectAnimator.ofFloat(it, "rotation", 8f, -8f).apply {
                duration = 1900L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
            }
            anim.start()
            floatingAnimators.add(anim)
        }

        ribbonCenter?.let {
            val anim = ObjectAnimator.ofFloat(it, "scaleY", 0.95f, 1.06f).apply {
                duration = 1400L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
            }
            anim.start()
            floatingAnimators.add(anim)
        }
    }

    override fun onStart() {
        super.onStart()
        floatingAnimators.forEach { anim ->
            if (anim.isPaused) anim.resume()
        }
    }

    override fun onStop() {
        super.onStop()
        floatingAnimators.forEach { anim ->
            if (anim.isRunning && !anim.isPaused) anim.pause()
        }
        // حفظ لقطة احتياطية صامتة لتقدم الأوراد بالخلفية لحمايتها من أي تحديث قادم
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            com.sabah.bikhushue.utils.UserProgressBackupManager.saveLocalSnapshot(this@HomeActivity)
        }
    }

    override fun onResume() {
        super.onResume()
        if (settingsRepo.getHomeStyle() == "cards") {
            applyCardsTheme()
        } else {
            applyInteractiveTheme()
        }
        AppUpdateHelper.checkForUpdate(this, isManual = false)
    }

    override fun onDestroy() {
        super.onDestroy()
        floatingAnimators.forEach { it.cancel() }
        floatingAnimators.clear()
    }

    private fun applyInteractiveTheme() {
        val theme = ThemeHelper.getThemeColors(this)
        ThemeHelper.applySystemWindowsColors(this)
        val bgColor = theme.bg

        val root: View = findViewById(R.id.expHomeRoot) ?: return
        root.setBackgroundColor(bgColor)

        val windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)
        windowInsetsController.isAppearanceLightStatusBars = !theme.isDark
        windowInsetsController.isAppearanceLightNavigationBars = !theme.isDark

        val cardBg = theme.cardBg
        val strokeColor = theme.stroke
        val txtColor = theme.txt

        // Header pill card
        val btnScrollToTopCard = findViewById<MaterialCardView>(R.id.btnScrollToTopCard)
        btnScrollToTopCard?.setCardBackgroundColor(cardBg)
        btnScrollToTopCard?.strokeColor = strokeColor

        findViewById<TextView>(R.id.tvHeaderTitle)?.setTextColor(txtColor)
        findViewById<ImageView>(R.id.ivHeaderArrow)?.setColorFilter(txtColor)

        // Switch button
        val btnSwitchToStandardHome = findViewById<MaterialCardView>(R.id.btnSwitchToStandardHome)
        btnSwitchToStandardHome?.setCardBackgroundColor(cardBg)
        btnSwitchToStandardHome?.strokeColor = strokeColor

        // Top Header Image Card & Shadow
        findViewById<MaterialCardView>(R.id.panelTopHeaderShadow)?.setCardBackgroundColor(theme.shadow)
        findViewById<MaterialCardView>(R.id.panelTopHeader)?.apply {
            setCardBackgroundColor(cardBg)
            this.strokeColor = strokeColor
        }

        // Main Outer Beaded Wire
        findViewById<BeadedFrameLayout>(R.id.mainBeadedFrameLayout)?.apply {
            setColors(wireColor = Color.parseColor("#D4AF37"), beadColor = strokeColor)
            background = null
        }

        // Bead Cards
        val beadCardIds = listOf(
            R.id.cardAg, R.id.cardMushaf, R.id.cardAzkar,
            R.id.cardPrayer, R.id.cardNextPrayerBead, R.id.cardTasbeeh, R.id.cardSalawat
        )
        beadCardIds.forEach { id ->
            findViewById<MaterialCardView>(id)?.apply {
                setCardBackgroundColor(cardBg)
                this.strokeColor = strokeColor
            }
        }

        val beadFrameIds = listOf(
            R.id.beadFrameGoal1, R.id.beadFrameGoal2, R.id.beadFrameGoal3,
            R.id.beadFrameGoal4, R.id.beadFrameGoalNextPrayer, R.id.beadFrameGoal5,
            R.id.beadFrameGoalFafirru, R.id.beadFrameGoal6
        )
        beadFrameIds.forEach { id ->
            findViewById<BeadedFrameLayout>(id)?.setColors(
                wireColor = Color.parseColor("#D4AF37"),
                beadColor = strokeColor
            )
        }

        // Separator Beads
        val beadDrawable = createThemedBeadDrawable(theme)
        findViewById<View>(R.id.topHeadBeadInner)?.background = beadDrawable
        findViewById<View>(R.id.freeDanglingBead)?.background = beadDrawable

        val smallBeadIds = listOf(
            R.id.smallBead1, R.id.smallBead2, R.id.smallBead3, R.id.smallBead4,
            R.id.smallBeadNextPrayer, R.id.smallBead5, R.id.smallBead6
        )
        smallBeadIds.forEach { id ->
            findViewById<View>(id)?.background = createThemedBeadDrawable(theme)
        }

        // Footer Card
        findViewById<MaterialCardView>(R.id.cardFooterGhg)?.apply {
            setCardBackgroundColor(cardBg)
            this.strokeColor = strokeColor
        }

        findViewById<MaterialCardView>(R.id.cardFooterScrollToTop)?.apply {
            setCardBackgroundColor(cardBg)
            this.strokeColor = strokeColor
        }

        findViewById<TextView>(R.id.tvFooterTitle)?.setTextColor(txtColor)
        val tvFooterSubtitle = findViewById<TextView>(R.id.tvFooterSubtitle)
        if (theme.isDark) {
            tvFooterSubtitle?.setTextColor(Color.parseColor("#B0BEC5"))
        } else {
            tvFooterSubtitle?.setTextColor(Color.parseColor("#8B7355"))
        }

        updateHadithLibraryHomeCard(theme)

        BottomBarHelper.setupBottomBar(this, onThemeChanged = { applyInteractiveTheme() })
    }

    /**
     * تحديث بطاقة مكتبة الأحاديث النبوية في الشاشة الرئيسية لعرض آخر كتاب قرأه المستخدم ونقطة توقفه
     * بشكل مدمج ومتناسق مع ارتفاع البطاقات المحيطة (سطر فرعي واحد + شريط تقدم رفيع).
     */
    private fun updateHadithLibraryHomeCard(theme: ThemeColors) {
        val hadithPrefs = getSharedPreferences(FortiesHadithActivity.PREFS_NAME, Context.MODE_PRIVATE)
        val lastBookId = hadithPrefs.getInt(FortiesHadithActivity.KEY_LAST_BOOK_ID, -1)
        val llResume = findViewById<View>(R.id.llCardHadithResume)
        val tvSubtitle = findViewById<TextView>(R.id.tvCardHadithSubtitle)
        val pbResume = findViewById<android.widget.ProgressBar>(R.id.pbCardHadithResume)
        val tvExpResume = findViewById<TextView>(R.id.tvExpHadithResume)

        if (lastBookId > 0) {
            val catalogBook = HadithBook.getCatalogBookById(lastBookId)
            val bookTitle = hadithPrefs.getString(FortiesHadithActivity.KEY_LAST_BOOK_TITLE, null)
                ?: catalogBook?.titleAr
                ?: "كتاب الحديث"
            val hadithNum = hadithPrefs.getInt(
                "book_${lastBookId}_hadith_num",
                hadithPrefs.getInt(FortiesHadithActivity.KEY_LAST_HADITH_NUMBER, 1)
            ).coerceAtLeast(1)
            val hadithIdx = hadithPrefs.getInt(
                "book_${lastBookId}_index",
                hadithPrefs.getInt(FortiesHadithActivity.KEY_LAST_HADITH_INDEX, 0)
            ).coerceAtLeast(0)
            val total = hadithPrefs.getInt(
                "book_${lastBookId}_total",
                catalogBook?.length ?: 42
            ).coerceAtLeast(1)
            val pct = (((hadithIdx + 1).toFloat() / total.toFloat()) * 100f).toInt().coerceIn(1, 100)

            tvSubtitle?.text = "🔖 متابعة: $bookTitle • الحديث ${HadithBookshelfAdapter.toArabicDigits(hadithNum)} (${HadithBookshelfAdapter.toArabicDigits(pct)}٪)"
            llResume?.visibility = View.VISIBLE
            pbResume?.progress = pct

            tvExpResume?.text = "🔖 ${bookTitle.take(10)} (${HadithBookshelfAdapter.toArabicDigits(hadithNum)})"
        } else {
            tvSubtitle?.text = "الصحيحان والسنن والأربعينيات مع حفظ التقدم"
            llResume?.visibility = View.GONE
            tvExpResume?.text = "١٧ كتاباً"
        }
    }

    private fun createThemedBeadDrawable(theme: ThemeColors): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (theme.isDark) {
                orientation = GradientDrawable.Orientation.TL_BR
                colors = intArrayOf(Color.parseColor("#1F4230"), Color.parseColor("#132A1F"), Color.parseColor("#0C1B14"))
            } else {
                orientation = GradientDrawable.Orientation.TL_BR
                colors = intArrayOf(Color.parseColor("#2E5B42"), Color.parseColor("#1B3B2B"), Color.parseColor("#122A1E"))
            }
            setStroke((2.5f * resources.displayMetrics.density).toInt(), Color.parseColor("#FFD700"))
        }
    }

    private fun toggleBottomBar() {
        val bottomBarLayout = findViewById<View>(R.id.bottomBarLayout) ?: return
        isBottomBarVisible = !isBottomBarVisible
        bottomBarLayout.animate()
            .translationY(if (isBottomBarVisible) 0f else bottomBarLayout.height.toFloat() + 100f)
            .setDuration(300).start()
    }

    private fun animateBeadSlideAndOpen(view: View, directionUp: Boolean, onEnd: () -> Unit) {
        performHapticClick()

        // استجابة فورية بدون تأخير 240ms على شاشات السيارات والشاشات الأفقية
        if (isCarOrLowRamScreen()) {
            onEnd()
            return
        }

        val shiftDistance = if (directionUp) -35f else 35f
        val animatedTarget = (view.parent as? View) ?: view

        view.animate().translationZ(16f).setDuration(130).start()

        animatedTarget.animate()
            .translationYBy(shiftDistance)
            .scaleX(1.08f)
            .scaleY(1.08f)
            .setDuration(130)
            .setInterpolator(OvershootInterpolator())
            .withEndAction {
                view.animate().translationZ(0f).setDuration(110).start()

                animatedTarget.animate()
                    .translationYBy(-shiftDistance)
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(110)
                    .withEndAction { onEnd() }
                    .start()
            }.start()
    }

    private fun performHapticClick() {
        com.sabah.bikhushue.utils.HapticUtils.vibrateTick(this)
    }
}
