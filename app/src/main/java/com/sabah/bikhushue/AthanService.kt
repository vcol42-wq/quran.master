package com.sabah.bikhushue

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.audiofx.LoudnessEnhancer
import java.io.File
import kotlin.math.sqrt

class AthanService : Service(), SensorEventListener {

    private var mediaPlayer: MediaPlayer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastPrayerNameAr = "الصلاة"
    private var lastPrayerRawName = "الصلاة"
    private var isSuhoorAlarmMode = false
    private var previousAlarmVolume: Int? = null
    private var isAdjustingVolumeInternally = false
    
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var hasInitialSensorReading = false
    private var initialZ = 0f

    private var isScreenReceiverRegistered = false
    private var volumeObserver: ContentObserver? = null
    private var initialAlarmVolume = -1
    private var initialMusicVolume = -1

    // Power button press detection (Screen turned off)
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                Log.d("AthanService", "Power button pressed (SCREEN_OFF) -> Stopping Athan")
                stopAthan()
            }
        }
    }

    private val stopRunnable = Runnable {
        Log.d("AthanService", "Auto stopping after timeout")
        stopAthan()
    }

    companion object {
        const val ACTION_STOP_ATHAN = "com.sabah.bikhushue.ACTION_STOP_ATHAN"
        const val ACTION_DISMISS_ALARM_UI = "com.sabah.bikhushue.ACTION_DISMISS_ALARM_UI"
        private const val NOTIFICATION_ID = 1002
        private const val SHAKE_THRESHOLD = 2.5f
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        // Register power button / screen off listener
        try {
            val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
            registerReceiver(screenReceiver, filter)
            isScreenReceiverRegistered = true
        } catch (e: Exception) {
            Log.e("AthanService", "Failed to register screenReceiver", e)
        }

        // Register volume button change listener
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            initialAlarmVolume = audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: -1
            initialMusicVolume = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: -1

            volumeObserver = object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    if (isAdjustingVolumeInternally) return
                    val currentAlarmVol = audioManager?.getStreamVolume(AudioManager.STREAM_ALARM) ?: -1
                    val currentMusicVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: -1
                    if ((initialAlarmVolume != -1 && currentAlarmVol != initialAlarmVolume) ||
                        (initialMusicVolume != -1 && currentMusicVol != initialMusicVolume)) {
                        Log.d("AthanService", "Hardware volume button pressed -> Stopping Athan")
                        stopAthan()
                    }
                }
            }
            contentResolver.registerContentObserver(
                android.provider.Settings.System.CONTENT_URI,
                true,
                volumeObserver!!
            )
        } catch (e: Exception) {
            Log.e("AthanService", "Failed to register volumeObserver", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ATHAN) {
            Log.d("AthanService", "Stop action received, stopping service")
            stopAthan()
            return START_NOT_STICKY
        }

        val prayerName = intent?.getStringExtra("prayer_name") ?: "الصلاة"
        val isTest = prayerName == "TEST" || prayerName == "TEST_SUHOOR"
        isSuhoorAlarmMode = prayerName.equals("SUHOOR", ignoreCase = true) ||
            prayerName.equals("TEST_SUHOOR", ignoreCase = true)
        lastPrayerRawName = prayerName
        
        // Use a persistent lock to prevent duplicate starts within 60 seconds
        val prefs = getSharedPreferences("AthanState", Context.MODE_PRIVATE)
        val lastTriggerTime = prefs.getLong("last_trigger_time", 0)
        val lastTriggerPrayer = prefs.getString("last_trigger_prayer", "")
        val now = System.currentTimeMillis()
        
        if (now - lastTriggerTime < 60000 && lastTriggerPrayer == prayerName && !isTest) {
            Log.d("AthanService", "Duplicate prayer trigger blocked: $prayerName")
            return START_NOT_STICKY
        }
        
        if (!isTest) {
            prefs.edit()
                .putLong("last_trigger_time", now)
                .putString("last_trigger_prayer", prayerName)
                .apply()
        }

        lastPrayerNameAr = when (prayerName) {
            "SUHOOR", "TEST_SUHOOR" -> "السحور"
            "FAJR" -> "الفجر"
            "DHUHR" -> "الظهر"
            "ASR" -> "العصر"
            "MAGHRIB" -> "المغرب"
            "ISHA" -> "العشاء"
            else -> "الصلاة"
        }

        NotificationHelper.createChannels(this)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            androidx.core.app.ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                createNotification(lastPrayerNameAr, true, prayerName),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, createNotification(lastPrayerNameAr, true, prayerName))
        }

        // إيقاظ الشاشة المقفلة وفتح شاشة الأذان الكاملة فوق التطبيقات وفوق شاشة القفل فوراً
        launchFullScreenAlarmScreen(prayerName)

        if (isSuhoorAlarmMode) {
            playLoudSuhoorAlarm()
        } else {
            playAthanSound()
        }

        // Register sensor listener to stop on explicit flip/shake
        hasInitialSensorReading = false
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }

        // Auto stop after 3 minutes for looping Suhoor alarm, or 10 minutes for Athan
        handler.removeCallbacks(stopRunnable)
        handler.postDelayed(stopRunnable, if (isSuhoorAlarmMode) 180000L else 600000L)

        return START_STICKY
    }

    /**
     * إيقاظ الشاشة المقفلة وفتح شاشة الأذان الكاملة فوق التطبيقات الأخرى أو فوق شاشة القفل.
     */
    private fun launchFullScreenAlarmScreen(prayerRawName: String) {
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            if (pm != null && !pm.isInteractive) {
                @Suppress("DEPRECATION")
                val screenWakeLock = pm.newWakeLock(
                    android.os.PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                        android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        android.os.PowerManager.ON_AFTER_RELEASE,
                    "SabahBikhushue:AthanScreenWake"
                )
                screenWakeLock.acquire(10000L)
            }
        } catch (e: Exception) {
            Log.w("AthanService", "Screen wake lock warning: ${e.message}")
        }

        try {
            val fullScreenIntent = Intent(this, AthanAlarmActivity::class.java).apply {
                putExtra("prayer_name", prayerRawName)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_USER_ACTION
                )
            }
            startActivity(fullScreenIntent)
        } catch (e: Exception) {
            Log.w("AthanService", "Direct full-screen Activity start fallback to notification intent: ${e.message}")
        }
    }

    /**
     * منبه السحور الخاص بصوت أعلى:
     * يعمل على قناة المنبه (STREAM_ALARM) بأقصى مستوى صوت مع مضخم صوت (+8dB) وتكرار متواصل لإيقاظ النائم،
     * ثم يُعيد مستوى صوت المنبه تلقائياً إلى حالته السابقة عند الإيقاف.
     */
    private fun playLoudSuhoorAlarm() {
        try {
            releasePlayerAndEnhancer()

            // رفع مستوى قناة المنبه لأعلى درجة مؤقتاً مع حفظ المستوى الأصلي لإعادته عند الإيقاف
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (audioManager != null) {
                try {
                    if (previousAlarmVolume == null) {
                        previousAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
                    }
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                    isAdjustingVolumeInternally = true
                    audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
                    initialAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
                    handler.postDelayed({ isAdjustingVolumeInternally = false }, 500L)
                } catch (e: Exception) {
                    isAdjustingVolumeInternally = false
                    Log.w("AthanService", "Could not raise STREAM_ALARM volume: ${e.message}")
                }
            }

            val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)
            val suhoorUriPref = prefs.getString("suhoor_alarm_uri", "system_alarm") ?: "system_alarm"

            val alarmAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val player = MediaPlayer().apply {
                setAudioAttributes(alarmAttrs)
                setVolume(1.0f, 1.0f)
                isLooping = true
            }

            var dataSourceReady = false
            if (suhoorUriPref == "athan_boosted") {
                val afd = resources.openRawResourceFd(R.raw.athan)
                player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                dataSourceReady = true
            } else {
                val targetUri: Uri? = if (suhoorUriPref == "system_alarm") {
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                } else {
                    try { Uri.parse(suhoorUriPref) } catch (_: Exception) { null }
                }

                if (targetUri != null) {
                    try {
                        player.setDataSource(this, targetUri)
                        dataSourceReady = true
                    } catch (e: Exception) {
                        Log.w("AthanService", "Custom/System Suhoor alarm URI failed ($targetUri): ${e.message}")
                    }
                }
            }

            if (!dataSourceReady) {
                val afd = resources.openRawResourceFd(R.raw.athan)
                player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
            }

            player.prepare()

            // تضخيم الصوت (+800 mB = +8 dB) ليصبح منبه السحور أعلى وأوضح من التنبيهات العادية
            try {
                loudnessEnhancer = LoudnessEnhancer(player.audioSessionId).apply {
                    setTargetGain(800)
                    enabled = true
                }
            } catch (e: Exception) {
                Log.w("AthanService", "LoudnessEnhancer unavailable: ${e.message}")
            }

            mediaPlayer = player
            player.start()
        } catch (e: Exception) {
            Log.e("AthanService", "Failed to play loud Suhoor alarm", e)
            playAthanSound()
        }
    }

    private fun releasePlayerAndEnhancer() {
        try {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
            loudnessEnhancer = null
        } catch (_: Exception) {}

        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
            mediaPlayer = null
        } catch (_: Exception) {}
    }

    private fun playAthanSound() {
        try {
            val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)
            val calcMethod = prefs.getInt("athan_calc_method", 0)
            val isJafariMode = com.sabah.bikhushue.data.repository.PrayerTimesRepository.isJafariMethod(calcMethod)
            var uriString = prefs.getString("athan_sound_uri", "default")

            // عزل صارم: لا يُشغّل الأذان الجعفري إطلاقاً في باقي طرق الحساب السنية
            if (!isJafariMode && com.sabah.bikhushue.utils.AthanCloudManager.isJafariAthanUri(uriString)) {
                uriString = "default"
            }

            // Stop and release existing player if any
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
            mediaPlayer = null

            // في القياس الجعفري: الأذان الافتراضي هو الأذان الجعفري (من الذاكرة المحلية إن نُزّل، وإلا بث مباشر + تنزيل خلفي)
            if (isJafariMode && (uriString.isNullOrBlank() || uriString == "default" || uriString == com.sabah.bikhushue.utils.AthanCloudManager.JAFARI_DEFAULT_URI)) {
                val defaultJafari = com.sabah.bikhushue.utils.AthanCloudManager.getDefaultJafariAthan()
                val localFile = com.sabah.bikhushue.utils.AthanCloudManager.getLocalFile(this, defaultJafari)
                try {
                    mediaPlayer = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .build()
                        )
                        if (localFile.exists() && localFile.length() > 100_000L) {
                            setDataSource(localFile.absolutePath)
                        } else {
                            // تنزيل صامت للمرات القادمة أوفلاين + تشغيل مباشر الآن
                            com.sabah.bikhushue.utils.AthanCloudManager.downloadSound(this@AthanService, defaultJafari, {}, { _, _ -> })
                            setDataSource(defaultJafari.downloadUrl)
                        }
                        prepare()
                    }
                } catch (e: Exception) {
                    Log.w("AthanService", "Failed to play default Jafari Athan, falling back to bundled", e)
                    mediaPlayer?.release()
                    mediaPlayer = MediaPlayer.create(this, R.raw.athan)
                }
            } else if (uriString.isNullOrBlank() || uriString == "default") {
                mediaPlayer = MediaPlayer.create(this, R.raw.athan)
            } else {
                try {
                    val parsedUri = Uri.parse(uriString)
                    val isFilePath = parsedUri.scheme == "file" || parsedUri.scheme == null
                    val file = if (isFilePath) File(parsedUri.path ?: uriString) else null

                    if (file != null && file.exists() && file.canRead()) {
                        mediaPlayer = MediaPlayer().apply {
                            setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                    .setUsage(AudioAttributes.USAGE_ALARM)
                                    .build()
                            )
                            setDataSource(file.absolutePath)
                            prepare()
                        }
                    } else {
                        mediaPlayer = MediaPlayer().apply {
                            setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                    .setUsage(AudioAttributes.USAGE_ALARM)
                                    .build()
                            )
                            setDataSource(this@AthanService, parsedUri)
                            prepare()
                        }
                    }
                } catch (e: Exception) {
                    Log.w("AthanService", "Failed to play custom Athan uri ($uriString), falling back to default", e)
                    mediaPlayer?.release()
                    mediaPlayer = MediaPlayer.create(this, R.raw.athan)
                }
            }

            mediaPlayer?.setOnCompletionListener { stopAthan() }
            mediaPlayer?.start()
        } catch (e: Exception) {
            Log.e("AthanService", "Failed to play Athan sound", e)
            stopAthan()
        }
    }

    private fun createNotification(prayerNameAr: String, isPlaying: Boolean, prayerRawName: String = "الصلاة"): android.app.Notification {
        val intent = Intent(this, SplashActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val isSuhoor = prayerRawName.equals("SUHOOR", ignoreCase = true) ||
            prayerRawName.equals("TEST_SUHOOR", ignoreCase = true)
        val notifTitle = if (isSuhoor) "منبه وقت السحور 🌙" else "تنبيه دخول وقت الصلاة"
        val notifText = if (isSuhoor) "حان الآن وقت السحور — قم للسحور وقيام الليل" else "حان الآن موعد صلاة $prayerNameAr"

        val builder = NotificationCompat.Builder(this, "prayer_channel")
            .setSmallIcon(R.drawable.ic_notification_prayer)
            .setContentTitle(notifTitle)
            .setContentText(notifText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (isPlaying) {
            val fullScreenIntent = Intent(this, AthanAlarmActivity::class.java).apply {
                putExtra("prayer_name", prayerRawName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
            }
            val fullScreenPendingIntent = PendingIntent.getActivity(
                this, 100, fullScreenIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            
            builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            builder.setFullScreenIntent(fullScreenPendingIntent, true)
            builder.setOngoing(true)
            
            val stopIntent = Intent(this, AthanService::class.java).apply {
                action = ACTION_STOP_ATHAN
            }
            val stopPendingIntent = PendingIntent.getService(
                this, 1, stopIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val stopLabel = if (isSuhoor) "إيقاف منبه السحور" else "إيقاف الأذان"
            val stopAction = NotificationCompat.Action.Builder(
                R.drawable.ic_notification_prayer,
                stopLabel,
                stopPendingIntent
            ).build()
            builder.addAction(stopAction)
            // دعم إشعارات الساعات الذكية (Wear OS / Huawei / Amazfit / Samsung) بزر إيقاف مباشر من المعصم
            builder.setLocalOnly(false)
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(notifText))
            builder.extend(
                NotificationCompat.WearableExtender()
                    .addAction(stopAction)
                    .setHintContentIntentLaunchesActivity(false)
            )
        } else {
            builder.setOngoing(false)
            builder.setLocalOnly(false)
        }

        return builder.build()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_ACCELEROMETER) {
            val x = event.values[0]
            val y = event.values[1]
            val z = event.values[2]

            val gX = x / SensorManager.GRAVITY_EARTH
            val gY = y / SensorManager.GRAVITY_EARTH
            val gZ = z / SensorManager.GRAVITY_EARTH

            // Shake or pickup detection
            val gForce = sqrt((gX * gX + gY * gY + gZ * gZ).toDouble()).toFloat()

            // Flip detection (Z goes negative, meaning screen is facing down)
            if (!hasInitialSensorReading) {
                hasInitialSensorReading = true
                initialZ = gZ
            } else {
                // If it was face up (Z > 0) and now face down (Z < -0.5)
                val flipped = initialZ > 0.5f && gZ < -0.5f
                
                // If picked up / shaken (gForce > 1.3) or flipped
                if (gForce > SHAKE_THRESHOLD || flipped) {
                    Log.d("AthanService", "Stopped by sensor: gForce=$gForce, flipped=$flipped")
                    stopAthan()
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun stopAthan() {
        handler.removeCallbacks(stopRunnable)
        sensorManager?.unregisterListener(this)

        if (isScreenReceiverRegistered) {
            try {
                unregisterReceiver(screenReceiver)
            } catch (_: Exception) {}
            isScreenReceiverRegistered = false
        }

        volumeObserver?.let {
            try {
                contentResolver.unregisterContentObserver(it)
            } catch (_: Exception) {}
            volumeObserver = null
        }
        
        releasePlayerAndEnhancer()

        // إعادة مستوى صوت قناة المنبه إلى ما كان عليه قبل تشغيل منبه السحور
        previousAlarmVolume?.let { prevVol ->
            try {
                val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                isAdjustingVolumeInternally = true
                audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, prevVol, 0)
            } catch (_: Exception) {}
            finally {
                isAdjustingVolumeInternally = false
                previousAlarmVolume = null
            }
        }
        
        // إغلاق شاشة الأذان الكاملة إن كانت مفتوحة
        try {
            sendBroadcast(Intent(ACTION_DISMISS_ALARM_UI).apply {
                setPackage(packageName)
            })
        } catch (_: Exception) {}

        // Keep the notification but make it dismissable
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, createNotification(lastPrayerNameAr, false, lastPrayerRawName))
        
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAthan()
    }
}
