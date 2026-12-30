package com.sabah.bikhushue

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextClock
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.button.MaterialButton
import com.sabah.bikhushue.utils.BitmapUtils

class AthanAlarmActivity : AppCompatActivity() {

    private var createdElapsedMs: Long = 0L
    private var isStopping: Boolean = false
    private var pulseAnimator: ObjectAnimator? = null
    private var isDismissReceiverRegistered = false

    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AthanService.ACTION_DISMISS_ALARM_UI) {
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createdElapsedMs = SystemClock.elapsedRealtime()

        // إظهار الشاشة الكاملة فوق شاشة القفل وإيقاظ الشاشة فوراً
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        )

        enableEdgeToEdge()
        setContentView(R.layout.activity_athan_alarm)

        // إخفاء شريطي الحالة والتنقل لملء الشاشة بالكامل مع بقاء السحب لإظهارهما مؤقتاً
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController.hide(WindowInsetsCompat.Type.systemBars())

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.alarmContentContainer)) { v, insets ->
            val cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            val padH = (24 * resources.displayMetrics.density).toInt()
            val padV = (36 * resources.displayMetrics.density).toInt()
            v.setPadding(padH + cutout.left, padV + cutout.top, padH + cutout.right, padV + cutout.bottom)
            insets
        }

        // تسجيل مستقبل لإغلاق الشاشة تلقائياً عند إيقاف الأذان من الإشعار أو الزر الجانبي
        try {
            val filter = IntentFilter(AthanService.ACTION_DISMISS_ALARM_UI)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(dismissReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(dismissReceiver, filter)
            }
            isDismissReceiverRegistered = true
        } catch (_: Exception) {}

        // تحميل خلفية المسجد المستوحاة من التطبيق بحجم مخفّض متوافق مع سياسة الذاكرة
        try {
            val bgView = findViewById<ImageView>(R.id.ivAlarmMosqueBg)
            val sampledBg = BitmapUtils.decodeSampledBitmapFromResource(resources, R.drawable.rfrf, 540, 960)
            if (sampledBg != null) {
                bgView.setImageBitmap(sampledBg)
            } else {
                bgView.setImageResource(R.drawable.rfrf)
            }
        } catch (_: Exception) {}

        bindPrayerDetails(intent)
        applyAppTheme()
        startEmblemPulse()

        findViewById<MaterialButton>(R.id.btnStop).setOnClickListener {
            stopAthan()
        }
        findViewById<View>(R.id.alarmRoot).setOnClickListener {
            stopAthan()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        createdElapsedMs = SystemClock.elapsedRealtime()
        isStopping = false
        bindPrayerDetails(intent)
        applyAppTheme()
    }

    private fun applyAppTheme() {
        val theme = ThemeHelper.getThemeColors(this)
        ThemeHelper.applySystemWindowsColors(this)
        val density = resources.displayMetrics.density

        // 1. خلفية متدرجة ناعمة مستمدة مباشرة من ثيم التطبيق المختار
        val edgeColor = if (theme.isDark) {
            ColorUtils.blendARGB(theme.bg, Color.BLACK, 0.35f)
        } else {
            ColorUtils.blendARGB(theme.bg, theme.stroke, 0.14f)
        }
        val bgGradient = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(edgeColor, theme.bg, edgeColor)
        )
        findViewById<View>(R.id.alarmRoot).background = bgGradient

        // 2. شفافية صورة المسجد وطبقة التباين لتناسب الثيم الفاتح والداكن
        findViewById<ImageView>(R.id.ivAlarmMosqueBg)?.alpha = if (theme.isDark) 0.24f else 0.13f
        findViewById<View>(R.id.viewAlarmScrim)?.setBackgroundColor(
            ColorUtils.setAlphaComponent(theme.bg, if (theme.isDark) 135 else 175)
        )

        // 3. بطاقة المركز وشارة التطبيق بإطار من لون الثيم
        val cardFill = ColorUtils.setAlphaComponent(theme.cardBg, if (theme.isDark) 215 else 235)
        val strokeColor = ColorUtils.setAlphaComponent(theme.stroke, if (theme.isDark) 200 else 220)

        findViewById<View>(R.id.cardAlarmCenter)?.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 28f * density
            setColor(cardFill)
            setStroke((1.5f * density).toInt(), strokeColor)
        }
        findViewById<TextView>(R.id.tvAlarmAppBadge)?.apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 22f * density
                setColor(cardFill)
                setStroke((1.2f * density).toInt(), strokeColor)
            }
            setTextColor(theme.txt)
        }

        // 4. الهالة النابضة حول الشعار + الخط الفاصل
        findViewById<View>(R.id.viewAlarmPulseRing)?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ColorUtils.setAlphaComponent(theme.stroke, 42))
            setStroke((1.5f * density).toInt(), ColorUtils.setAlphaComponent(theme.stroke, 195))
        }
        findViewById<View>(R.id.viewAlarmDivider)?.setBackgroundColor(
            ColorUtils.setAlphaComponent(theme.stroke, 145)
        )

        // 5. ألوان النصوص بتباين عالٍ متناغم مع الثيم
        val primaryText = theme.txt
        val secondaryText = ColorUtils.setAlphaComponent(theme.txt, 210)
        val prayerHighlight = if (theme.isDark) {
            if (ColorUtils.calculateLuminance(theme.stroke) < 0.25) {
                Color.parseColor("#FEF3C7")
            } else {
                ColorUtils.blendARGB(theme.stroke, Color.WHITE, 0.35f)
            }
        } else {
            theme.txt
        }

        findViewById<TextClock>(R.id.tcAlarmClock)?.setTextColor(primaryText)
        findViewById<TextView>(R.id.tvAlarmCity)?.setTextColor(secondaryText)
        findViewById<TextView>(R.id.tvPrayerTime)?.setTextColor(secondaryText)
        findViewById<TextView>(R.id.tvPrayerName)?.setTextColor(prayerHighlight)
        findViewById<TextView>(R.id.tvAlarmSubtitle)?.setTextColor(secondaryText)
        findViewById<TextView>(R.id.tvInstructions)?.setTextColor(secondaryText)

        // 6. زر الإيقاف بلون الثيم المميز مع تباين تلقائي للنص
        val btnBg = if (theme.isDark && ColorUtils.calculateLuminance(theme.stroke) < 0.15) {
            Color.parseColor("#E6D5A7")
        } else {
            theme.stroke
        }
        val btnTextColor = if (ColorUtils.calculateLuminance(btnBg) > 0.45) {
            Color.parseColor("#1A1A1A")
        } else {
            Color.WHITE
        }
        findViewById<MaterialButton>(R.id.btnStop)?.apply {
            backgroundTintList = ColorStateList.valueOf(btnBg)
            setTextColor(btnTextColor)
        }
    }

    private fun bindPrayerDetails(intent: Intent?) {
        val prayerName = intent?.getStringExtra("prayer_name") ?: "الصلاة"
        val isSuhoorAlarm = prayerName.equals("SUHOOR", ignoreCase = true) ||
            prayerName.equals("TEST_SUHOOR", ignoreCase = true)

        val tvPrayerTime = findViewById<TextView>(R.id.tvPrayerTime)
        val tvPrayerName = findViewById<TextView>(R.id.tvPrayerName)
        val tvSubtitle = findViewById<TextView>(R.id.tvAlarmSubtitle)
        val btnStop = findViewById<MaterialButton>(R.id.btnStop)
        val tvCity = findViewById<TextView>(R.id.tvAlarmCity)

        val city = getSharedPreferences("app", Context.MODE_PRIVATE)
            .getString("athan_city_name", "")
            ?.trim()
            .orEmpty()
        tvCity.text = if (city.isNotEmpty()) "📍 $city" else ""

        if (isSuhoorAlarm) {
            tvPrayerTime.text = "🌙 منبه وقت السحور"
            tvPrayerName.text = "السحور"
            tvSubtitle.text = "تَسَحَّرُوا فَإِنَّ فِي السَّحُورِ بَرَكَةً"
            btnStop.text = "إيقاف منبه السحور"
        } else {
            tvPrayerTime.text = "حان الآن موعد أذان"
            val nameAr = when (prayerName) {
                "FAJR" -> "الفجر"
                "DHUHR" -> "الظهر"
                "ASR" -> "العصر"
                "MAGHRIB" -> "المغرب"
                "ISHA" -> "العشاء"
                "TEST" -> "تجربة الأذان"
                else -> "الصلاة"
            }
            tvPrayerName.text = nameAr
            tvSubtitle.text = "حَيَّ عَلَى الصَّلَاةِ • حَيَّ عَلَى الْفَلَاحِ"
            btnStop.text = "إيقاف الأذان"
        }
    }

    private fun startEmblemPulse() {
        val ring = findViewById<View>(R.id.viewAlarmPulseRing) ?: return
        pulseAnimator?.cancel()
        val scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 0.94f, 1.09f)
        val scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.94f, 1.09f)
        val alpha = PropertyValuesHolder.ofFloat(View.ALPHA, 0.55f, 1.0f)
        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(ring, scaleX, scaleY, alpha).apply {
            duration = 1400L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
    }

    /** أي لمسة في أي مكان على الشاشة توقف الأذان وتغلق شاشة التنبيه فوراً */
    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev?.action == MotionEvent.ACTION_UP) {
            // مهلة أمان قصيرة (350ms) لمنع الإغلاق العرضي في لحظة ظهور الشاشة
            if (SystemClock.elapsedRealtime() - createdElapsedMs > 350L) {
                stopAthan()
                return true
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_VOLUME_MUTE,
                KeyEvent.KEYCODE_POWER,
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_HEADSETHOOK,
                KeyEvent.KEYCODE_MEDIA_PAUSE,
                KeyEvent.KEYCODE_MEDIA_STOP -> {
                    stopAthan()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        stopAthan()
        return true
    }

    private fun stopAthan() {
        if (isStopping) return
        isStopping = true
        try {
            val stopIntent = Intent(this, AthanService::class.java).apply {
                action = AthanService.ACTION_STOP_ATHAN
            }
            startService(stopIntent)
        } catch (_: Exception) {}
        finish()
    }

    override fun onDestroy() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        if (isDismissReceiverRegistered) {
            try {
                unregisterReceiver(dismissReceiver)
            } catch (_: Exception) {}
            isDismissReceiverRegistered = false
        }
        super.onDestroy()
    }
}
