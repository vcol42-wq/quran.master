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
import java.io.File
import kotlin.math.sqrt

class AthanService : Service(), SensorEventListener {

    private var mediaPlayer: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastPrayerNameAr = "الصلاة"
    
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
        
        // Use a persistent lock to prevent duplicate starts within 60 seconds
        val prefs = getSharedPreferences("AthanState", Context.MODE_PRIVATE)
        val lastTriggerTime = prefs.getLong("last_trigger_time", 0)
        val lastTriggerPrayer = prefs.getString("last_trigger_prayer", "")
        val now = System.currentTimeMillis()
        
        if (now - lastTriggerTime < 60000 && lastTriggerPrayer == prayerName && prayerName != "TEST") {
            Log.d("AthanService", "Duplicate prayer trigger blocked: $prayerName")
            return START_NOT_STICKY
        }
        
        prefs.edit()
            .putLong("last_trigger_time", now)
            .putString("last_trigger_prayer", prayerName)
            .apply()

        lastPrayerNameAr = when (prayerName) {
            "SUHOOR" -> "السحور"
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
        playAthanSound()

        // Register sensor listener to stop on explicit flip/shake
        hasInitialSensorReading = false
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }

        // Auto stop after 10 minutes (as a safety fallback)
        handler.postDelayed(stopRunnable, 600000)

        return START_STICKY
    }

    private fun playAthanSound() {
        try {
            val prefs = getSharedPreferences("app", Context.MODE_PRIVATE)
            val uriString = prefs.getString("athan_sound_uri", "default")

            // Stop and release existing player if any
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
            mediaPlayer = null

            if (uriString.isNullOrBlank() || uriString == "default") {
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

        val builder = NotificationCompat.Builder(this, "prayer_channel")
            .setSmallIcon(R.drawable.ic_notification_prayer)
            .setContentTitle("تنبيه دخول وقت الصلاة")
            .setContentText("حان الآن موعد صلاة $prayerNameAr")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (isPlaying) {
            val fullScreenIntent = Intent(this, AthanAlarmActivity::class.java).apply {
                putExtra("prayer_name", prayerRawName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION
            }
            val fullScreenPendingIntent = PendingIntent.getActivity(
                this, 100, fullScreenIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            
            builder.setFullScreenIntent(fullScreenPendingIntent, true)
            builder.setOngoing(true)
            
            val stopIntent = Intent(this, AthanService::class.java).apply {
                action = ACTION_STOP_ATHAN
            }
            val stopPendingIntent = PendingIntent.getService(
                this, 1, stopIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.addAction(0, "إيقاف", stopPendingIntent)
        } else {
            builder.setOngoing(false)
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
        
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (e: Exception) {
            Log.e("AthanService", "Error stopping Athan", e)
        }
        
        // Keep the notification but make it dismissable
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, createNotification(lastPrayerNameAr, false))
        
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAthan()
    }
}
