package com.sabah.bikhushue.utils

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * أداة موحدة للتحكم بالاهتزاز الهادئ في كافة شاشات التطبيق والودجت.
 * تحترم إعداد المستخدم "vibration_on" وتستخدم شدة خفيفة تناسب أوقات السحر والسكينة.
 */
object HapticUtils {

    private const val PREF_NAME = "app"
    private const val KEY_VIBRATION_ON = "vibration_on"

    fun isVibrationEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_VIBRATION_ON, true)
    }

    private fun getVibrator(context: Context): Vibrator? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
    }

    /** نقرة اهتزازية خفيفة جداً وهادئة مناسبة للتسبيح وأوقات السحر */
    fun vibrateTick(context: Context) {
        if (!isVibrationEnabled(context)) return
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (vibrator.hasAmplitudeControl()) {
                    vibrator.vibrate(VibrationEffect.createOneShot(12L, 35))
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                } else {
                    vibrator.vibrate(VibrationEffect.createOneShot(10L, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(10L)
            }
        } catch (_: Exception) {}
    }

    /** اهتزاز مزدوج واضح وهادئ عند إتمام هدف التسبيح (مثل 33) */
    fun vibrateGoal(context: Context) {
        if (!isVibrationEnabled(context)) return
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0L, 45L, 70L, 65L)
                if (vibrator.hasAmplitudeControl()) {
                    val amplitudes = intArrayOf(0, 90, 0, 110)
                    vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                } else {
                    vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
                }
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0L, 45L, 70L, 65L), -1)
            }
        } catch (_: Exception) {}
    }

    /** اهتزاز ثلاثي الإيقاع واضح ومميز عند إتمام المئة (100) دون أن يكون صاخباً */
    fun vibrateHundred(context: Context) {
        if (!isVibrationEnabled(context)) return
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val timings = longArrayOf(0L, 45L, 65L, 45L, 80L, 95L)
                if (vibrator.hasAmplitudeControl()) {
                    val amplitudes = intArrayOf(0, 95, 0, 110, 0, 130)
                    vibrator.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
                } else {
                    vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
                }
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0L, 45L, 65L, 45L, 80L, 95L), -1)
            }
        } catch (_: Exception) {}
    }

    /** اهتزاز تأكيدي هادئ ومختصر (إتمام ذكر أو آية أو تصفير) */
    fun vibrateSoftConfirm(context: Context) {
        if (!isVibrationEnabled(context)) return
        try {
            val vibrator = getVibrator(context) ?: return
            if (!vibrator.hasVibrator()) return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (vibrator.hasAmplitudeControl()) {
                    vibrator.vibrate(VibrationEffect.createOneShot(25L, 45))
                } else {
                    vibrator.vibrate(VibrationEffect.createOneShot(20L, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(20L)
            }
        } catch (_: Exception) {}
    }
}
