package com.sabah.bikhushue

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.content.pm.PackageManager
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.card.MaterialCardView
import com.google.android.material.tabs.TabLayout
import com.sabah.bikhushue.data.repository.QuranRepository
import com.sabah.bikhushue.data.repository.SettingsRepository
import com.sabah.bikhushue.ui.quran.QuranUiState
import com.sabah.bikhushue.ui.quran.QuranViewModel
import com.sabah.bikhushue.utils.QuranAudioManager
import com.sabah.bikhushue.utils.QuranAudioPlayer
import com.sabah.bikhushue.utils.QuranAudioSheetHelper
import com.sabah.bikhushue.utils.QuranSpeechEngine
import com.sabah.bikhushue.utils.QuranTextMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val viewModel: QuranViewModel by viewModels()

    private lateinit var mainRootLayout: RelativeLayout
    private lateinit var quranRecyclerView: RecyclerView
    private lateinit var quranAdapter: QuranAdapter

    private lateinit var thinTopBar: View
    private lateinit var tvSuraRukoo: TextView
    private lateinit var tvSessionRukoo: TextView
    private lateinit var tvSessionTimer: TextView
    private lateinit var tvTotalRukoo: TextView

    private lateinit var quranInfoBar: View
    private lateinit var topBarJuzText: TextView
    private lateinit var topBarSuraText: TextView
    private lateinit var topBarPageText: TextView
    private lateinit var rukooProgressBar: ProgressBar

    private lateinit var tvScrollSpeedOverlay: TextView
    private lateinit var fixedBottomBar: MaterialCardView
    private lateinit var btnExitApp: ImageView
    private lateinit var btnAutoScrollToggle: ImageView
    private lateinit var tvRukooClock: TextView
    private lateinit var btnMainSearch: ImageView
    private lateinit var btnTopSettings: ImageView
    private var btnTopAudioLibrary: ImageView? = null
    private var btnReviewMode: ImageView? = null
    private var btnTopReviewMode: ImageView? = null

    private var isBottomBarVisible = true
    private var areBarsVisible = true
    private var hideBarsRunnable: Runnable? = null
    private var isRukooSettingsActive = false
    private lateinit var scaleGestureDetector: ScaleGestureDetector

    // Audio Playback (بدون قارئ افتراضي مفروض - يختار المستخدم بحرية من مكتبة القراء أوفلاين)
    private var audioPlayer: QuranAudioPlayer? = null
    private var currentAudioSura = -1
    private var currentAudioAya = -1
    private var currentAudioIsOffline = false
    private var lastAppliedThemeKey = ""
    private var lastAppliedRukooState: Boolean? = null
    private var lastScrollSyncMs = 0L
    private var bgDownloadPill: TextView? = null
    private var bgDownloadListener: ((com.sabah.bikhushue.utils.AudioDownloadProgress?) -> Unit)? = null

    private val quranSuraNames by lazy {
        val fromBlocks = Array(114) { i -> "سورة ${i + 1}" }
        viewModel.uiState.value.blocks.forEach { b ->
            if (b.suraNumber in 1..114 && b.suraName.isNotBlank()) {
                fromBlocks[b.suraNumber - 1] = b.suraName.removePrefix("سورة ").trim()
            }
        }
        fromBlocks
    }

    // Recitation & Speech Recognition Controls
    private var speechEngine: QuranSpeechEngine? = null
    private var recitationControlsRoot: MaterialCardView? = null
    private var tvRecitationModeBadge: TextView? = null
    private var tvRecitationVerseInfo: TextView? = null
    private var tvWordProgress: TextView? = null
    private var pbWordProgress: ProgressBar? = null
    private var tvLiveSpeech: TextView? = null
    private var btnPrevRecitationAyah: ImageView? = null
    private var btnRestartRecitationAyah: ImageView? = null
    private var btnToggleRecitation: com.google.android.material.button.MaterialButton? = null
    private var btnNextRecitationAyah: ImageView? = null
    private var btnStopRecitation: ImageView? = null

    private var activeRecitingVerse: VerseModel? = null
    private var activeRecitingWords: List<String> = emptyList()
    private var isRecitationMicPaused = false
    private var isTransitioningToNextAyah = false
    private var pendingRecitationMode: ReviewMode? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoScrollRunnable: Runnable? = null
    private var isAutoScrolling = false
    private var scrollSpeedDelay = 20L

    private val bottomBarLayout: View get() = if (::fixedBottomBar.isInitialized) fixedBottomBar else mainRootLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        stopService(Intent(this, AthanService::class.java))
        enableEdgeToEdge()
        ThemeHelper.applySystemWindowsColors(this)
        setContentView(R.layout.activity_main)

        setupViews()
        applyKeepScreenOnPreference()
        setupRecitationControls()
        setupRecitationEngine()
        setupAudioPlayer()
        setupGestures()
        setupListeners()
        observeViewModel()
        handleIncomingIntent(intent)
    }

    private fun setupViews() {
        mainRootLayout = findViewById(R.id.mainRootLayout)
        quranRecyclerView = findViewById(R.id.quranRecyclerView)

        thinTopBar = findViewById(R.id.thinTopBar)
        tvSuraRukoo = findViewById(R.id.tvSuraRukoo)
        tvSessionRukoo = findViewById(R.id.tvSessionRukoo)
        tvSessionTimer = findViewById(R.id.tvSessionTimer)
        tvTotalRukoo = findViewById(R.id.tvTotalRukoo)

        quranInfoBar = findViewById(R.id.quranInfoBar)
        topBarJuzText = findViewById(R.id.topBarJuzText)
        topBarSuraText = findViewById(R.id.topBarSuraText)
        topBarPageText = findViewById(R.id.topBarPageText)
        rukooProgressBar = findViewById(R.id.rukooProgressBar)

        tvScrollSpeedOverlay = findViewById(R.id.tvScrollSpeedOverlay)
        fixedBottomBar = findViewById(R.id.fixedBottomBar)
        btnExitApp = findViewById(R.id.btnExitApp)
        btnAutoScrollToggle = findViewById(R.id.btnAutoScrollToggle)
        tvRukooClock = findViewById(R.id.tvRukooClock)
        btnMainSearch = findViewById(R.id.btnMainSearch)
        btnTopSettings = findViewById(R.id.btnTopSettings)
        btnTopAudioLibrary = findViewById(R.id.btnTopAudioLibrary)
        btnReviewMode = findViewById(R.id.btnReviewMode)
        btnTopReviewMode = findViewById(R.id.btnTopReviewMode)

        // Apply system bars (status bar top inset + cutouts left/right) so top bar never overlaps with notification area
        ViewCompat.setOnApplyWindowInsetsListener(mainRootLayout) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val isLandscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            if (isLandscape) {
                v.setPadding(systemBars.left, 0, systemBars.right, 0)
            } else {
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
            }
            insets
        }

        ViewCompat.setOnApplyWindowInsetsListener(fixedBottomBar) { v, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val lp = v.layoutParams as? android.view.ViewGroup.MarginLayoutParams
            if (lp != null) {
                val isLandscape = v.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                val baseMargin = (16 * v.resources.displayMetrics.density).toInt()
                if (isLandscape) {
                    lp.bottomMargin = baseMargin
                } else {
                    lp.bottomMargin = baseMargin + navBars.bottom
                }
                v.layoutParams = lp
            }
            insets
        }

        // تكييف هوامش العرض وأحجام الأشرطة لأجهزة Android TV والشاشات العريضة وشاشات السيارات
        applyTvOrLargeScreenAdjustments()
        setupBackgroundDownloadPill()
    }

    /**
     * كبسولة خفيفة عائمة تعرض تقدم تنزيل القرآن أوفلاين في الخلفية بعد إغلاق نافذة القراء
     * بحيث يمكن للمستخدم متابعة القراءة أو القيادة بينما يكتمل التنزيل بسلاسة.
     */
    private fun setupBackgroundDownloadPill() {
        val density = resources.displayMetrics.density
        val pill = TextView(this).apply {
            visibility = View.GONE
            textSize = 12.5f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding((14 * density).toInt(), (7 * density).toInt(), (14 * density).toInt(), (7 * density).toInt())
            elevation = 18f * density
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 20f * density
                setColor(Color.parseColor("#E61B4332"))
                setStroke((1.2f * density).toInt(), Color.parseColor("#D4AF37"))
            }
            setOnClickListener { openAudioLibrarySheet() }
        }
        val lp = RelativeLayout.LayoutParams(
            RelativeLayout.LayoutParams.WRAP_CONTENT,
            RelativeLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            addRule(RelativeLayout.ALIGN_PARENT_TOP)
            addRule(RelativeLayout.CENTER_HORIZONTAL)
            topMargin = (76 * density).toInt()
        }
        mainRootLayout.addView(pill, lp)
        bgDownloadPill = pill

        val listener: (com.sabah.bikhushue.utils.AudioDownloadProgress?) -> Unit = { prog ->
            if (prog == null) {
                pill.visibility = View.GONE
            } else {
                val rName = QuranAudioManager.getReciterById(prog.reciterId)?.nameAr ?: "التلاوة"
                pill.text = "⬇️ جاري تنزيل $rName (${prog.percent}%) • اضغط للتفاصيل"
                pill.visibility = View.VISIBLE
            }
        }
        bgDownloadListener = listener
        QuranAudioManager.addProgressListener(listener)
        listener(QuranAudioManager.latestProgress)
    }

    /**
     * منع دخول الجهاز في وضع الاستعداد/السكون (إبقاء الشاشة مضاءة) أثناء قراءة القرآن
     * حسب تفضيل المستخدم في الإعدادات (مفعّل افتراضياً).
     */
    private fun applyKeepScreenOnPreference() {
        val keepOn = SettingsRepository.getInstance(this).isKeepScreenOnDuringReading()
        if (keepOn) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun applyTvOrLargeScreenAdjustments() {
        val isTv = QuranAdapter.isTelevisionDevice(this)
        val screenWidthDp = resources.configuration.screenWidthDp
        val isLandscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        if (isTv || (isLandscape && screenWidthDp >= 840)) {
            val density = resources.displayMetrics.density
            // هوامش أفقية مريحة لقراءة المصحف على التلفاز دون تمدد مفرط للسطور
            val sidePadPx = (screenWidthDp * 0.08f * density).toInt().coerceIn((24 * density).toInt(), (96 * density).toInt())
            quranRecyclerView.setPadding(
                sidePadPx,
                (38 * density).toInt(),
                sidePadPx,
                (20 * density).toInt()
            )
            // تكبير خط المؤقت والأشرطة قليلاً لوضوح ممتاز على شاشة التلفاز
            tvSessionTimer.textSize = 14f
            topBarSuraText.textSize = 12f
            topBarPageText.textSize = 11f
            topBarJuzText.textSize = 11f
            tvRukooClock.textSize = 12f
            findViewById<View>(R.id.cardRightSidebar)?.let { bar ->
                bar.layoutParams = bar.layoutParams.apply { width = (64 * density).toInt() }
            }
            if (isLandscape) {
                fixedBottomBar.layoutParams = fixedBottomBar.layoutParams.apply { width = (64 * density).toInt() }
            }
        }
    }

    /**
     * يحافظ على ظهور مؤقت الجلسة (tvSessionTimer) دائماً في أعلى المصحف
     * سواء كانت الركوعات مفعلة أم غير مفعلة، ويُظهر عدادات الركوعات فقط عند تفعيلها.
     */
    private fun applyPersistentTimerAndRukooBar(isRukooActive: Boolean) {
        val cardPill = findViewById<View>(R.id.cardTopRukooPill)

        thinTopBar.visibility = View.VISIBLE
        thinTopBar.translationY = 0f
        thinTopBar.alpha = 1f

        cardPill?.visibility = View.VISIBLE
        cardPill?.translationY = 0f
        cardPill?.alpha = 1f

        tvSessionTimer.visibility = View.VISIBLE

        val rukooVis = if (isRukooActive) View.VISIBLE else View.GONE
        tvSuraRukoo.visibility = rukooVis
        tvSessionRukoo.visibility = rukooVis
        tvTotalRukoo.visibility = rukooVis
        rukooProgressBar.visibility = rukooVis
        if (isRukooActive) {
            rukooProgressBar.translationY = 0f
            rukooProgressBar.alpha = 1f
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        mainHandler.removeCallbacksAndMessages("HIDE_BARS_TAG")

        applyPersistentTimerAndRukooBar(isRukooSettingsActive)

        // إعادة ضبط التحويلات الهندسية للشريطين لمنع اختفائهما أو انهيار العرض
        quranInfoBar.translationY = 0f
        quranInfoBar.alpha = 1f
        fixedBottomBar.translationY = 0f
        fixedBottomBar.alpha = 1f
        quranInfoBar.visibility = View.VISIBLE
        fixedBottomBar.visibility = View.VISIBLE
        areBarsVisible = true
    }

    private fun setupAudioPlayer() {
        audioPlayer = QuranAudioPlayer(
            context = this,
            onTrackPrepared = { sura, aya ->
                val sName = getSuraDisplayName(sura)
                val reciterName = QuranAudioManager.getSelectedReciter(this)?.nameAr ?: "القارئ"
                audioPlayer?.updateNowPlayingMetadata("$sName • آية $aya", reciterName)

                if (viewModel.uiState.value.reviewMode != ReviewMode.MEMORIZATION_TUTOR) {
                    setupMiniPlayerControls()
                    findViewById<View>(R.id.mini_player)?.visibility = View.VISIBLE
                    findViewById<TextView>(R.id.tvMiniPlayerTitle)?.text = "$sName • آية $aya"
                    val modeTag = if (currentAudioIsOffline) "أوفلاين ✓" else "بث مباشر ☁️"
                    findViewById<TextView>(R.id.tvMiniReciterStatus)?.text = "$reciterName • $modeTag"
                    findViewById<ImageView>(R.id.btnMiniPlayPause)?.setImageResource(android.R.drawable.ic_media_pause)
                    applyMiniPlayerTheme(ThemeHelper.getThemeColors(this))
                }
                if (::quranAdapter.isInitialized) {
                    quranAdapter.updateAudioHighlight(sura, aya)
                }
            },
            onTrackCompleted = { sura, aya ->
                if (viewModel.uiState.value.reviewMode == ReviewMode.MEMORIZATION_TUTOR) {
                    onTutorAudioFinished(sura, aya)
                } else {
                    currentAudioAya++
                    playNextVerse()
                }
            },
            onPlaybackStateChanged = { isPlaying ->
                viewModel.setAudioHighlight(currentAudioSura, currentAudioAya, isPlaying)
                findViewById<ImageView>(R.id.btnMiniPlayPause)?.setImageResource(
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                )
            },
            onError = { sura, _, _ ->
                if (viewModel.uiState.value.reviewMode == ReviewMode.MEMORIZATION_TUTOR) {
                    onTutorAudioFinished(currentAudioSura, currentAudioAya)
                } else {
                    stopAudio()
                    Toast.makeText(
                        this,
                        "تعذر تشغيل التلاوة — تأكد من الإنترنت أو نزّل ${getSuraDisplayName(sura)} للعمل أوفلاين 🎧",
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            onMediaNext = {
                if (currentAudioSura > 0) {
                    currentAudioAya++
                    playNextVerse()
                }
            },
            onMediaPrev = {
                if (currentAudioSura > 0 && currentAudioAya > 1) {
                    currentAudioAya--
                    playAyahAudio(currentAudioSura, currentAudioAya)
                }
            },
            onMediaStop = {
                stopAudio()
            }
        )
    }

    private fun getSuraDisplayName(sura: Int): String {
        val blockName = viewModel.uiState.value.blocks.firstOrNull { it.suraNumber == sura }?.suraName
        if (!blockName.isNullOrBlank()) {
            return if (blockName.startsWith("سورة")) blockName else "سورة $blockName"
        }
        return "سورة $sura"
    }

    private fun openAudioLibrarySheet(
        targetSura: Int? = null,
        promptChooseToPlay: Boolean = false,
        onChosen: ((com.sabah.bikhushue.utils.QuranReciter) -> Unit)? = null
    ) {
        val activeSura = targetSura ?: viewModel.uiState.value.currentBlock?.suraNumber ?: 1
        val suraLabel = getSuraDisplayName(activeSura)
        QuranAudioSheetHelper.show(
            context = this,
            currentSura = activeSura,
            currentSuraName = suraLabel,
            suraNames = quranSuraNames,
            promptChooseToPlay = promptChooseToPlay,
            onReciterSelected = { reciter ->
                if (onChosen != null) {
                    onChosen(reciter)
                } else if (audioPlayer?.isPlaying == true && currentAudioSura > 0 && currentAudioAya > 0) {
                    playAyahAudio(currentAudioSura, currentAudioAya)
                }
            }
        )
    }

    private fun setupGestures() {
        scaleGestureDetector = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            private var lastSpan = 0f
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                lastSpan = detector.currentSpan
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val span = detector.currentSpan
                val delta = span - lastSpan
                if (Math.abs(delta) > 20) {
                    val currentSize = viewModel.uiState.value.fontSize
                    val newSize = if (delta > 0) (currentSize + 1).coerceAtMost(36) else (currentSize - 1).coerceAtLeast(16)
                    if (newSize != currentSize) {
                        viewModel.setFontSize(newSize)
                        if (::quranAdapter.isInitialized) {
                            quranAdapter.notifyDataSetChanged()
                        }
                    }
                    lastSpan = span
                }
                return true
            }
        })
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // تمرير لمسات التكبير فقط عند وجود إصبعين لتجنب إبطاء اللمس الفردي على شاشات السيارة
        if (::scaleGestureDetector.isInitialized && (ev.pointerCount >= 2 || scaleGestureDetector.isInProgress)) {
            scaleGestureDetector.onTouchEvent(ev)
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun setupListeners() {
        btnExitApp.setOnClickListener { finish() }

        btnMainSearch.setOnClickListener {
            GlobalSearchHelper.show(this)
        }

        btnTopSettings.setOnClickListener {
            SettingsHelper.showSettingsDialog(this)
        }

        btnTopAudioLibrary?.setOnClickListener {
            openAudioLibrarySheet()
        }

        val openIndexAction = View.OnClickListener { showModernIndexDialog() }
        topBarPageText.setOnClickListener(openIndexAction)
        topBarSuraText.setOnClickListener(openIndexAction)
        topBarJuzText.setOnClickListener(openIndexAction)

        btnAutoScrollToggle.setOnClickListener {
            toggleAutoScroll()
        }

        findViewById<View>(R.id.btnSpeedDown)?.setOnClickListener {
            scrollSpeedDelay = (scrollSpeedDelay + 5L).coerceAtMost(100L)
            showScrollSpeedOverlay("السرعة: ${105L - scrollSpeedDelay}")
        }

        findViewById<View>(R.id.btnSpeedUp)?.setOnClickListener {
            scrollSpeedDelay = (scrollSpeedDelay - 5L).coerceAtLeast(5L)
            showScrollSpeedOverlay("السرعة: ${105L - scrollSpeedDelay}")
        }

        btnReviewMode?.setOnClickListener { showReviewModeDialog() }
        btnTopReviewMode?.setOnClickListener { showReviewModeDialog() }
    }

    private fun showScrollSpeedOverlay(text: String) {
        tvScrollSpeedOverlay.text = text
        tvScrollSpeedOverlay.visibility = View.VISIBLE
        mainHandler.removeCallbacksAndMessages("SPEED_OVERLAY_TAG")
        mainHandler.postAtTime({
            tvScrollSpeedOverlay.visibility = View.GONE
        }, "SPEED_OVERLAY_TAG", android.os.SystemClock.uptimeMillis() + 1200)
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderQuranUiState(state)
                }
            }
        }
    }

    private fun renderQuranUiState(state: QuranUiState) {
        if (state.isLoading) return

        if (!::quranAdapter.isInitialized && state.blocks.isNotEmpty()) {
            val prefs = AppPreferences.app(this)
            val bgHex = prefs.getString("bg_color", "#121212") ?: "#121212"
            val theme = ThemeHelper.getThemeColors(this)
            val txtHex = if (theme.isDark) "#FFFFFF" else (prefs.getString("txt_color", "#000000") ?: "#000000")

            quranAdapter = QuranAdapter(
                ArrayList(state.blocks),
                { toggleBottomBarVisibility() },
                { showVerseOptions(it) }
            )
            quranAdapter.currentBgColor = bgHex
            quranAdapter.currentTextColor = txtHex
            quranAdapter.quranFontSize = state.fontSize.toFloat()
            quranAdapter.currentSeparator = state.separatorType
            quranAdapter.showHizb = state.showHizb
            quranAdapter.showManzil = state.showManzil
            quranAdapter.reviewMode = state.reviewMode
            quranAdapter.onSelectRecitationVerse = { verse ->
                val curMode = viewModel.uiState.value.reviewMode
                if (curMode in listOf(ReviewMode.RECITATION_VISIBLE, ReviewMode.RECITATION_HIDDEN, ReviewMode.MEMORIZATION_TUTOR)) {
                    startRecitationForVerse(curMode, verse)
                }
            }

            quranRecyclerView.layoutManager = LinearLayoutManager(this)
            quranRecyclerView.setHasFixedSize(true)
            quranRecyclerView.setItemViewCacheSize(4)
            (quranRecyclerView.itemAnimator as? androidx.recyclerview.widget.SimpleItemAnimator)?.supportsChangeAnimations = false
            quranRecyclerView.adapter = quranAdapter

            quranRecyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        val layoutManager = rv.layoutManager as LinearLayoutManager
                        val (visiblePos, visibleVerse) = findCurrentVisibleVerse(rv, viewModel.uiState.value.blocks)
                        val pos = if (visiblePos != RecyclerView.NO_POSITION) visiblePos else layoutManager.findFirstVisibleItemPosition()
                        if (pos != RecyclerView.NO_POSITION && pos < viewModel.uiState.value.blocks.size) {
                            val firstView = layoutManager.findViewByPosition(pos)
                            val offset = firstView?.top ?: 0
                            viewModel.onScrolled(pos, offset, visibleVerse, saveToDisk = true)
                        }
                    }
                }

                override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                    val isPortrait = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
                    if (isPortrait && Math.abs(dy) > 10) {
                        if (dy > 12 && areBarsVisible) {
                            // التمرير لأسفل (متابعة القراءة) -> إخفاء الأشرطة فوراً لتفريغ الشاشة للمصحف
                            updateBarsVisibility(false, animated = true)
                        } else if (dy < -14 && !areBarsVisible) {
                            // التمرير العكسي لأعلى -> إظهار الأشرطة
                            updateBarsVisibility(true, animated = true)
                        }
                    }

                    // تقنين التحديث أثناء السحب (كل 180ms فقط بدون كتابة للقرص) لمنع ثقل اللمس على شاشات السيارة
                    val nowMs = android.os.SystemClock.uptimeMillis()
                    if (nowMs - lastScrollSyncMs < 180L) return
                    lastScrollSyncMs = nowMs

                    val layoutManager = rv.layoutManager as LinearLayoutManager
                    val pos = layoutManager.findFirstVisibleItemPosition()
                    if (pos != RecyclerView.NO_POSITION && pos < viewModel.uiState.value.blocks.size) {
                        val firstView = layoutManager.findViewByPosition(pos)
                        val offset = firstView?.top ?: 0
                        val visibleVerse = if (isRukooSettingsActive) {
                            findCurrentVisibleVerse(rv, viewModel.uiState.value.blocks).second
                        } else {
                            viewModel.uiState.value.blocks[pos].verses.firstOrNull()
                        }
                        viewModel.onScrolled(pos, offset, visibleVerse, saveToDisk = false)
                    }
                }
            })

            if (state.currentPosition < state.blocks.size) {
                (quranRecyclerView.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(state.currentPosition, state.currentOffset)
                quranRecyclerView.post {
                    val (visiblePos, visibleVerse) = findCurrentVisibleVerse(quranRecyclerView, viewModel.uiState.value.blocks)
                    val pos = if (visiblePos != RecyclerView.NO_POSITION) visiblePos else state.currentPosition
                    viewModel.onVerseOpenedOrJumped(pos, state.currentOffset, visibleVerse, isInitialOpen = true)
                }
            }
        } else if (::quranAdapter.isInitialized) {
            var needNotify = false
            if (quranAdapter.currentSeparator != state.separatorType) {
                quranAdapter.currentSeparator = state.separatorType
                needNotify = true
            }
            if (quranAdapter.showHizb != state.showHizb) {
                quranAdapter.showHizb = state.showHizb
                needNotify = true
            }
            if (quranAdapter.showManzil != state.showManzil) {
                quranAdapter.showManzil = state.showManzil
                needNotify = true
            }
            if (quranAdapter.reviewMode != state.reviewMode) {
                quranAdapter.reviewMode = state.reviewMode
                needNotify = true
            }
            if (quranAdapter.quranFontSize != state.fontSize.toFloat()) {
                quranAdapter.quranFontSize = state.fontSize.toFloat()
                needNotify = true
            }
            if (needNotify) {
                quranAdapter.notifyDataSetChanged()
            }
        }

        // Top info bar - تحديث شريط الركوع فقط عند تغير حالته (لا يعاد تطبيقه كل ثانية!)
        val isRukooActive = state.separatorType == SeparatorType.RUKOO_KHATMA_29 || state.separatorType == SeparatorType.RUKOO_KHATMA_30
        isRukooSettingsActive = isRukooActive
        if (lastAppliedRukooState != isRukooActive) {
            lastAppliedRukooState = isRukooActive
            applyPersistentTimerAndRukooBar(isRukooActive)
        }

        val block = state.currentBlock
        if (block != null) {
            val pageTxt = "ص ${block.pageNumber}"
            if (topBarPageText.text != pageTxt) topBarPageText.text = pageTxt
            val suraTxt = "${block.suraNumber} ${block.suraName}"
            if (topBarSuraText.text != suraTxt) topBarSuraText.text = suraTxt
            val juzTxt = "الجزء ${block.juzNumber}"
            if (topBarJuzText.text != juzTxt) topBarJuzText.text = juzTxt
            if (isRukooActive) {
                tvSuraRukoo.text = "ع سورة ${state.currentSuraRukoo}"
                tvTotalRukoo.text = "ع كلي ${state.currentTotalRukoo}"
                val maxRukoo = if (state.separatorType == SeparatorType.RUKOO_KHATMA_30) 558 else 540
                rukooProgressBar.max = maxRukoo
                rukooProgressBar.progress = state.currentTotalRukoo.coerceIn(0, maxRukoo)
            }
        }

        if (tvSessionTimer.text != state.sessionTimerText) {
            tvSessionTimer.text = state.sessionTimerText
        }
        if (isRukooActive) {
            tvSessionRukoo.text = "ع جلسة ${state.sessionRukooCount}"
        }

        // Update Bottom Clock (تحديث النص فقط عند تغير الدقيقة)
        val cal = Calendar.getInstance()
        val clockStr = String.format(Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        if (tvRukooClock.text != clockStr) {
            tvRukooClock.text = clockStr
        }

        // تطبيق ألوان الثيم فقط عند تغير الثيم أو حجم الخط (بدلاً من إعادة التلوين كل ثانية!)
        val prefs = AppPreferences.app(this)
        val bgHex = prefs.getString("bg_color", "#121212") ?: "#121212"
        val themeKey = "$bgHex|${state.fontSize}"
        if (lastAppliedThemeKey != themeKey) {
            lastAppliedThemeKey = themeKey
            applyThemeColors(ThemeHelper.getThemeColors(this))
        }
    }

    private fun applyThemeColors(theme: ThemeColors) {
        val prefs = AppPreferences.app(this)
        val bgHex = prefs.getString("bg_color", "#121212") ?: "#121212"
        val txtHex = if (theme.isDark) "#FFFFFF" else (prefs.getString("txt_color", "#000000") ?: "#000000")

        mainRootLayout.setBackgroundColor(theme.bg)
        quranInfoBar.setBackgroundColor(theme.bar)
        fixedBottomBar.setCardBackgroundColor(theme.bar)
        fixedBottomBar.strokeColor = theme.stroke
        findViewById<MaterialCardView>(R.id.cardRightSidebar)?.apply {
            setCardBackgroundColor(theme.bar)
            strokeColor = theme.stroke
        }
        findViewById<MaterialCardView>(R.id.cardTopRukooPill)?.apply {
            setCardBackgroundColor(theme.bar)
            strokeColor = theme.stroke
        }
        thinTopBar.setBackgroundColor(theme.bar)

        // الألوان الفاتحة لأزرار وأشرطة التحكم في الوضع الليلي / الداكن
        val iconLightColor = if (theme.isDark) Color.parseColor("#FEF3C7") else Color.parseColor("#3D2B1F")
        val textBrightColor = if (theme.isDark) Color.WHITE else Color.parseColor("#2E5B42")
        val clockColor = if (theme.isDark) Color.WHITE else Color.parseColor("#3D2B1F")

        topBarJuzText.setTextColor(textBrightColor)
        topBarSuraText.setTextColor(textBrightColor)
        topBarPageText.setTextColor(if (theme.isDark) Color.parseColor("#FEF3C7") else Color.parseColor("#8B7355"))
        tvRukooClock.setTextColor(clockColor)
        tvSessionTimer.setTextColor(clockColor)

        // تلوين أيقونات أزرار التحكم (الهوم، الضبط، الصوتيات، الحفظ، البحث، + و -)
        btnExitApp.setColorFilter(iconLightColor)
        btnTopSettings.setColorFilter(iconLightColor)
        btnTopAudioLibrary?.setColorFilter(iconLightColor)
        btnTopReviewMode?.setColorFilter(iconLightColor)
        btnMainSearch.setColorFilter(iconLightColor)
        applyMiniPlayerTheme(theme)

        val btnSpeedDown = findViewById<ImageView>(R.id.btnSpeedDown)
        val btnSpeedUp = findViewById<ImageView>(R.id.btnSpeedUp)
        btnSpeedDown?.setColorFilter(iconLightColor)
        btnSpeedUp?.setColorFilter(iconLightColor)
        if (theme.isDark) {
            btnSpeedDown?.alpha = 0.9f
            btnSpeedUp?.alpha = 0.9f
        } else {
            btnSpeedDown?.alpha = 0.6f
            btnSpeedUp?.alpha = 0.6f
        }

        // أرقام الركوعات
        tvSuraRukoo.setTextColor(if (theme.isDark) Color.parseColor("#00E676") else Color.parseColor("#00A86B"))
        tvSessionRukoo.setTextColor(if (theme.isDark) Color.parseColor("#00E676") else Color.parseColor("#00A86B"))
        tvTotalRukoo.setTextColor(if (theme.isDark) Color.parseColor("#FFD700") else Color.parseColor("#1B5E20"))

        if (::quranAdapter.isInitialized) {
            var changed = false
            if (quranAdapter.currentBgColor != bgHex) {
                quranAdapter.currentBgColor = bgHex
                changed = true
            }
            if (quranAdapter.currentTextColor != txtHex) {
                quranAdapter.currentTextColor = txtHex
                changed = true
            }
            val curSize = viewModel.uiState.value.fontSize.toFloat()
            if (quranAdapter.quranFontSize != curSize) {
                quranAdapter.quranFontSize = curSize
                changed = true
            }
            if (changed) {
                quranAdapter.notifyDataSetChanged()
            }
        }
    }

    private fun toggleBottomBarVisibility() {
        updateBarsVisibility(!areBarsVisible, animated = true)
    }

    private fun updateBarsVisibility(visible: Boolean, animated: Boolean = true) {
        areBarsVisible = visible
        mainHandler.removeCallbacksAndMessages("HIDE_BARS_TAG")

        val duration = if (animated) 220L else 0L
        val isLandscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

        // شريط المؤقت العلوي (مع الركوعات عند تفعيلها) ثابت ودائم الظهور دائماً
        applyPersistentTimerAndRukooBar(isRukooSettingsActive)

        if (visible) {
            quranInfoBar.visibility = View.VISIBLE
            if (animated) {
                quranInfoBar.animate().translationY(0f).alpha(1f).setDuration(duration).start()
                fixedBottomBar.animate().translationY(0f).alpha(1f).setDuration(duration).start()
            } else {
                quranInfoBar.translationY = 0f
                quranInfoBar.alpha = 1f
                fixedBottomBar.translationY = 0f
                fixedBottomBar.alpha = 1f
            }
            fixedBottomBar.visibility = View.VISIBLE

            // في الوضع العمودي: إذا لم يتفاعل المستخدم ولم تكن الركوعات مفعلة، تختفي الأشرطة تلقائياً لتفريغ مساحة القراءة
            if (!isLandscape && !isAutoScrolling && !isRukooSettingsActive) {
                hideBarsRunnable = Runnable {
                    val currentOrientation = resources.configuration.orientation
                    if (currentOrientation == android.content.res.Configuration.ORIENTATION_PORTRAIT) {
                        updateBarsVisibility(false, animated = true)
                    }
                }
                mainHandler.postAtTime(hideBarsRunnable!!, "HIDE_BARS_TAG", android.os.SystemClock.uptimeMillis() + 4200)
            }
        } else {
            val topH = quranInfoBar.height.takeIf { it > 0 } ?: 120
            val topOffset = -topH.toFloat()
            val bottomH = (fixedBottomBar.height.takeIf { it > 0 } ?: 150) + 120
            val bottomOffset = bottomH.toFloat()

            if (animated) {
                quranInfoBar.animate().translationY(topOffset).alpha(0f).setDuration(duration)
                    .withEndAction { quranInfoBar.visibility = View.GONE }.start()
                fixedBottomBar.animate().translationY(bottomOffset).alpha(0f).setDuration(duration)
                    .withEndAction { fixedBottomBar.visibility = View.GONE }.start()
            } else {
                quranInfoBar.translationY = topOffset
                quranInfoBar.alpha = 0f
                quranInfoBar.visibility = View.GONE

                fixedBottomBar.translationY = bottomOffset
                fixedBottomBar.alpha = 0f
                fixedBottomBar.visibility = View.GONE
            }
        }
    }

    private fun toggleAutoScroll() {
        isAutoScrolling = !isAutoScrolling
        viewModel.setAutoScrolling(isAutoScrolling)
        if (isAutoScrolling) {
            btnAutoScrollToggle.setImageResource(android.R.drawable.ic_media_pause)
            startAutoScrollLoop()
            Toast.makeText(this, "بدء التمرير التلقائي", Toast.LENGTH_SHORT).show()
        } else {
            btnAutoScrollToggle.setImageResource(android.R.drawable.ic_media_play)
            stopAutoScrollLoop()
            Toast.makeText(this, "إيقاف التمرير التلقائي", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startAutoScrollLoop() {
        stopAutoScrollLoop()
        autoScrollRunnable = object : Runnable {
            override fun run() {
                if (isAutoScrolling) {
                    quranRecyclerView.scrollBy(0, 2)
                    mainHandler.postDelayed(this, scrollSpeedDelay)
                }
            }
        }
        mainHandler.post(autoScrollRunnable!!)
    }

    private fun stopAutoScrollLoop() {
        autoScrollRunnable?.let { mainHandler.removeCallbacks(it) }
        autoScrollRunnable = null
    }

    private fun applyMiniPlayerTheme(theme: ThemeColors) {
        val accent = if (theme.isDark && androidx.core.graphics.ColorUtils.calculateLuminance(theme.stroke) < 0.22) {
            Color.parseColor("#E6D5A7")
        } else {
            theme.stroke
        }
        val iconColor = if (theme.isDark) Color.parseColor("#FEF3C7") else theme.txt
        val onAccent = if (androidx.core.graphics.ColorUtils.calculateLuminance(accent) > 0.45) {
            Color.parseColor("#1A1A1A")
        } else {
            Color.WHITE
        }
        findViewById<MaterialCardView>(R.id.mini_player)?.apply {
            setCardBackgroundColor(theme.cardBg)
            strokeColor = accent
        }
        findViewById<TextView>(R.id.tvMiniPlayerTitle)?.setTextColor(theme.txt)
        findViewById<TextView>(R.id.tvMiniReciterStatus)?.setTextColor(
            if (currentAudioIsOffline) {
                if (theme.isDark) Color.parseColor("#4ADE80") else Color.parseColor("#15803D")
            } else {
                androidx.core.graphics.ColorUtils.setAlphaComponent(theme.txt, 185)
            }
        )
        findViewById<ImageView>(R.id.btnMiniAudioLibrary)?.setColorFilter(accent)
        findViewById<ImageView>(R.id.btnMiniRewind)?.setColorFilter(iconColor)
        findViewById<ImageView>(R.id.btnMiniForward)?.setColorFilter(iconColor)
        findViewById<MaterialCardView>(R.id.cardMiniPlayPause)?.setCardBackgroundColor(accent)
        findViewById<ImageView>(R.id.btnMiniPlayPause)?.setColorFilter(onAccent)
    }

    // Audio Playback Helpers
    private fun playAyahAudio(sura: Int, aya: Int) {
        val selectedReciter = QuranAudioManager.getSelectedReciter(this)
        if (selectedReciter == null) {
            // لا يُفرض أي قارئ افتراضي — يُفتح منتقي القراء للمستخدم لاختيار صوته المفضل بحرية
            openAudioLibrarySheet(
                targetSura = sura,
                promptChooseToPlay = true
            ) {
                playAyahAudio(sura, aya)
            }
            return
        }

        currentAudioSura = sura
        currentAudioAya = aya

        val resolved = QuranAudioManager.resolveAudioSource(this, selectedReciter.id, sura, aya)
        if (resolved == null) {
            openAudioLibrarySheet(targetSura = sura, promptChooseToPlay = true) {
                playAyahAudio(sura, aya)
            }
            return
        }

        currentAudioIsOffline = resolved.second
        audioPlayer?.play(sura, aya, resolved.first)
    }

    private fun playNextVerse() {
        if (currentAudioSura == -1 || currentAudioAya == -1) return
        val suraCount = QuranAudioManager.getAyahCount(currentAudioSura)
        if (currentAudioAya <= suraCount) {
            playAyahAudio(currentAudioSura, currentAudioAya)
        } else if (currentAudioSura < 114) {
            currentAudioSura++
            currentAudioAya = 1
            playAyahAudio(currentAudioSura, currentAudioAya)
        } else {
            stopAudio()
        }
    }

    private fun stopAudio() {
        audioPlayer?.stop()
        findViewById<View>(R.id.mini_player)?.visibility = View.GONE
        if (::quranAdapter.isInitialized) {
            quranAdapter.updateAudioHighlight(-1, -1)
        }
    }

    private fun setupMiniPlayerControls() {
        findViewById<ImageView>(R.id.btnMiniAudioLibrary)?.setOnClickListener {
            openAudioLibrarySheet(targetSura = currentAudioSura.takeIf { it in 1..114 })
        }
        findViewById<ImageView>(R.id.btnMiniPlayPause)?.setOnClickListener {
            if (audioPlayer?.isPlaying == true) {
                audioPlayer?.pause()
                findViewById<ImageView>(R.id.btnMiniPlayPause)?.setImageResource(android.R.drawable.ic_media_play)
            } else {
                audioPlayer?.resume()
                findViewById<ImageView>(R.id.btnMiniPlayPause)?.setImageResource(android.R.drawable.ic_media_pause)
            }
        }
        findViewById<ImageView>(R.id.btnMiniStop)?.setOnClickListener { stopAudio() }
        findViewById<ImageView>(R.id.btnMiniRewind)?.setOnClickListener {
            if (currentAudioAya > 1) {
                currentAudioAya--
                playAyahAudio(currentAudioSura, currentAudioAya)
            }
        }
        findViewById<ImageView>(R.id.btnMiniForward)?.setOnClickListener {
            currentAudioAya++
            playNextVerse()
        }
    }

    private fun showVerseOptions(verse: VerseModel) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_verse_options, null)
        dialog.setContentView(view)

        view.findViewById<TextView>(R.id.tvVersePreviewTitle)?.text = "${verse.suraName} - آية ${verse.aya}"

        view.findViewById<View>(R.id.btnOptionTafsir)?.setOnClickListener {
            dialog.dismiss()
            showTafseerDialog(verse)
        }

        view.findViewById<View>(R.id.btnOptionAsbabNuzul)?.setOnClickListener {
            dialog.dismiss()
            showAsbabDialog(verse)
        }

        view.findViewById<View>(R.id.btnOptionAudioAyah)?.setOnClickListener {
            playAyahAudio(verse.sura, verse.aya)
            dialog.dismiss()
        }

        view.findViewById<View>(R.id.btnOptionAudioSurah)?.setOnClickListener {
            playAyahAudio(verse.sura, 1)
            dialog.dismiss()
        }

        view.findViewById<View>(R.id.btnOptionOfflineAudio)?.setOnClickListener {
            dialog.dismiss()
            openAudioLibrarySheet(targetSura = verse.sura)
        }

        view.findViewById<View>(R.id.btnOptionAssistant)?.setOnClickListener {
            dialog.dismiss()
            val intent = Intent(this, AssistantActivity::class.java).apply {
                putExtra("prompt", "اشرح لي الآية الكريمة: \"${verse.textTajweed}\" [${verse.suraName}: ${verse.aya}] وتفسيرها وأسباب نزولها باختصار.")
            }
            startActivity(intent)
        }

        view.findViewById<View>(R.id.btnOptionGoogle)?.setOnClickListener {
            dialog.dismiss()
            val query = "تفسير آية ${verse.textTajweed}"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query)))
            startActivity(intent)
        }

        dialog.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        dialog.show()
        view.findViewById<View>(R.id.btnOptionTafsir)?.requestFocus()
    }

    private fun showTafseerDialog(verse: VerseModel) {
        val tafsir = if (verse.tafsirAr.isNotEmpty()) verse.tafsirAr else "التفسير الميسر غير متوفر لهذه الآية حالياً."
        AlertDialog.Builder(this)
            .setTitle("تفسير ${verse.suraName} - آية ${verse.aya}")
            .setMessage(tafsir)
            .setPositiveButton("حسناً", null)
            .show()
    }

    private fun showAsbabDialog(verse: VerseModel) {
        val asbab = if (verse.asbabNuzul.isNotEmpty()) verse.asbabNuzul else "لم يرد سبب نزول خاص بهذه الآية الكريمة في هذا المصحف."
        AlertDialog.Builder(this)
            .setTitle("أسباب نزول ${verse.suraName} - آية ${verse.aya}")
            .setMessage(asbab)
            .setPositiveButton("حسناً", null)
            .show()
    }

    private fun showReviewModeDialog() {
        val options = arrayOf(
            "1- عرض النص كاملاً",
            "2- المس لإظهار كلمة",
            "3- المس لإظهار أول الآية",
            "4- قراءة النص مع التتبع والتلوين",
            "5- اقرأ لإظهار الآية",
            "6- المحفظ الآلي"
        )
        val currentIdx = when (viewModel.uiState.value.reviewMode) {
            ReviewMode.HIFZ -> 1
            ReviewMode.CONSOLIDATION -> 2
            ReviewMode.RECITATION_VISIBLE -> 3
            ReviewMode.RECITATION_HIDDEN -> 4
            ReviewMode.MEMORIZATION_TUTOR -> 5
            else -> 0
        }

        AlertDialog.Builder(this)
            .setTitle("وضع التسميع والمراجعة والتحفيظ")
            .setSingleChoiceItems(options, currentIdx) { d, which ->
                val newMode = when (which) {
                    1 -> ReviewMode.HIFZ
                    2 -> ReviewMode.CONSOLIDATION
                    3 -> ReviewMode.RECITATION_VISIBLE
                    4 -> ReviewMode.RECITATION_HIDDEN
                    5 -> ReviewMode.MEMORIZATION_TUTOR
                    else -> ReviewMode.NONE
                }
                d.dismiss()
                selectReviewMode(newMode)
            }
            .show()
    }

    private fun selectReviewMode(targetMode: ReviewMode) {
        if (targetMode in listOf(ReviewMode.RECITATION_VISIBLE, ReviewMode.RECITATION_HIDDEN, ReviewMode.MEMORIZATION_TUTOR)) {
            if (!PermissionHelper.isAudioPermissionGranted(this)) {
                pendingRecitationMode = targetMode
                PermissionHelper.requestAudioPermission(this, requestCode = 102) {
                    activateReviewMode(targetMode)
                }
            } else {
                activateReviewMode(targetMode)
            }
        } else {
            stopRecitationMode()
            activateReviewMode(targetMode)
        }
    }

    private fun activateReviewMode(mode: ReviewMode) {
        viewModel.setReviewMode(mode)
        if (::quranAdapter.isInitialized) {
            quranAdapter.reviewMode = mode
            quranAdapter.notifyDataSetChanged()
        }
        if (mode in listOf(ReviewMode.RECITATION_VISIBLE, ReviewMode.RECITATION_HIDDEN, ReviewMode.MEMORIZATION_TUTOR)) {
            val targetVerse = findFirstVisibleVerse()
            if (targetVerse != null) {
                startRecitationForVerse(mode, targetVerse)
            }
        } else {
            setRecitationModeUIVisibility(false)
        }
    }

    private fun setupRecitationEngine() {
        speechEngine = QuranSpeechEngine(
            context = this,
            onSpeechReady = {
                if (!isRecitationMicPaused) {
                    tvLiveSpeech?.text = "🎤 استمع لتلاوتك... (اقرأ الآية الآن)"
                }
            },
            onSpeechVolumeChanged = { _ -> },
            onSpeechRecognized = { spoken ->
                tvLiveSpeech?.text = "🗣️ \"$spoken\""
            },
            onWordsMatched = { matchedCount, totalWords, isCompleted ->
                if (::quranAdapter.isInitialized) {
                    quranAdapter.recitedWordsCount = matchedCount
                    quranAdapter.notifyDataSetChanged()
                }
                tvWordProgress?.text = "$matchedCount / $totalWords كلمات"
                pbWordProgress?.progress = if (totalWords > 0) (matchedCount * 100 / totalWords) else 0

                if (isCompleted && !isTransitioningToNextAyah) {
                    isTransitioningToNextAyah = true
                    activeRecitingVerse?.let { v ->
                        if (::quranAdapter.isInitialized) {
                            quranAdapter.completedRecitedVerses.add("${v.sura}:${v.aya}")
                            quranAdapter.notifyDataSetChanged()
                        }
                    }
                    speechEngine?.stop()
                    tvLiveSpeech?.text = "🎉 أحسنت! تلاوة ممتازة ومتقنة"
                    com.sabah.bikhushue.utils.HapticUtils.vibrateSoftConfirm(this)

                    mainHandler.postDelayed({
                        isTransitioningToNextAyah = false
                        val curMode = viewModel.uiState.value.reviewMode
                        if (curMode in listOf(ReviewMode.RECITATION_VISIBLE, ReviewMode.RECITATION_HIDDEN, ReviewMode.MEMORIZATION_TUTOR)) {
                            goToNextRecitationAyah()
                        }
                    }, 1200)
                }
            },
            onError = { err ->
                Log.d("MainActivity", "Speech error: $err")
            }
        )
    }

    private fun setupRecitationControls() {
        recitationControlsRoot = findViewById(R.id.recitationControlsRoot)
        tvRecitationModeBadge = findViewById(R.id.tvRecitationModeBadge)
        tvRecitationVerseInfo = findViewById(R.id.tvRecitationVerseInfo)
        tvWordProgress = findViewById(R.id.tvWordProgress)
        pbWordProgress = findViewById(R.id.pbWordProgress)
        tvLiveSpeech = findViewById(R.id.tvLiveSpeech)
        btnPrevRecitationAyah = findViewById(R.id.btnPrevRecitationAyah)
        btnRestartRecitationAyah = findViewById(R.id.btnRestartRecitationAyah)
        btnToggleRecitation = findViewById(R.id.btnToggleRecitation)
        btnNextRecitationAyah = findViewById(R.id.btnNextRecitationAyah)
        btnStopRecitation = findViewById(R.id.btnStopRecitation)

        btnPrevRecitationAyah?.setOnClickListener { goToPrevRecitationAyah() }
        btnNextRecitationAyah?.setOnClickListener { goToNextRecitationAyah() }
        btnRestartRecitationAyah?.setOnClickListener {
            activeRecitingVerse?.let { v ->
                startRecitationForVerse(viewModel.uiState.value.reviewMode, v)
            }
        }
        btnToggleRecitation?.setOnClickListener {
            val curMode = viewModel.uiState.value.reviewMode
            if (isRecitationMicPaused) {
                isRecitationMicPaused = false
                btnToggleRecitation?.text = "إيقاف مؤقت"
                btnToggleRecitation?.setIconResource(android.R.drawable.ic_media_pause)
                if (curMode == ReviewMode.MEMORIZATION_TUTOR && ::quranAdapter.isInitialized && quranAdapter.isRecitingTutorPlaying) {
                    audioPlayer?.resume()
                } else {
                    speechEngine?.resume()
                }
            } else {
                isRecitationMicPaused = true
                btnToggleRecitation?.text = "استئناف"
                btnToggleRecitation?.setIconResource(android.R.drawable.ic_media_play)
                if (curMode == ReviewMode.MEMORIZATION_TUTOR && ::quranAdapter.isInitialized && quranAdapter.isRecitingTutorPlaying) {
                    audioPlayer?.pause()
                } else {
                    speechEngine?.pause()
                }
            }
        }
        btnStopRecitation?.setOnClickListener {
            stopRecitationMode()
        }
    }

    private fun setRecitationModeUIVisibility(isRecitationActive: Boolean) {
        if (isRecitationActive) {
            // إخفاء الأشرطة السفلية والجانبية مع بقاء المؤقت وشريط اسم السورة في الأعلى
            applyPersistentTimerAndRukooBar(isRukooSettingsActive)
            fixedBottomBar.visibility = View.GONE
            findViewById<View>(R.id.cardRightSidebar)?.visibility = View.GONE
            findViewById<View>(R.id.mini_player)?.visibility = View.GONE

            // شريط اسم السورة والجزء والصفحة في الأعلى يظل ظاهراً وواضحاً
            quranInfoBar.visibility = View.VISIBLE

            // إظهار شريط أدوات التسميع
            recitationControlsRoot?.visibility = View.VISIBLE
        } else {
            // استعادة الوضع الطبيعي لجميع الأشرطة
            applyPersistentTimerAndRukooBar(isRukooSettingsActive)
            fixedBottomBar.visibility = View.VISIBLE
            findViewById<View>(R.id.cardRightSidebar)?.visibility = View.VISIBLE
            recitationControlsRoot?.visibility = View.GONE
        }
    }

    private fun scrollRecitationVerseToTopCenter(verse: VerseModel) {
        val allBlocks = viewModel.uiState.value.blocks
        val blockIdx = allBlocks.indexOfFirst { b -> b.verses.any { it.sura == verse.sura && it.aya == verse.aya } }
        if (blockIdx == -1) return

        val layoutManager = quranRecyclerView.layoutManager as? LinearLayoutManager ?: return

        // أولاً: التمرير للكتلة
        layoutManager.scrollToPositionWithOffset(blockIdx, 0)

        // ثانياً: تمرير دقيق لوضع الآية المستهدفة في أعلى وسط الشاشة تحت شريط السورة مباشرة
        quranRecyclerView.post {
            val blockVerseIndex = allBlocks[blockIdx].verses.indexOfFirst { it.sura == verse.sura && it.aya == verse.aya }
            val blockHolder = quranRecyclerView.findViewHolderForAdapterPosition(blockIdx) as? QuranAdapter.VerseViewHolder
            if (blockHolder != null && blockHolder.versesContainer != null) {
                val container = blockHolder.versesContainer
                if (blockVerseIndex in 0 until (container?.childCount ?: 0)) {
                    val targetVerseView = container?.getChildAt(blockVerseIndex)
                    if (targetVerseView != null) {
                        val verseTopOffset = targetVerseView.top
                        val topPaddingPx = (15 * resources.displayMetrics.density).toInt()
                        layoutManager.scrollToPositionWithOffset(blockIdx, -verseTopOffset + topPaddingPx)
                    }
                }
            }
        }
    }

    private fun startRecitationForVerse(mode: ReviewMode, verse: VerseModel) {
        activeRecitingVerse = verse
        activeRecitingWords = QuranTextMatcher.extractWords(verse.textTajweed, verse.sura, verse.aya)
        isRecitationMicPaused = false
        isTransitioningToNextAyah = false

        btnToggleRecitation?.text = "إيقاف مؤقت"
        btnToggleRecitation?.setIconResource(android.R.drawable.ic_media_pause)

        setRecitationModeUIVisibility(true)
        scrollRecitationVerseToTopCenter(verse)

        tvRecitationVerseInfo?.text = "${verse.suraName} - آية ${verse.aya}"
        tvWordProgress?.text = "0 / ${activeRecitingWords.size} كلمات"
        pbWordProgress?.progress = 0

        when (mode) {
            ReviewMode.RECITATION_VISIBLE -> {
                tvRecitationModeBadge?.text = "🎙️ التسميع المباشر"
                tvLiveSpeech?.text = "استمع إليك... اقرأ الآية الآن"
                if (::quranAdapter.isInitialized) {
                    quranAdapter.recitingSura = verse.sura
                    quranAdapter.recitingAya = verse.aya
                    quranAdapter.recitedWordsCount = 0
                    quranAdapter.isRecitingTutorPlaying = false
                    quranAdapter.notifyDataSetChanged()
                }
                speechEngine?.startListening(activeRecitingWords, 0)
            }
            ReviewMode.RECITATION_HIDDEN -> {
                tvRecitationModeBadge?.text = "👁️ التسميع بالغيب"
                tvLiveSpeech?.text = "استمع إليك... اقرأ الآية من حفظك"
                if (::quranAdapter.isInitialized) {
                    quranAdapter.recitingSura = verse.sura
                    quranAdapter.recitingAya = verse.aya
                    quranAdapter.recitedWordsCount = 0
                    quranAdapter.isRecitingTutorPlaying = false
                    quranAdapter.notifyDataSetChanged()
                }
                speechEngine?.startListening(activeRecitingWords, 0)
            }
            ReviewMode.MEMORIZATION_TUTOR -> {
                tvRecitationModeBadge?.text = "📖 التحفيظ: المحفظ الآلي"
                tvLiveSpeech?.text = "🔊 المحفظ الآلي يتلو الآية الكريمة..."
                if (::quranAdapter.isInitialized) {
                    quranAdapter.recitingSura = verse.sura
                    quranAdapter.recitingAya = verse.aya
                    quranAdapter.recitedWordsCount = 0
                    quranAdapter.isRecitingTutorPlaying = true
                    quranAdapter.notifyDataSetChanged()
                }
                speechEngine?.stop()
                playAyahAudio(verse.sura, verse.aya)
            }
            else -> {}
        }
    }

    private fun onTutorAudioFinished(sura: Int, aya: Int) {
        if (viewModel.uiState.value.reviewMode != ReviewMode.MEMORIZATION_TUTOR) return
        if (::quranAdapter.isInitialized) {
            quranAdapter.isRecitingTutorPlaying = false
            quranAdapter.recitedWordsCount = 0
            quranAdapter.notifyDataSetChanged()
        }
        tvLiveSpeech?.text = "🎤 دورك الآن... اقرأ الآية الكريمة من حفظك"
        speechEngine?.startListening(activeRecitingWords, 0)
    }

    private fun goToNextRecitationAyah() {
        val curVerse = activeRecitingVerse ?: return
        val curMode = viewModel.uiState.value.reviewMode
        val allBlocks = viewModel.uiState.value.blocks
        val allVerses = allBlocks.flatMap { it.verses }
        val curIdx = allVerses.indexOfFirst { it.sura == curVerse.sura && it.aya == curVerse.aya }
        if (curIdx != -1 && curIdx + 1 < allVerses.size) {
            val nextVerse = allVerses[curIdx + 1]
            startRecitationForVerse(curMode, nextVerse)
        }
    }

    private fun goToPrevRecitationAyah() {
        val curVerse = activeRecitingVerse ?: return
        val curMode = viewModel.uiState.value.reviewMode
        val allBlocks = viewModel.uiState.value.blocks
        val allVerses = allBlocks.flatMap { it.verses }
        val curIdx = allVerses.indexOfFirst { it.sura == curVerse.sura && it.aya == curVerse.aya }
        if (curIdx > 0) {
            val prevVerse = allVerses[curIdx - 1]
            startRecitationForVerse(curMode, prevVerse)
        }
    }

    private fun stopRecitationMode() {
        speechEngine?.stop()
        audioPlayer?.stop()
        setRecitationModeUIVisibility(false)
        activeRecitingVerse = null
        activeRecitingWords = emptyList()
        isTransitioningToNextAyah = false

        viewModel.setReviewMode(ReviewMode.NONE)
        if (::quranAdapter.isInitialized) {
            quranAdapter.reviewMode = ReviewMode.NONE
            quranAdapter.recitingSura = -1
            quranAdapter.recitingAya = -1
            quranAdapter.recitedWordsCount = 0
            quranAdapter.isRecitingTutorPlaying = false
            quranAdapter.completedRecitedVerses.clear()
            quranAdapter.notifyDataSetChanged()
        }
    }

    private fun findFirstVisibleVerse(): VerseModel? {
        val layoutManager = quranRecyclerView.layoutManager as? LinearLayoutManager ?: return null
        val pos = layoutManager.findFirstVisibleItemPosition().coerceAtLeast(0)
        val blocks = viewModel.uiState.value.blocks
        if (pos in blocks.indices) {
            return blocks[pos].verses.firstOrNull()
        }
        return blocks.firstOrNull()?.verses?.firstOrNull()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 102) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                pendingRecitationMode?.let { mode ->
                    activateReviewMode(mode)
                }
            } else {
                Toast.makeText(this, "يلزم إذن الميكروفون لاستخدام ميزة التسميع الصوتي", Toast.LENGTH_LONG).show()
                stopRecitationMode()
            }
            pendingRecitationMode = null
        }
    }

    private fun showModernIndexDialog() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.dialog_unified_index, null)
        dialog.setContentView(view)

        val tabLayout = view.findViewById<TabLayout>(R.id.indexTabLayout)
        val rvIndex = view.findViewById<RecyclerView>(R.id.indexRecyclerView)
        rvIndex.layoutManager = LinearLayoutManager(this)

        val suraNames = arrayOf(
            "الفاتحة","البقرة","آل عمران","النساء","المائدة","الأنعام","الأعراف","الأنفال","التوبة","يونس",
            "هود","يوسف","الرعد","إبراهيم","الحجر","النحل","الإسراء","الكهف","مريم","طه",
            "الأنبياء","الحج","المؤمنون","النور","الفرقان","الشعراء","النمل","القصص","العنكبوت","الروم",
            "لقمان","السجدة","الأحزاب","سبأ","فاطر","يس","الصافات","ص","الزمر","غافر",
            "فصلت","الشورى","الزخرف","الدخان","الجاثية","الأحقاف","محمد","الفتح","الحجرات","ق",
            "الذاريات","الطور","النجم","القمر","الرحمن","الواقعة","الحديد","المجادلة","الحشر","الممتحنة",
            "الصف","الجمعة","المنافقون","التغابن","الطلاق","التحريم","الملك","القلم","الحاقة","المعارج",
            "نوح","الجن","المزمل","المدثر","القيامة","الإنسان","المرسلات","النبأ","النازعات","عبس",
            "التكوير","الانفطار","المطففين","الانشقاق","البروج","الطارق","الأعلى","الغاشية","الفجر","البلد",
            "الشمس","الليل","الضحى","الشرح","التين","العلق","القدر","البينة","الزلزلة","العاديات",
            "القارعة","التكاثر","العصر","الهمزة","الفيل","قريش","الماعون","الكوثر","الكافرون","النصر",
            "المسد","الإخلاص","الفلق","الناس"
        )

        val blocks = viewModel.uiState.value.blocks

        val suraItems = suraNames.mapIndexed { idx, name ->
            val sNum = idx + 1
            val targetPos = blocks.indexOfFirst { it.suraNumber == sNum }
            val pageNum = if (targetPos != -1) blocks[targetPos].pageNumber else 1
            IndexItem(sNum, name, "صفحة $pageNum", targetPos.coerceAtLeast(0))
        }

        val juzItems = (1..30).map { juzNum ->
            val targetPos = blocks.indexOfFirst { it.juzNumber == juzNum }
            val pageNum = if (targetPos != -1) blocks[targetPos].pageNumber else 1
            IndexItem(juzNum, "الجزء $juzNum", "صفحة $pageNum", targetPos.coerceAtLeast(0))
        }

        val manzilSuraStarts = listOf(
            Triple(1, "المنزل الأول", "الفاتحة - النساء"),
            Triple(5, "المنزل الثاني", "المائدة - التوبة"),
            Triple(10, "المنزل الثالث", "يونس - النحل"),
            Triple(17, "المنزل الرابع", "الإسراء - الفرقان"),
            Triple(26, "المنزل الخامس", "الشعراء - يس"),
            Triple(37, "المنزل السادس", "الصافات - الحجرات"),
            Triple(50, "المنزل السابع", "ق - الناس")
        )

        val manzilItems = manzilSuraStarts.mapIndexed { idx, item ->
            val targetPos = blocks.indexOfFirst { it.suraNumber >= item.first }.coerceAtLeast(0)
            val pageNum = if (targetPos in blocks.indices) blocks[targetPos].pageNumber else 1
            IndexItem(idx + 1, item.second, "${item.third} (ص $pageNum)", targetPos)
        }

        fun updateList(items: List<IndexItem>) {
            rvIndex.adapter = IndexAdapter(items) { item ->
                if (item.targetPosition in blocks.indices) {
                    (quranRecyclerView.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(item.targetPosition, 0)
                    viewModel.onVerseOpenedOrJumped(item.targetPosition, 0, blocks[item.targetPosition].verses.firstOrNull(), isInitialOpen = false)
                }
                dialog.dismiss()
            }
        }

        updateList(suraItems)

        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                when (tab?.position) {
                    0 -> updateList(suraItems)
                    1 -> updateList(juzItems)
                    2 -> updateList(manzilItems)
                }
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        dialog.show()
    }

    private fun findCurrentVisibleVerse(rv: RecyclerView, blocks: List<VerseBlock>): Pair<Int, VerseModel?> {
        val layoutManager = rv.layoutManager as? LinearLayoutManager ?: return Pair(RecyclerView.NO_POSITION, null)
        val firstPos = layoutManager.findFirstVisibleItemPosition()
        if (firstPos == RecyclerView.NO_POSITION || firstPos !in blocks.indices) {
            return Pair(RecyclerView.NO_POSITION, null)
        }

        val rvLoc = IntArray(2)
        rv.getLocationInWindow(rvLoc)
        val topBarBottomInWindow = maxOf(
            if (thinTopBar.visibility == View.VISIBLE) {
                val loc = IntArray(2); thinTopBar.getLocationInWindow(loc); loc[1] + thinTopBar.height
            } else rvLoc[1],
            if (rukooProgressBar.visibility == View.VISIBLE) {
                val loc = IntArray(2); rukooProgressBar.getLocationInWindow(loc); loc[1] + rukooProgressBar.height
            } else rvLoc[1],
            if (quranInfoBar.visibility == View.VISIBLE && areBarsVisible) {
                val loc = IntArray(2); quranInfoBar.getLocationInWindow(loc); loc[1] + quranInfoBar.height
            } else rvLoc[1]
        )
        val probeYInWindow = topBarBottomInWindow + (10 * resources.displayMetrics.density).toInt()
        val probeYInRv = (probeYInWindow - rvLoc[1]).toFloat().coerceIn(0f, (rv.height - 1).coerceAtLeast(0).toFloat())

        val childView = rv.findChildViewUnder(rv.width / 2f, probeYInRv)
            ?: layoutManager.findViewByPosition(firstPos)
            ?: return Pair(firstPos, blocks[firstPos].verses.firstOrNull())

        val pos = rv.getChildAdapterPosition(childView).takeIf { it in blocks.indices } ?: firstPos
        val versesContainer = childView.findViewById<ViewGroup>(R.id.versesContainer)
        if (versesContainer != null && versesContainer.childCount > 0) {
            for (i in 0 until versesContainer.childCount) {
                val subView = versesContainer.getChildAt(i)
                val subLoc = IntArray(2)
                subView.getLocationInWindow(subLoc)
                val subTop = subLoc[1]
                val subBottom = subTop + subView.height

                @Suppress("UNCHECKED_CAST")
                val ranges = subView.tag as? List<Triple<Int, Int, VerseModel>>
                if (ranges != null && subView is TextView) {
                    val textLayout = subView.layout
                    if (textLayout != null && ranges.isNotEmpty()) {
                        val localY = (probeYInWindow - subTop - subView.totalPaddingTop)
                            .coerceIn(0, (textLayout.height - 1).coerceAtLeast(0))
                        val line = textLayout.getLineForVertical(localY)
                        val lineStartOffset = textLayout.getLineStart(line)
                        val matched = ranges.firstOrNull { lineStartOffset in it.first until it.second }
                            ?: ranges.lastOrNull { it.first <= lineStartOffset }
                            ?: ranges.first()
                        return Pair(pos, matched.third)
                    }
                } else if (subView.tag is VerseModel) {
                    if (probeYInWindow in subTop..subBottom || subTop >= probeYInWindow) {
                        return Pair(pos, subView.tag as VerseModel)
                    }
                }
            }
        }

        return Pair(pos, blocks[pos].verses.firstOrNull())
    }

    private fun scrollToPage(pageNumber: Int) {
        val blocks = viewModel.uiState.value.blocks
        val targetIdx = blocks.indexOfFirst { it.pageNumber >= pageNumber }
        if (targetIdx != -1) {
            (quranRecyclerView.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(targetIdx, 0)
            viewModel.onVerseOpenedOrJumped(targetIdx, 0, blocks[targetIdx].verses.firstOrNull(), isInitialOpen = false)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val targetSura = intent.getIntExtra("SCROLL_TO_SURA", -1)
        val targetAya = intent.getIntExtra("SCROLL_TO_AYA", -1)
        val openPage = intent.getIntExtra("EXTRA_OPEN_PAGE", -1)

        if (openPage > 0) {
            scrollToPage(openPage)
        } else if (targetSura > 0) {
            val blocks = viewModel.uiState.value.blocks
            val targetIdx = blocks.indexOfFirst { b -> b.verses.any { it.sura == targetSura && (targetAya == -1 || it.aya == targetAya) } }
            if (targetIdx != -1) {
                (quranRecyclerView.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(targetIdx, 0)
                val targetVerse = blocks[targetIdx].verses.firstOrNull { it.sura == targetSura && (targetAya == -1 || it.aya == targetAya) }
                    ?: blocks[targetIdx].verses.firstOrNull()
                viewModel.onVerseOpenedOrJumped(targetIdx, 0, targetVerse, isInitialOpen = false)
            }
            if (intent.getBooleanExtra("ACTION_AUDIO", false) && targetAya > 0) {
                playAyahAudio(targetSura, targetAya)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        applyKeepScreenOnPreference()
        lastAppliedThemeKey = ""
        val theme = ThemeHelper.getThemeColors(this)
        applyThemeColors(theme)
        viewModel.refreshSettings()

        val repo = com.sabah.bikhushue.data.repository.QuranRepository.getInstance(this)
        val savedMode = repo.getReviewMode()
        if (savedMode != viewModel.uiState.value.reviewMode) {
            selectReviewMode(savedMode)
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.saveCurrentPositionNow()
        mainHandler.removeCallbacksAndMessages("HIDE_BARS_TAG")
    }

    override fun onDestroy() {
        super.onDestroy()
        bgDownloadListener?.let { QuranAudioManager.removeProgressListener(it) }
        bgDownloadListener = null
        mainHandler.removeCallbacksAndMessages("HIDE_BARS_TAG")
        stopAutoScrollLoop()
        speechEngine?.destroy()
        speechEngine = null
        audioPlayer?.release()
        audioPlayer = null
    }
}
