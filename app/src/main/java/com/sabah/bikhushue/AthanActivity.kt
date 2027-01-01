package com.sabah.bikhushue

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.switchmaterial.SwitchMaterial
import com.sabah.bikhushue.data.repository.PrayerTimesRepository
import com.sabah.bikhushue.ui.athan.AthanUiState
import com.sabah.bikhushue.ui.athan.AthanViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.TimeZone

class AthanActivity : AppCompatActivity() {

    private val viewModel: AthanViewModel by viewModels()
    private var isBottomBarVisible = true
    private var isUpdatingSuhoorSwitch = false
    private var isUpdatingSuhoorSlider = false
    private var isUpdatingJafariAsrIshaSwitch = false

    private val PERMISSION_REQUEST_LOCATION = 100
    private val REQUEST_CODE_RINGTONE = 999
    private val REQUEST_CODE_SUHOOR_RINGTONE = 998

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_athan)

        setupWindowInsets()
        BottomBarHelper.setupBottomBar(this)
        setupScrollAndCollapse()
        setupCalculationMethodSpinner()
        setupActionButtons()
        setupPrayerRowListeners()
        observeViewModel()

        // طلب أذونات شاشة الأذان الكاملة فوق التطبيقات وعند القفل مرة واحدة إذا كان الأذان مفعلاً
        if (getSharedPreferences("app", Context.MODE_PRIVATE).getBoolean("athan_sound_enabled", true)) {
            PermissionHelper.requestFullScreenAndOverlayPermissions(this, forceShow = false)
        }

        // إذا فُتحت الشاشة من بطاقة "منبه السحور" في الواجهة الرئيسية -> فتح قسم السحور ضمن الضبط مباشرة
        if (intent.getBooleanExtra("open_suhoor_settings", false)) {
            window.decorView.post { openSuhoorSettingsInPanel() }
        }
    }

    private fun setupWindowInsets() {
        val athanRootView = findViewById<View>(R.id.athanRoot) ?: findViewById<View>(R.id.scrollView)
        athanRootView?.let { root ->
            ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
                val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, 0)
                insets
            }
        }
    }

    private fun setupScrollAndCollapse() {
        val scrollView = findViewById<ScrollView>(R.id.scrollView)
        scrollView?.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            val dy = scrollY - oldScrollY
            if (dy > 30 && isBottomBarVisible) toggleBottomBar()
            else if (dy < -30 && !isBottomBarVisible) toggleBottomBar()
        }

        findViewById<View>(R.id.layoutSettingsHeader)?.setOnClickListener {
            val body = findViewById<View>(R.id.layoutSettingsBody)
            val indicator = findViewById<TextView>(R.id.tvDropdownIndicator)
            if (body != null && indicator != null) {
                if (body.visibility == View.GONE) {
                    body.visibility = View.VISIBLE
                    indicator.text = "▲"
                } else {
                    body.visibility = View.GONE
                    indicator.text = "▼"
                }
            }
        }
    }

    private fun setupCalculationMethodSpinner() {
        val themeColors = ThemeHelper.getThemeColors(this)
        val spinnerCalcMethod: Spinner = findViewById(R.id.spinnerCalcMethod)
        spinnerCalcMethod.setPopupBackgroundDrawable(ColorDrawable(themeColors.dropdownBg))

        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, PrayerTimesRepository.CALCULATION_METHOD_NAMES) {

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent) as TextView
                val liveTheme = ThemeHelper.getThemeColors(this@AthanActivity)
                view.setTextColor(liveTheme.txt)
                view.setBackgroundColor(Color.TRANSPARENT)
                view.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_dropdown_chevron, 0)
                androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(
                    view, android.content.res.ColorStateList.valueOf(liveTheme.txt)
                )
                return view
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getDropDownView(position, convertView, parent) as TextView
                val liveTheme = ThemeHelper.getThemeColors(this@AthanActivity)
                view.setBackgroundColor(liveTheme.dropdownBg)
                view.setTextColor(liveTheme.txt)
                view.setPadding(24, 24, 24, 24)
                return view
            }
        }
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerCalcMethod.adapter = adapter

        spinnerCalcMethod.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position != viewModel.uiState.value.selectedCalcMethodIndex) {
                    viewModel.setCalculationMethod(position)
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun setupActionButtons() {
        findViewById<View>(R.id.btnTestAthan)?.setOnClickListener {
            PermissionHelper.requestNotificationPermission(this, forceShow = true, onGranted = {
                val testIntent = Intent(this, AthanService::class.java).apply {
                    putExtra("prayer_name", "TEST")
                }
                ContextCompat.startForegroundService(this, testIntent)
                Toast.makeText(this, "بدء تجربة الأذان...", Toast.LENGTH_SHORT).show()
            })
        }

        findViewById<MaterialButton>(R.id.btnAutoLocation)?.setOnClickListener {
            requestAutoLocation()
        }

        findViewById<MaterialButton>(R.id.btnManualLocation)?.setOnClickListener {
            showManualLocationDialog()
        }

        findViewById<SwitchMaterial>(R.id.switchSound)?.setOnCheckedChangeListener { _, isChecked ->
            viewModel.toggleGlobalSound(isChecked)
            if (isChecked) {
                PermissionHelper.requestNotificationPermission(this, forceShow = true, onGranted = {
                    PermissionHelper.requestExactAlarmPermission(this)
                    PermissionHelper.requestFullScreenAndOverlayPermissions(this)
                })
            }
        }

        findViewById<SwitchMaterial>(R.id.switchJafariShowAsrIsha)?.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingJafariAsrIshaSwitch) return@setOnCheckedChangeListener
            viewModel.setJafariShowAsrIsha(isChecked)
        }

        findViewById<MaterialButton>(R.id.btnChooseSound)?.setOnClickListener {
            showChooseSoundDialog()
        }

        // زر منبه السحور الخاص المنفصل (البطاقة تفتح قسم السحور ضمن الضبط، والمفتاح يفعّل/يوقف مباشرة)
        findViewById<View>(R.id.cardSuhoorAlarm)?.setOnClickListener {
            openSuhoorSettingsInPanel()
        }

        findViewById<SwitchMaterial>(R.id.switchSuhoorAlarm)?.setOnCheckedChangeListener { _, isChecked ->
            if (isUpdatingSuhoorSwitch) return@setOnCheckedChangeListener
            viewModel.togglePrayerSound("SUHOOR", isChecked)
            if (isChecked) {
                PermissionHelper.requestNotificationPermission(this, forceShow = true, onGranted = {
                    PermissionHelper.requestExactAlarmPermission(this)
                    PermissionHelper.requestFullScreenAndOverlayPermissions(this)
                })
                Toast.makeText(this, "تم تفعيل منبه السحور بصوت عالٍ 🌙", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "تم إيقاف منبه السحور", Toast.LENGTH_SHORT).show()
            }
        }

        setupSuhoorSettingsPanel()
    }

    private fun openSuhoorSettingsInPanel() {
        val body = findViewById<View>(R.id.layoutSettingsBody)
        val indicator = findViewById<TextView>(R.id.tvDropdownIndicator)
        if (body != null && body.visibility != View.VISIBLE) {
            body.visibility = View.VISIBLE
            indicator?.text = "▲"
        }
        val scrollView = findViewById<ScrollView>(R.id.scrollView)
        val panel = findViewById<View>(R.id.cardSuhoorSettingsPanel)
        if (scrollView != null && panel != null) {
            scrollView.post {
                val loc = IntArray(2)
                panel.getLocationOnScreen(loc)
                val svLoc = IntArray(2)
                scrollView.getLocationOnScreen(svLoc)
                val targetY = (scrollView.scrollY + loc[1] - svLoc[1] - 40).coerceAtLeast(0)
                scrollView.smoothScrollTo(0, targetY)
            }
        }
    }

    private fun formatSuhoorDurationAr(minsBeforeFajr: Int): String {
        val h = minsBeforeFajr / 60
        val m = minsBeforeFajr % 60
        return when {
            h == 0 -> "$m دقيقة"
            h == 1 && m == 0 -> "ساعة واحدة (افتراضي)"
            h == 1 -> "ساعة و $m دقيقة"
            h == 2 && m == 0 -> "ساعتين"
            h == 2 -> "ساعتين و $m دقيقة"
            m == 0 -> "$h ساعات"
            else -> "$h ساعات و $m دقيقة"
        }
    }

    private fun computeSuhoorPreviewTimeText(minsBeforeFajr: Int): String {
        val fajrItem = viewModel.uiState.value.schedule?.items?.find { it.key.equals("FAJR", ignoreCase = true) }
            ?: return "--:--"
        val suhoorMillis = fajrItem.adjustedTime.time - (minsBeforeFajr * 60L * 1000L)
        val fmt = java.text.SimpleDateFormat("hh:mm a", Locale.forLanguageTag("ar"))
        return fmt.format(java.util.Date(suhoorMillis))
    }

    private fun getCurrentSuhoorMinsBeforeFajr(): Int {
        val suhoorOffset = viewModel.uiState.value.schedule?.items
            ?.find { it.key.equals("SUHOOR", ignoreCase = true) }?.offsetMinutes ?: 0
        return (60 - suhoorOffset).coerceIn(10, 180)
    }

    private fun applySuhoorMinsBeforeFajr(minsBeforeFajr: Int) {
        val clamped = minsBeforeFajr.coerceIn(10, 180)
        // المعادلة: suhoorTime = fajr - 60 + offset  ==>  offset = 60 - clamped
        viewModel.setPrayerOffset("SUHOOR", 60 - clamped)
    }

    private fun setupSuhoorSettingsPanel() {
        val seekBar = findViewById<SeekBar>(R.id.seekBarSuhoorMinutes)
        seekBar?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser || isUpdatingSuhoorSlider) return
                val minsBeforeFajr = (10 + progress).coerceIn(10, 180)
                findViewById<TextView>(R.id.tvSuhoorLiveClockPreview)?.text =
                    computeSuhoorPreviewTimeText(minsBeforeFajr)
                findViewById<TextView>(R.id.tvSuhoorDurationSummary)?.text =
                    "قبل أذان الفجر بـ ${formatSuhoorDurationAr(minsBeforeFajr)}"
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}

            override fun onStopTrackingTouch(sb: SeekBar?) {
                val minsBeforeFajr = (10 + (sb?.progress ?: 50)).coerceIn(10, 180)
                com.sabah.bikhushue.utils.HapticUtils.vibrateTick(this@AthanActivity)
                applySuhoorMinsBeforeFajr(minsBeforeFajr)
            }
        })

        findViewById<View>(R.id.layoutSuhoorTimeDisplay)?.setOnClickListener {
            showThemedSuhoorWheelSheet()
        }
        findViewById<View>(R.id.btnSuhoorOpenWheel)?.setOnClickListener {
            showThemedSuhoorWheelSheet()
        }
        findViewById<View>(R.id.btnSuhoorMinusMin)?.setOnClickListener {
            com.sabah.bikhushue.utils.HapticUtils.vibrateTick(this)
            applySuhoorMinsBeforeFajr(getCurrentSuhoorMinsBeforeFajr() - 1)
        }
        findViewById<View>(R.id.btnSuhoorPlusMin)?.setOnClickListener {
            com.sabah.bikhushue.utils.HapticUtils.vibrateTick(this)
            applySuhoorMinsBeforeFajr(getCurrentSuhoorMinsBeforeFajr() + 1)
        }
        findViewById<View>(R.id.btnSuhoorResetHour)?.setOnClickListener {
            com.sabah.bikhushue.utils.HapticUtils.vibrateTick(this)
            applySuhoorMinsBeforeFajr(60)
            Toast.makeText(this, "تم ضبط منبه السحور قبل الفجر بساعة (الافتراضي)", Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btnSuhoorChooseTone)?.setOnClickListener {
            showThemedSuhoorSoundSheet()
        }
        findViewById<View>(R.id.btnSuhoorTestAlarm)?.setOnClickListener {
            PermissionHelper.requestNotificationPermission(this, forceShow = true, onGranted = {
                val serviceIntent = Intent(this, AthanService::class.java).apply {
                    putExtra("prayer_name", "TEST_SUHOOR")
                }
                ContextCompat.startForegroundService(this, serviceIntent)
            })
        }
        updateSuhoorSoundLabel()
    }

    private fun updateSuhoorSoundLabel() {
        val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)
        val title = prefs.getString("suhoor_alarm_title", "نغمة منبه الهاتف العالية (افتراضي)")
            ?: "نغمة منبه الهاتف العالية (افتراضي)"
        findViewById<TextView>(R.id.tvSuhoorSoundName)?.text = "نغمة السحور: $title"
    }

    private fun setupPrayerRowListeners() {
        val prayerConfigs = listOf(
            Triple("SUHOOR", Pair(R.id.btnIncSUNRISE, R.id.btnDecSUNRISE), R.id.btnToggleSoundSUNRISE),
            Triple("FAJR", Pair(R.id.btnIncFAJR, R.id.btnDecFAJR), R.id.btnToggleSoundFAJR),
            Triple("DHUHR", Pair(R.id.btnIncDHUHR, R.id.btnDecDHUHR), R.id.btnToggleSoundDHUHR),
            Triple("ASR", Pair(R.id.btnIncASR, R.id.btnDecASR), R.id.btnToggleSoundASR),
            Triple("MAGHRIB", Pair(R.id.btnIncMAGHRIB, R.id.btnDecMAGHRIB), R.id.btnToggleSoundMAGHRIB),
            Triple("ISHA", Pair(R.id.btnIncISHA, R.id.btnDecISHA), R.id.btnToggleSoundISHA)
        )

        prayerConfigs.forEach { (prayerKey, incDec, toggleSoundId) ->
            findViewById<View>(incDec.first)?.setOnClickListener {
                viewModel.adjustPrayerOffset(prayerKey, 1)
            }
            findViewById<View>(incDec.second)?.setOnClickListener {
                viewModel.adjustPrayerOffset(prayerKey, -1)
            }
            findViewById<View>(toggleSoundId)?.setOnClickListener {
                val currentSchedule = viewModel.uiState.value.schedule
                val item = currentSchedule?.items?.find { it.key.equals(prayerKey, ignoreCase = true) }
                val defaultEnabled = (prayerKey != "SUHOOR")
                val isCurrentlyEnabled = item?.isSoundEnabled ?: defaultEnabled

                if (prayerKey == "SUHOOR") {
                    openSuhoorSettingsInPanel()
                } else {
                    viewModel.togglePrayerSound(prayerKey, !isCurrentlyEnabled)
                }
            }
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderUiState(state)
                }
            }
        }
    }

    private fun renderUiState(state: AthanUiState) {
        findViewById<TextView>(R.id.tvCityName)?.text = state.cityName
        findViewById<TextView>(R.id.tvRegion)?.text = state.regionName
        findViewById<TextView>(R.id.tvCoordinates)?.text =
            String.format(Locale.US, "الإحداثيات: %.4f, %.4f", state.latitude, state.longitude)

        findViewById<TextView>(R.id.tvGregorianDate)?.text = state.gregorianDate
        findViewById<TextView>(R.id.tvHijriDate)?.text = state.hijriDate

        val switchSound = findViewById<SwitchMaterial>(R.id.switchSound)
        if (switchSound?.isChecked != state.isGlobalSoundEnabled) {
            switchSound?.isChecked = state.isGlobalSoundEnabled
        }
        findViewById<TextView>(R.id.tvSoundStatusText)?.text =
            if (state.isGlobalSoundEnabled) "صوت الأذان مفعل" else "صوت الأذان مكتوم"
        findViewById<TextView>(R.id.tvSoundStatusIcon)?.text =
            if (state.isGlobalSoundEnabled) "🔊" else "🔇"

        findViewById<TextView>(R.id.tvSelectedSoundPath)?.text =
            "الصوت المحدد: ${state.selectedRingtoneTitle}"

        val spinnerCalcMethod = findViewById<Spinner>(R.id.spinnerCalcMethod)
        val safeMethodIdx = state.selectedCalcMethodIndex.coerceIn(0, PrayerTimesRepository.CALCULATION_METHOD_NAMES.lastIndex)
        if (spinnerCalcMethod != null && spinnerCalcMethod.selectedItemPosition != safeMethodIdx) {
            spinnerCalcMethod.setSelection(safeMethodIdx)
        }

        // خيار القياس حسب المذهب الجعفري: إظهار مفتاح العصر والعشاء حصراً في المذهب الجعفري، وإخفاء صفي العصر والعشاء عند إيقافه
        val isJafari = PrayerTimesRepository.isJafariMethod(state.selectedCalcMethodIndex)
        findViewById<View>(R.id.cardJafariShowAsrIsha)?.visibility = if (isJafari) View.VISIBLE else View.GONE
        val switchJafari = findViewById<SwitchMaterial>(R.id.switchJafariShowAsrIsha)
        if (switchJafari != null && switchJafari.isChecked != state.jafariShowAsrIsha) {
            isUpdatingJafariAsrIshaSwitch = true
            switchJafari.isChecked = state.jafariShowAsrIsha
            isUpdatingJafariAsrIshaSwitch = false
        }
        val hideAsrIsha = isJafari && !state.jafariShowAsrIsha
        findViewById<View>(R.id.layoutAsr)?.visibility = if (hideAsrIsha) View.GONE else View.VISIBLE
        findViewById<View>(R.id.layoutIsha)?.visibility = if (hideAsrIsha) View.GONE else View.VISIBLE

        // Render Prayer Table & Next Prayer
        val schedule = state.schedule ?: return

        // تحديث حالة بطاقة منبه السحور المنفصلة وقسم الضبط الاحترافي
        val suhoorItem = schedule.items.find { it.key.equals("SUHOOR", ignoreCase = true) }
        if (suhoorItem != null) {
            val minsBeforeFajr = (60 - suhoorItem.offsetMinutes).coerceIn(10, 180)
            val durationLabel = formatSuhoorDurationAr(minsBeforeFajr)
            val switchSuhoor = findViewById<SwitchMaterial>(R.id.switchSuhoorAlarm)
            if (switchSuhoor != null && switchSuhoor.isChecked != suhoorItem.isSoundEnabled) {
                isUpdatingSuhoorSwitch = true
                switchSuhoor.isChecked = suhoorItem.isSoundEnabled
                isUpdatingSuhoorSwitch = false
            }
            findViewById<TextView>(R.id.tvSuhoorAlarmSubtitle)?.text = if (suhoorItem.isSoundEnabled) {
                "مُفعّل • قبل الفجر بـ $durationLabel (${suhoorItem.formattedTime}) • اضغط للضبط"
            } else {
                "متوقف • قبل الفجر بـ $durationLabel (${suhoorItem.formattedTime}) • اضغط للضبط"
            }

            findViewById<TextView>(R.id.tvSuhoorLiveClockPreview)?.text = suhoorItem.formattedTime
            findViewById<TextView>(R.id.tvSuhoorDurationSummary)?.text =
                "قبل أذان الفجر بـ $durationLabel (اضغط للعجلة ⏱)"

            val seekBar = findViewById<SeekBar>(R.id.seekBarSuhoorMinutes)
            val targetProgress = (minsBeforeFajr - 10).coerceIn(0, 170)
            if (seekBar != null && seekBar.progress != targetProgress) {
                isUpdatingSuhoorSlider = true
                seekBar.progress = targetProgress
                isUpdatingSuhoorSlider = false
            }
            updateSuhoorSoundLabel()
        }

        schedule.items.forEach { item ->
            val (tvTimeId, tvOffsetId, btnToggleSoundId) = when (item.key.uppercase()) {
                "SUHOOR" -> Triple(R.id.tvTimeSUNRISE, R.id.tvOffsetSUNRISE, R.id.btnToggleSoundSUNRISE)
                "FAJR" -> Triple(R.id.tvTimeFAJR, R.id.tvOffsetFAJR, R.id.btnToggleSoundFAJR)
                "DHUHR" -> Triple(R.id.tvTimeDHUHR, R.id.tvOffsetDHUHR, R.id.btnToggleSoundDHUHR)
                "ASR" -> Triple(R.id.tvTimeASR, R.id.tvOffsetASR, R.id.btnToggleSoundASR)
                "MAGHRIB" -> Triple(R.id.tvTimeMAGHRIB, R.id.tvOffsetMAGHRIB, R.id.btnToggleSoundMAGHRIB)
                "ISHA" -> Triple(R.id.tvTimeISHA, R.id.tvOffsetISHA, R.id.btnToggleSoundISHA)
                else -> Triple(null, null, null)
            }

            tvTimeId?.let { id -> findViewById<TextView>(id)?.text = item.formattedTime }
            tvOffsetId?.let { id ->
                findViewById<TextView>(id)?.text =
                    if (item.offsetMinutes > 0) "+${item.offsetMinutes}" else item.offsetMinutes.toString()
            }

            if (btnToggleSoundId != null) {
                val ivToggle = findViewById<ImageView>(btnToggleSoundId)
                if (ivToggle != null) {
                    val theme = ThemeHelper.getThemeColors(this)
                    val activeColor = if (theme.isDark) Color.parseColor("#81C784") else Color.parseColor("#1B4332")
                    val mutedColor = if (theme.isDark) Color.parseColor("#90A4AE") else Color.parseColor("#8B7355")

                    if (item.isSoundEnabled) {
                        ivToggle.setImageResource(R.drawable.ic_volume_up)
                        ivToggle.setColorFilter(activeColor)
                        ivToggle.alpha = 1.0f
                    } else {
                        ivToggle.setImageResource(R.drawable.ic_volume_off)
                        ivToggle.setColorFilter(mutedColor)
                        ivToggle.alpha = 0.55f
                    }
                }
            }
        }

        // Highlight current/next prayer
        highlightPrayerRows(schedule)

        // Countdown & Next Prayer UI
        val next = schedule.nextPrayer
        findViewById<TextView>(R.id.tvNextPrayerTitle)?.text =
            if (next.key == "SUHOOR") "الموعد القادم: السحور" else "الصلاة القادمة ${next.arabicName}"
        findViewById<TextView>(R.id.tvCountdown)?.text = next.countdownText
    }



    private fun highlightPrayerRows(schedule: PrayerTimesRepository.TodayPrayersSchedule) {
        val theme = ThemeHelper.getThemeColors(this)
        val r = Color.red(theme.txt)
        val g = Color.green(theme.txt)
        val b = Color.blue(theme.txt)

        val highlightColor = if (theme.isDark) {
            Color.argb(12, 255, 255, 255)
        } else {
            Color.argb(20, r, g, b)
        }

        val highlightDrawable = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 24f * resources.displayMetrics.density
            setColor(highlightColor)
            setStroke((1.5f * resources.displayMetrics.density).toInt(), theme.stroke)
        }

        val prayerLayouts = mapOf(
            "SUHOOR" to R.id.layoutSunrise,
            "FAJR" to R.id.layoutFajr,
            "DHUHR" to R.id.layoutDhuhr,
            "ASR" to R.id.layoutAsr,
            "MAGHRIB" to R.id.layoutMaghrib,
            "ISHA" to R.id.layoutIsha
        )

        prayerLayouts.forEach { (key, layoutId) ->
            val layout = findViewById<View>(layoutId)
            val isNext = schedule.items.find { it.key == key }?.isNext == true
            layout?.background = if (isNext) highlightDrawable else null
        }
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
        viewModel.loadData()
    }

    private fun applyTheme() {
        val theme = ThemeHelper.getThemeColors(this)
        ThemeHelper.applySystemWindowsColors(this)
        val bgColor = theme.bg
        val txtColor = theme.txt
        val barColor = theme.bar
        val cardBgColor = theme.cardBg

        // تلوين الحاوية الجذرية (التي تمتد خلف شريط الحالة العلوي) وشاشة التمرير لمنع ظهور شريط أبيض علوي
        findViewById<View>(R.id.athanRoot)?.setBackgroundColor(bgColor)
        val root: View = findViewById(R.id.scrollView) ?: return
        root.setBackgroundColor(bgColor)

        findViewById<MaterialCardView>(R.id.cardTimesTable)?.apply {
            setCardBackgroundColor(cardBgColor)
            strokeColor = theme.shadow
        }
        findViewById<MaterialCardView>(R.id.cardAudioToggle)?.apply {
            setCardBackgroundColor(cardBgColor)
            strokeColor = theme.shadow
        }
        findViewById<MaterialCardView>(R.id.cardSuhoorAlarm)?.apply {
            setCardBackgroundColor(cardBgColor)
            strokeColor = theme.shadow
        }
        findViewById<MaterialCardView>(R.id.cardGeneralSettings)?.apply {
            setCardBackgroundColor(cardBgColor)
            strokeColor = theme.shadow
        }
        findViewById<MaterialCardView>(R.id.cardNextPrayer)?.apply {
            setCardBackgroundColor(cardBgColor)
            strokeColor = theme.shadow
            strokeWidth = 3
        }

        findViewById<MaterialCardView>(R.id.shadowNextPrayer)?.setCardBackgroundColor(theme.shadow)
        findViewById<MaterialCardView>(R.id.shadowAudioToggle)?.setCardBackgroundColor(theme.shadow)
        findViewById<MaterialCardView>(R.id.shadowSuhoorAlarm)?.setCardBackgroundColor(theme.shadow)
        findViewById<MaterialCardView>(R.id.shadowGeneralSettings)?.setCardBackgroundColor(theme.shadow)
        findViewById<MaterialCardView>(R.id.shadowCalcMethod)?.setCardBackgroundColor(theme.shadow)

        findViewById<MaterialButton>(R.id.btnAutoLocation)?.apply {
            setTextColor(txtColor)
            strokeColor = android.content.res.ColorStateList.valueOf(txtColor)
        }
        findViewById<MaterialButton>(R.id.btnManualLocation)?.apply {
            setTextColor(txtColor)
            strokeColor = android.content.res.ColorStateList.valueOf(txtColor)
        }
        findViewById<MaterialButton>(R.id.btnChooseSound)?.apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(barColor)
            setTextColor(txtColor)
        }

        // تلوين قسم ضبط منبه السحور الاحترافي ضمن الضبط ليطابق الثيم المختار تماماً
        val panelTint = androidx.core.graphics.ColorUtils.blendARGB(cardBgColor, bgColor, 0.35f)
        val accentTint = if (theme.isDark && androidx.core.graphics.ColorUtils.calculateLuminance(theme.stroke) < 0.2) {
            Color.parseColor("#E6D5A7")
        } else {
            theme.stroke
        }
        // تلوين بطاقة اختيار طريقة حساب الصلاة وقائمتها المنسدلة لتطابق الثيم (خصوصاً الليلي والقمري والعنابي)
        findViewById<MaterialCardView>(R.id.cardCalcMethod)?.apply {
            setCardBackgroundColor(panelTint)
            strokeColor = accentTint
        }
        findViewById<MaterialCardView>(R.id.cardJafariShowAsrIsha)?.apply {
            setCardBackgroundColor(panelTint)
            strokeColor = accentTint
        }
        findViewById<Spinner>(R.id.spinnerCalcMethod)?.apply {
            setPopupBackgroundDrawable(ColorDrawable(theme.dropdownBg))
            (selectedView as? TextView)?.let { tv ->
                tv.setTextColor(txtColor)
                androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(
                    tv, android.content.res.ColorStateList.valueOf(txtColor)
                )
            }
        }

        findViewById<MaterialCardView>(R.id.cardSuhoorSettingsPanel)?.apply {
            setCardBackgroundColor(panelTint)
            strokeColor = accentTint
        }
        findViewById<View>(R.id.dividerSuhoorSection)?.setBackgroundColor(
            androidx.core.graphics.ColorUtils.setAlphaComponent(accentTint, 90)
        )
        findViewById<SeekBar>(R.id.seekBarSuhoorMinutes)?.apply {
            progressTintList = android.content.res.ColorStateList.valueOf(accentTint)
            thumbTintList = android.content.res.ColorStateList.valueOf(accentTint)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(
                androidx.core.graphics.ColorUtils.setAlphaComponent(txtColor, 65)
            )
        }
        listOf(
            R.id.btnSuhoorMinusMin,
            R.id.btnSuhoorOpenWheel,
            R.id.btnSuhoorResetHour,
            R.id.btnSuhoorPlusMin,
            R.id.btnSuhoorTestAlarm
        ).forEach { id ->
            findViewById<MaterialButton>(id)?.apply {
                setTextColor(txtColor)
                strokeColor = android.content.res.ColorStateList.valueOf(accentTint)
            }
        }
        findViewById<MaterialButton>(R.id.btnSuhoorChooseTone)?.apply {
            backgroundTintList = android.content.res.ColorStateList.valueOf(barColor)
            setTextColor(txtColor)
        }

        fun updateTextViews(view: View) {
            if (view is TextView) {
                view.setTextColor(txtColor)
            } else if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    updateTextViews(view.getChildAt(i))
                }
            }
        }
        updateTextViews(root)
    }

    private fun showChooseSoundDialog() {
        val isJafariMode = PrayerTimesRepository.isJafariMethod(viewModel.uiState.value.selectedCalcMethodIndex)
        val options = if (isJafariMode) {
            arrayOf(
                "🕌 الأذان الجعفري الافتراضي (أباذر الحلواجي)",
                "☁️ أصوات الأذان الجعفري من السحابة",
                "📁 اختر نغمة أو ملفاً صوتياً من الهاتف 🎵"
            )
        } else {
            arrayOf(
                "🕌 صوت الأذان الافتراضي (المدمج)",
                "☁️ تنزيل أصوات الأذان من السحابة",
                "📁 اختر نغمة أو ملفاً صوتياً من الهاتف 🎵"
            )
        }
        AlertDialog.Builder(this)
            .setTitle(if (isJafariMode) "صوت الأذان الجعفري" else "صوت الأذان")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        if (isJafariMode) {
                            val defaultJafari = com.sabah.bikhushue.utils.AthanCloudManager.getDefaultJafariAthan()
                            viewModel.setRingtone(
                                com.sabah.bikhushue.utils.AthanCloudManager.JAFARI_DEFAULT_URI,
                                "أذان أباذر الحلواجي (الجعفري الافتراضي)"
                            )
                            if (!com.sabah.bikhushue.utils.AthanCloudManager.isDownloaded(this, defaultJafari)) {
                                com.sabah.bikhushue.utils.AthanCloudManager.downloadSound(this, defaultJafari, {}, { _, _ -> })
                            }
                            Toast.makeText(this, "تم تعيين الأذان الجعفري الافتراضي (أباذر الحلواجي)", Toast.LENGTH_SHORT).show()
                        } else {
                            viewModel.setRingtone("default", "صوت الأذان الافتراضي (المدمج)")
                            Toast.makeText(this, "تم تعيين صوت الأذان الافتراضي المدمج", Toast.LENGTH_SHORT).show()
                        }
                    }
                    1 -> {
                        showCloudAthanDialog(isJafariMode = isJafariMode)
                    }
                    2 -> {
                        val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_RINGTONE or RingtoneManager.TYPE_ALARM)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "اختر صوت الأذان")
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            val currentUri = viewModel.uiState.value.selectedRingtoneUri
                            if (currentUri != "default" && currentUri != com.sabah.bikhushue.utils.AthanCloudManager.JAFARI_DEFAULT_URI) {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(currentUri))
                            }
                        }
                        @Suppress("DEPRECATION")
                        startActivityForResult(pickerIntent, REQUEST_CODE_RINGTONE)
                    }
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showCloudAthanDialog(isJafariMode: Boolean = false) {
        val cloudAthans = com.sabah.bikhushue.utils.AthanCloudManager.getCloudAthans(isJafariMode = isJafariMode)
        val currentUri = viewModel.uiState.value.selectedRingtoneUri
        val defaultJafariId = com.sabah.bikhushue.utils.AthanCloudManager.getDefaultJafariAthan().id
        val density = resources.displayMetrics.density

        val scrollView = ScrollView(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * density).toInt()
            setPadding(pad, (8 * density).toInt(), pad, pad)
        }
        scrollView.addView(container)

        var dialog: AlertDialog? = null

        fun refreshItems() {
            container.removeAllViews()

            val tvSub = TextView(this).apply {
                text = if (isJafariMode) {
                    "استمع وعاين أصوات الأذان الجعفري ثم نزّلها واعتمدها للعمل بدون إنترنت:"
                } else {
                    "استمع وعاين أصوات الأذان المرفوعة على السحابة ثم نزّلها واعتمدها كصوت رسمي للأذان:"
                }
                textSize = 13f
                setTextColor(Color.parseColor("#8B7355"))
                setPadding(0, 0, 0, (12 * density).toInt())
            }
            container.addView(tvSub)

            for (item in cloudAthans) {
                val isDownloaded = com.sabah.bikhushue.utils.AthanCloudManager.isDownloaded(this, item)
                val localFile = com.sabah.bikhushue.utils.AthanCloudManager.getLocalFile(this, item)
                val isCurrentActive = (
                    currentUri == localFile.toURI().toString() ||
                    currentUri == localFile.absolutePath ||
                    (isJafariMode && currentUri == com.sabah.bikhushue.utils.AthanCloudManager.JAFARI_DEFAULT_URI && item.id == defaultJafariId)
                )
                val isPlaying = com.sabah.bikhushue.utils.AthanCloudManager.isPlaying(item)

                val card = MaterialCardView(this).apply {
                    radius = 16 * density
                    cardElevation = 2 * density
                    strokeWidth = (1 * density).toInt()
                    strokeColor = if (isCurrentActive) Color.parseColor("#10B981") else Color.parseColor("#338B7355")
                    setCardBackgroundColor(if (isCurrentActive) Color.parseColor("#0D10B981") else Color.parseColor("#FDF8F0"))
                    val marginB = (10 * density).toInt()
                    val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        setMargins(0, 0, 0, marginB)
                    }
                    layoutParams = lp
                }

                val cardLayout = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    val cPad = (12 * density).toInt()
                    setPadding(cPad, cPad, cPad, cPad)
                }

                val rowHeader = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                }

                val tvTitle = TextView(this).apply {
                    text = item.title
                    textSize = 15f
                    setTextColor(Color.parseColor("#3D2B1F"))
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val tvBadge = TextView(this).apply {
                    textSize = 11f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    if (isCurrentActive) {
                        text = "✓ المعتمد حالياً"
                        setTextColor(Color.parseColor("#10B981"))
                    } else if (isDownloaded) {
                        text = "✓ مُنزّل"
                        setTextColor(Color.parseColor("#059669"))
                    } else {
                        text = "☁️ ${item.fileSizeFormatted}"
                        setTextColor(Color.parseColor("#8B7355"))
                    }
                }

                rowHeader.addView(tvTitle)
                rowHeader.addView(tvBadge)
                cardLayout.addView(rowHeader)

                val tvDesc = TextView(this).apply {
                    text = item.description
                    textSize = 12f
                    setTextColor(Color.parseColor("#6B5B4D"))
                    setPadding(0, (4 * density).toInt(), 0, (8 * density).toInt())
                }
                cardLayout.addView(tvDesc)

                val pbDownload = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (6 * density).toInt()).apply {
                        setMargins(0, 0, 0, (8 * density).toInt())
                    }
                    visibility = View.GONE
                    progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#10B981"))
                }
                cardLayout.addView(pbDownload)

                val rowActions = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                }

                val btnPreview = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    text = if (isPlaying) "⏹ إيقاف" else "▶ استماع"
                    textSize = 12f
                    setTextColor(if (isPlaying) Color.parseColor("#EF4444") else Color.parseColor("#8B7355"))
                    strokeColor = android.content.res.ColorStateList.valueOf(if (isPlaying) Color.parseColor("#EF4444") else Color.parseColor("#8B7355"))
                    cornerRadius = (18 * density).toInt()
                    layoutParams = LinearLayout.LayoutParams(0, (38 * density).toInt(), 1f).apply {
                        setMargins(0, 0, (6 * density).toInt(), 0)
                    }
                }

                val btnAction = MaterialButton(this).apply {
                    textSize = 12f
                    cornerRadius = (18 * density).toInt()
                    layoutParams = LinearLayout.LayoutParams(0, (38 * density).toInt(), 1f).apply {
                        setMargins((6 * density).toInt(), 0, 0, 0)
                    }

                    if (isCurrentActive) {
                        text = "مُفعّل"
                        isEnabled = false
                        backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#D1FAE5"))
                        setTextColor(Color.parseColor("#065F46"))
                    } else if (isDownloaded) {
                        text = "🌟 تعيين كأذان"
                        backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#10B981"))
                        setTextColor(Color.WHITE)
                    } else {
                        text = "⬇️ تنزيل وتعيين"
                        backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#D97706"))
                        setTextColor(Color.WHITE)
                    }
                }

                btnPreview.setOnClickListener {
                    if (com.sabah.bikhushue.utils.AthanCloudManager.isPlaying(item)) {
                        com.sabah.bikhushue.utils.AthanCloudManager.stopPreview()
                        refreshItems()
                    } else {
                        btnPreview.text = "جاري التشغيل..."
                        btnPreview.isEnabled = false
                        com.sabah.bikhushue.utils.AthanCloudManager.playPreview(
                            context = this@AthanActivity,
                            item = item,
                            onPrepared = {
                                btnPreview.isEnabled = true
                                refreshItems()
                            },
                            onCompletion = {
                                refreshItems()
                            }
                        )
                    }
                }

                btnAction.setOnClickListener {
                    if (isDownloaded) {
                        com.sabah.bikhushue.utils.AthanCloudManager.stopPreview()
                        viewModel.setRingtone(localFile.toURI().toString(), item.title)
                        Toast.makeText(this@AthanActivity, "تم تعيين ${item.title} كصوت للأذان بنجاح 🕌", Toast.LENGTH_SHORT).show()
                        dialog?.dismiss()
                    } else {
                        btnAction.isEnabled = false
                        btnAction.text = "جاري التنزيل..."
                        pbDownload.visibility = View.VISIBLE
                        pbDownload.progress = 0

                        com.sabah.bikhushue.utils.AthanCloudManager.downloadSound(
                            context = this@AthanActivity,
                            item = item,
                            onProgress = { pct ->
                                pbDownload.progress = pct
                                btnAction.text = "$pct%"
                            },
                            onComplete = { success, file ->
                                pbDownload.visibility = View.GONE
                                if (success && file != null) {
                                    com.sabah.bikhushue.utils.AthanCloudManager.stopPreview()
                                    viewModel.setRingtone(file.toURI().toString(), item.title)
                                    Toast.makeText(this@AthanActivity, "تم تنزيل وتعيين ${item.title} كصوت للأذان بنجاح 🕌", Toast.LENGTH_SHORT).show()
                                    dialog?.dismiss()
                                } else {
                                    btnAction.isEnabled = true
                                    btnAction.text = "⬇️ تنزيل وتعيين"
                                    Toast.makeText(this@AthanActivity, "فشل تنزيل صوت الأذان، يرجى المحاولة مجدداً", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }

                rowActions.addView(btnPreview)
                rowActions.addView(btnAction)
                cardLayout.addView(rowActions)

                card.addView(cardLayout)
                container.addView(card)
            }
        }

        refreshItems()

        dialog = AlertDialog.Builder(this)
            .setTitle(if (isJafariMode) "أصوات الأذان الجعفري ☁️" else "أصوات الأذان من السحابة ☁️")
            .setView(scrollView)
            .setPositiveButton("إغلاق", null)
            .setOnDismissListener {
                com.sabah.bikhushue.utils.AthanCloudManager.stopPreview()
            }
            .create()

        dialog.show()
    }

    private fun requestAutoLocation() {
        PermissionHelper.requestLocationPermission(
            this,
            requestCode = PERMISSION_REQUEST_LOCATION,
            forceShow = true,
            onGranted = {
                getLocationAndCalculate()
            }
        )
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val isGranted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        if (requestCode == PERMISSION_REQUEST_LOCATION) {
            if (isGranted) {
                PermissionHelper.setPermissionDenied(this, PermissionHelper.KEY_DENIED_LOCATION, false)
                getLocationAndCalculate()
            } else {
                PermissionHelper.setPermissionDenied(this, PermissionHelper.KEY_DENIED_LOCATION, true)
                Toast.makeText(this, "تم إلغاء تحديد الموقع، يمكنك اختيار مدينتك يدوياً من القائمة", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun getLocationAndCalculate() {
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return
        }

        Toast.makeText(this, "جاري تحديد الموقع تلقائياً...", Toast.LENGTH_SHORT).show()

        val isGpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
        val isNetworkEnabled = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

        if (!isGpsEnabled && !isNetworkEnabled) {
            Toast.makeText(this, "الرجاء تفعيل خدمة تحديد الموقع (GPS)", Toast.LENGTH_LONG).show()
            startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            return
        }

        var loc: Location? = null
        if (isNetworkEnabled) {
            loc = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }
        if (loc == null && isGpsEnabled) {
            loc = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        }

        if (loc != null) {
            onNewLocationFetched(loc)
        } else {
            val provider = if (isNetworkEnabled) LocationManager.NETWORK_PROVIDER else LocationManager.GPS_PROVIDER
            try {
                @Suppress("DEPRECATION")
                locationManager.requestSingleUpdate(provider, object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        onNewLocationFetched(location)
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }, null)
            } catch (e: Exception) {
                Toast.makeText(this, "عذراً، تعذر جلب الموقع الحالي تلقائياً", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun onNewLocationFetched(loc: Location) {
        val lat = loc.latitude
        val lng = loc.longitude
        viewModel.updateLocation(lat, lng, "جاري البحث...", "جاري البحث...")
        fetchCityNameFromCoords(lat, lng)
        Toast.makeText(this, "تم تحديث الموقع بنجاح", Toast.LENGTH_SHORT).show()
    }

    private fun fetchCityNameFromCoords(lat: Double, lng: Double) {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val geocoder = Geocoder(this@AthanActivity, Locale.forLanguageTag("ar"))
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(lat, lng, 1)
                if (!addresses.isNullOrEmpty()) {
                    val address = addresses[0]
                    val cityName = address.locality ?: address.subAdminArea ?: address.adminArea ?: "موقع مخصص"
                    val country = address.countryName ?: ""
                    val adminArea = address.adminArea ?: ""
                    val regionName = if (country.isNotEmpty() && adminArea.isNotEmpty()) {
                        "$adminArea, $country"
                    } else if (country.isNotEmpty()) {
                        country
                    } else {
                        TimeZone.getDefault().id
                    }

                    withContext(Dispatchers.Main) {
                        viewModel.updateLocation(lat, lng, cityName, regionName)
                    }
                }
            } catch (e: Exception) {
                Log.e("AthanActivity", "Geocoder error: ${e.message}")
            }
        }
    }

    private fun showManualLocationDialog() {
        val cities = listOf(
            Triple("مكة المكرمة", 21.4225, 39.8262),
            Triple("المدينة المنورة", 24.4672, 39.6111),
            Triple("الرياض", 24.7136, 46.6753),
            Triple("جدة", 21.5433, 39.1728),
            Triple("الدمام", 26.4207, 50.0888),
            Triple("القصيم (بريدة)", 26.3260, 43.9750),
            Triple("أبها", 18.2164, 42.5053),
            Triple("تبوك", 28.3835, 36.5662),
            Triple("القاهرة", 30.0444, 31.2357),
            Triple("الإسكندرية", 31.2001, 29.9187),
            Triple("دبي", 25.2048, 55.2708),
            Triple("أبوظبي", 24.4539, 54.3773),
            Triple("القدس الشريف", 31.7683, 35.2137),
            Triple("عمان", 31.9454, 35.9284),
            Triple("الكويت", 29.3759, 47.9774),
            Triple("الدوحة", 25.2854, 51.5310),
            Triple("المنامة", 26.2285, 50.5860),
            Triple("مسقط", 23.5859, 58.4059),
            Triple("بغداد", 33.3152, 44.3661),
            Triple("البصرة", 30.5081, 47.7835),
            Triple("الموصل", 36.3400, 43.1300),
            Triple("دمشق", 33.5138, 36.2765),
            Triple("حلب", 36.2021, 37.1343),
            Triple("بيروت", 33.8938, 35.5018),
            Triple("صنعاء", 15.3694, 44.1910),
            Triple("عدن", 12.7855, 45.0187),
            Triple("طرابلس", 32.8872, 13.1913),
            Triple("بنغازي", 32.1167, 20.0667),
            Triple("تونس", 36.8065, 10.1815),
            Triple("صفاقس", 34.7406, 10.7603),
            Triple("الجزائر", 36.7538, 3.0588),
            Triple("وهران", 35.6987, -0.6349),
            Triple("الرباط", 34.0209, -6.8416),
            Triple("الدار البيضاء", 33.5731, -7.5898),
            Triple("فاس", 34.0331, -5.0003),
            Triple("مراكش", 31.6295, -7.9811),
            Triple("الخرطوم", 15.5007, 32.5599),
            Triple("مقديشو", 2.0469, 45.3182),
            Triple("جيبوتي", 11.5721, 43.1456),
            Triple("نواكشوط", 18.0735, -15.9582),
            Triple("إسطنبول", 41.0082, 28.9784),
            Triple("أنقرة", 39.9334, 32.8597),
            Triple("إدخال إحداثيات مخصصة (Custom)...", 0.0, 0.0)
        )

        val cityNames = cities.map { it.first }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("اختر المدينة أو حدد موقعك")
            .setItems(cityNames) { _, which ->
                val selected = cities[which]
                if (which == cities.size - 1) {
                    showCustomCoordinatesDialog()
                } else {
                    viewModel.updateLocation(selected.second, selected.third, selected.first, selected.first)
                    Toast.makeText(this, "تم ضبط الموقع على مدينة: ${selected.first}", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showCustomCoordinatesDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val density = resources.displayMetrics.density
            val paddingDp = (16 * density).toInt()
            setPadding(paddingDp, paddingDp, paddingDp, paddingDp)
        }

        val etLat = EditText(this).apply {
            hint = "خط العرض (Latitude) مثل: 24.7136"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
            setText(viewModel.uiState.value.latitude.toString())
        }

        val etLng = EditText(this).apply {
            hint = "خط الطول (Longitude) مثل: 46.6753"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
            setText(viewModel.uiState.value.longitude.toString())
        }

        layout.addView(etLat)
        layout.addView(etLng)

        AlertDialog.Builder(this)
            .setTitle("إدخال الإحداثيات يدوياً")
            .setView(layout)
            .setPositiveButton("حفظ") { _, _ ->
                val latStr = etLat.text.toString().trim()
                val lngStr = etLng.text.toString().trim()
                val newLat = latStr.toDoubleOrNull()
                val newLng = lngStr.toDoubleOrNull()
                if (newLat != null && newLng != null) {
                    viewModel.updateLocation(newLat, newLng, "موقع مخصص", "موقع مخصص")
                    fetchCityNameFromCoords(newLat, newLng)
                    Toast.makeText(this, "تم حفظ الإحداثيات يدوياً", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "إحداثيات غير صالحة", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    /**
     * نافذة ضبط احترافية بعجلات الساعات والدقائق (NumberPicker) متوافقة تماماً مع ثيم التطبيق المختار
     */
    private fun showThemedSuhoorWheelSheet() {
        val theme = ThemeHelper.getThemeColors(this)
        val density = resources.displayMetrics.density
        val accent = if (theme.isDark && androidx.core.graphics.ColorUtils.calculateLuminance(theme.stroke) < 0.2) {
            Color.parseColor("#E6D5A7")
        } else {
            theme.stroke
        }
        val btnTextOnAccent = if (androidx.core.graphics.ColorUtils.calculateLuminance(accent) > 0.45) {
            Color.parseColor("#1A1A1A")
        } else {
            Color.WHITE
        }

        val currentMins = getCurrentSuhoorMinsBeforeFajr()
        var selectedHours = (currentMins / 60).coerceIn(0, 3)
        var selectedMins = (currentMins % 60).coerceIn(0, 59)

        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((22 * density).toInt(), (18 * density).toInt(), (22 * density).toInt(), (24 * density).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(24 * density, 24 * density, 24 * density, 24 * density, 0f, 0f, 0f, 0f)
                setColor(theme.cardBg)
                setStroke((1.5f * density).toInt(), accent)
            }
        }

        // مقبض علوي أنيق
        val handle = View(this).apply {
            layoutParams = LinearLayout.LayoutParams((44 * density).toInt(), (4 * density).toInt()).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * density).toInt()
            }
            background = GradientDrawable().apply {
                cornerRadius = 4 * density
                setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(theme.txt, 80))
            }
        }
        root.addView(handle)

        val tvTitle = TextView(this).apply {
            text = "🌙 ضبط موعد منبه السحور قبل الفجر"
            textSize = 18f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(theme.txt)
            gravity = android.view.Gravity.CENTER
        }
        root.addView(tvTitle)

        // معاينة حية لوقت الرنين الفعلي
        val tvLiveClock = TextView(this).apply {
            text = computeSuhoorPreviewTimeText(currentMins)
            textSize = 32f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(accent)
            gravity = android.view.Gravity.CENTER
            setPadding(0, (10 * density).toInt(), 0, (2 * density).toInt())
        }
        val tvLiveDesc = TextView(this).apply {
            text = "قبل أذان الفجر بـ ${formatSuhoorDurationAr(currentMins)}"
            textSize = 13f
            setTextColor(androidx.core.graphics.ColorUtils.setAlphaComponent(theme.txt, 200))
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, (14 * density).toInt())
        }
        root.addView(tvLiveClock)
        root.addView(tvLiveDesc)

        fun styleWheelPicker(picker: NumberPicker) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                picker.textColor = theme.txt
                picker.textSize = 20f * density
            }
        }

        fun updatePreview() {
            val total = (selectedHours * 60 + selectedMins).coerceIn(10, 180)
            tvLiveClock.text = computeSuhoorPreviewTimeText(total)
            tvLiveDesc.text = "قبل أذان الفجر بـ ${formatSuhoorDurationAr(total)}"
        }

        val wheelsCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            setPadding((12 * density).toInt(), (10 * density).toInt(), (12 * density).toInt(), (10 * density).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 16 * density
                setColor(androidx.core.graphics.ColorUtils.blendARGB(theme.cardBg, theme.bg, 0.45f))
                setStroke((1 * density).toInt(), androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 140))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (18 * density).toInt()
            }
        }

        val colMinutes = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val lblMin = TextView(this).apply {
            text = "الدقائق"
            textSize = 13f
            setTextColor(androidx.core.graphics.ColorUtils.setAlphaComponent(theme.txt, 210))
        }
        val npMinutes = NumberPicker(this).apply {
            minValue = 0
            maxValue = 59
            value = selectedMins
            setFormatter { String.format(Locale.US, "%02d", it) }
            wrapSelectorWheel = true
            styleWheelPicker(this)
            setOnValueChangedListener { _, _, newVal ->
                selectedMins = newVal
                if (selectedHours == 3 && selectedMins > 0) {
                    selectedMins = 0
                    value = 0
                }
                if (selectedHours == 0 && selectedMins < 10) {
                    selectedMins = 10
                    value = 10
                }
                updatePreview()
            }
        }
        colMinutes.addView(lblMin)
        colMinutes.addView(npMinutes)

        val tvColon = TextView(this).apply {
            text = ":"
            textSize = 26f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(accent)
            setPadding((10 * density).toInt(), (18 * density).toInt(), (10 * density).toInt(), 0)
        }

        val colHours = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val lblHour = TextView(this).apply {
            text = "الساعات"
            textSize = 13f
            setTextColor(androidx.core.graphics.ColorUtils.setAlphaComponent(theme.txt, 210))
        }
        val npHours = NumberPicker(this).apply {
            minValue = 0
            maxValue = 3
            value = selectedHours
            wrapSelectorWheel = false
            styleWheelPicker(this)
            setOnValueChangedListener { _, _, newVal ->
                selectedHours = newVal
                if (selectedHours == 3 && selectedMins > 0) {
                    selectedMins = 0
                    npMinutes.value = 0
                }
                if (selectedHours == 0 && selectedMins < 10) {
                    selectedMins = 10
                    npMinutes.value = 10
                }
                updatePreview()
            }
        }
        colHours.addView(lblHour)
        colHours.addView(npHours)

        wheelsCard.addView(colHours)
        wheelsCard.addView(tvColon)
        wheelsCard.addView(colMinutes)
        root.addView(wheelsCard)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
        }

        val btnDefault = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "ساعة (افتراضي)"
            setTextColor(theme.txt)
            strokeColor = android.content.res.ColorStateList.valueOf(accent)
            cornerRadius = (12 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(0, (48 * density).toInt(), 1f).apply {
                marginEnd = (8 * density).toInt()
            }
            setOnClickListener {
                selectedHours = 1
                selectedMins = 0
                npHours.value = 1
                npMinutes.value = 0
                updatePreview()
            }
        }

        val btnApply = MaterialButton(this).apply {
            text = "حفظ الموعد ✓"
            backgroundTintList = android.content.res.ColorStateList.valueOf(accent)
            setTextColor(btnTextOnAccent)
            cornerRadius = (12 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(0, (48 * density).toInt(), 1.2f).apply {
                marginStart = (8 * density).toInt()
            }
            setOnClickListener {
                val finalMins = (selectedHours * 60 + selectedMins).coerceIn(10, 180)
                com.sabah.bikhushue.utils.HapticUtils.vibrateSoftConfirm(this@AthanActivity)
                applySuhoorMinsBeforeFajr(finalMins)
                Toast.makeText(
                    this@AthanActivity,
                    "تم ضبط منبه السحور قبل الفجر بـ ${formatSuhoorDurationAr(finalMins)}",
                    Toast.LENGTH_SHORT
                ).show()
                dialog.dismiss()
            }
        }

        btnRow.addView(btnDefault)
        btnRow.addView(btnApply)
        root.addView(btnRow)

        dialog.setContentView(root)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(Color.TRANSPARENT)
        }
        dialog.show()
    }

    /**
     * نافذة اختيار نغمة منبه السحور متوافقة تماماً مع ثيم التطبيق
     */
    private fun showThemedSuhoorSoundSheet() {
        val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)
        val currentUri = prefs.getString("suhoor_alarm_uri", "system_alarm") ?: "system_alarm"
        val theme = ThemeHelper.getThemeColors(this)
        val density = resources.displayMetrics.density
        val accent = if (theme.isDark && androidx.core.graphics.ColorUtils.calculateLuminance(theme.stroke) < 0.2) {
            Color.parseColor("#E6D5A7")
        } else {
            theme.stroke
        }

        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * density).toInt(), (18 * density).toInt(), (20 * density).toInt(), (24 * density).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadii = floatArrayOf(24 * density, 24 * density, 24 * density, 24 * density, 0f, 0f, 0f, 0f)
                setColor(theme.cardBg)
                setStroke((1.5f * density).toInt(), accent)
            }
        }

        val tvTitle = TextView(this).apply {
            text = "🔔 نغمة منبه السحور (بصوت أعلى)"
            textSize = 17f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(theme.txt)
            gravity = android.view.Gravity.CENTER
            setPadding(0, 0, 0, (14 * density).toInt())
        }
        root.addView(tvTitle)

        fun addToneCard(icon: String, title: String, subtitle: String, isSelected: Boolean, onClick: () -> Unit) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding((14 * density).toInt(), (12 * density).toInt(), (14 * density).toInt(), (12 * density).toInt())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (10 * density).toInt()
                }
                background = GradientDrawable().apply {
                    cornerRadius = 14 * density
                    setColor(
                        if (isSelected) androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 45)
                        else androidx.core.graphics.ColorUtils.blendARGB(theme.cardBg, theme.bg, 0.4f)
                    )
                    setStroke(
                        ((if (isSelected) 1.8f else 1f) * density).toInt(),
                        if (isSelected) accent else androidx.core.graphics.ColorUtils.setAlphaComponent(theme.txt, 60)
                    )
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    onClick()
                    dialog.dismiss()
                }
            }

            val tvIcon = TextView(this).apply {
                text = icon
                textSize = 22f
                setPadding(0, 0, (12 * density).toInt(), 0)
            }
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            col.addView(TextView(this).apply {
                text = title
                textSize = 14.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(theme.txt)
            })
            col.addView(TextView(this).apply {
                text = subtitle
                textSize = 12f
                setTextColor(androidx.core.graphics.ColorUtils.setAlphaComponent(theme.txt, 190))
            })
            card.addView(tvIcon)
            card.addView(col)
            if (isSelected) {
                card.addView(TextView(this).apply {
                    text = "✓"
                    textSize = 18f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(accent)
                })
            }
            root.addView(card)
        }

        addToneCard(
            "⏰",
            "نغمة منبه الهاتف العالية (افتراضي)",
            "تعمل على قناة المنبه مع تضخيم الصوت +8dB وتكرار مستمر",
            currentUri == "system_alarm"
        ) {
            prefs.edit()
                .putString("suhoor_alarm_uri", "system_alarm")
                .putString("suhoor_alarm_title", "نغمة منبه الهاتف العالية (افتراضي)")
                .apply()
            updateSuhoorSoundLabel()
            Toast.makeText(this, "تم تعيين نغمة منبه الهاتف العالية للسحور", Toast.LENGTH_SHORT).show()
        }

        addToneCard(
            "🕌",
            "صوت الأذان المدمج المضخّم",
            "تشغيل الأذان على قناة المنبه بأقصى وضوح وتضخيم +8dB",
            currentUri == "athan_boosted"
        ) {
            prefs.edit()
                .putString("suhoor_alarm_uri", "athan_boosted")
                .putString("suhoor_alarm_title", "صوت الأذان المضخّم")
                .apply()
            updateSuhoorSoundLabel()
            Toast.makeText(this, "تم تعيين صوت الأذان المضخّم لمنبه السحور", Toast.LENGTH_SHORT).show()
        }

        addToneCard(
            "📱",
            "اختيار نغمة منبه من الهاتف",
            "اختر أي نغمة منبه محفوظة على جهازك",
            currentUri != "system_alarm" && currentUri != "athan_boosted"
        ) {
            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "اختر نغمة منبه السحور")
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            }
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQUEST_CODE_SUHOOR_RINGTONE)
        }

        dialog.setContentView(root)
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(Color.TRANSPARENT)
        }
        dialog.show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_RINGTONE && resultCode == RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (e: Exception) {
                    Log.w("AthanActivity", "Could not take persistable permission for $uri")
                }
                val ringtone = RingtoneManager.getRingtone(this, uri)
                val title = try { ringtone.getTitle(this) } catch (_: Exception) { "نغمة مخصصة" }
                viewModel.setRingtone(uri.toString(), title)
            } else {
                viewModel.setRingtone("default", "صوت الأذان الافتراضي (المدمج)")
            }
        } else if (requestCode == REQUEST_CODE_SUHOOR_RINGTONE && resultCode == RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {}
                val ringtone = RingtoneManager.getRingtone(this, uri)
                val title = try { ringtone.getTitle(this) } catch (_: Exception) { "نغمة منبه مخصصة" }
                prefs.edit()
                    .putString("suhoor_alarm_uri", uri.toString())
                    .putString("suhoor_alarm_title", title)
                    .apply()
                updateSuhoorSoundLabel()
                Toast.makeText(this, "تم تعيين نغمة السحور: $title", Toast.LENGTH_SHORT).show()
            } else {
                prefs.edit()
                    .putString("suhoor_alarm_uri", "system_alarm")
                    .putString("suhoor_alarm_title", "نغمة منبه الهاتف العالية (افتراضي)")
                    .apply()
                updateSuhoorSoundLabel()
            }
        }
    }

    private fun toggleBottomBar() {
        val bottomBarLayout = findViewById<View>(R.id.bottomBarLayout) ?: return
        isBottomBarVisible = !isBottomBarVisible
        bottomBarLayout.animate()
            .translationY(if (isBottomBarVisible) 0f else bottomBarLayout.height.toFloat() + 100f)
            .setDuration(300).start()
    }

    override fun onDestroy() {
        super.onDestroy()
        com.sabah.bikhushue.utils.AthanCloudManager.stopPreview()
    }
}
