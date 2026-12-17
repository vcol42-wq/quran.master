package com.sabah.bikhushue

import android.content.Context
import android.graphics.Color
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

class AzkarAdapter(
    private val context: Context,
    private val azkarList: List<AzkarItem>,
    private val txtColor: Int,
    private val cardBgColor: Int,
    private val strokeColor: Int,
    private val onCountChanged: ((item: AzkarItem, position: Int) -> Unit)? = null
) : RecyclerView.Adapter<AzkarAdapter.AzkarViewHolder>() {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vibratorManager.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    inner class AzkarViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cardAzkarRoot: MaterialCardView = view.findViewById(R.id.cardAzkarRoot)
        val tvAzkarTitle: TextView = view.findViewById(R.id.tvAzkarTitle)
        val tvAzkarText: TextView = view.findViewById(R.id.tvAzkarText)
        val tvAzkarVirtue: TextView = view.findViewById(R.id.tvAzkarVirtue)
        val tvAzkarCount: TextView = view.findViewById(R.id.tvAzkarCount)
        val tvAzkarDone: TextView = view.findViewById(R.id.tvAzkarDone)
        val flCountContainer: View = view.findViewById(R.id.flCountContainer)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AzkarViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_azkar, parent, false)
        return AzkarViewHolder(view)
    }

    override fun onBindViewHolder(holder: AzkarViewHolder, position: Int) {
        val item = azkarList[position]

        // Apply theme colors
        holder.cardAzkarRoot.setCardBackgroundColor(cardBgColor)
        holder.cardAzkarRoot.strokeColor = strokeColor
        holder.cardAzkarRoot.strokeWidth = 2
        
        // Apply theme colors - title is transparent/subtle like virtues
        val titleMutedColor = Color.argb(
            110,
            Color.red(txtColor),
            Color.green(txtColor),
            Color.blue(txtColor)
        )
        holder.tvAzkarTitle.setTextColor(titleMutedColor)
        holder.tvAzkarText.setTextColor(txtColor)
        holder.tvAzkarCount.setTextColor(txtColor)
        holder.tvAzkarDone.setTextColor(txtColor)
        
        // Populate text
        holder.tvAzkarTitle.text = item.title
        holder.tvAzkarText.text = item.text

        if (item.virtues.isNotBlank()) {
            holder.tvAzkarVirtue.visibility = View.VISIBLE
            holder.tvAzkarVirtue.text = item.virtues
            // لون واضح ومقروء على جميع الثيمات لكن أخف من نص الذكر الأساسي
            val virtueMutedColor = Color.argb(
                175,
                Color.red(txtColor),
                Color.green(txtColor),
                Color.blue(txtColor)
            )
            holder.tvAzkarVirtue.setTextColor(virtueMutedColor)
        } else {
            holder.tvAzkarVirtue.visibility = View.GONE
        }

        fun updateCountUI() {
            if (item.currentCount > 0) {
                holder.tvAzkarCount.visibility = View.VISIBLE
                holder.tvAzkarDone.visibility = View.GONE
                holder.tvAzkarCount.text = item.currentCount.toString()
                holder.cardAzkarRoot.alpha = 1.0f
            } else {
                holder.tvAzkarCount.visibility = View.GONE
                holder.tvAzkarDone.visibility = View.VISIBLE
                holder.cardAzkarRoot.alpha = 0.78f // تظليل متوسط لطيف يميز الذكر المكتمل دون إضعاف القراءة
            }
        }
        
        updateCountUI()

        holder.cardAzkarRoot.setOnClickListener {
            if (item.currentCount > 0) {
                // Pulse animation
                holder.cardAzkarRoot.animate()
                    .scaleX(1.03f).scaleY(1.03f)
                    .setDuration(100)
                    .withEndAction {
                        holder.cardAzkarRoot.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
                    }.start()

                // Image highlight
                holder.flCountContainer.animate()
                    .alpha(1.0f)
                    .setDuration(100)
                    .withEndAction {
                        holder.flCountContainer.animate().alpha(0.6f).setDuration(100).start()
                    }.start()

                item.currentCount--
                onCountChanged?.invoke(item, position)

                val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
                val vibrationOn = prefs.getBoolean("vibration_on", true)
                val soundOn = prefs.getBoolean("sound_on", true)

                if (item.currentCount == 0) {
                    // صوت واهتزاز خفيف واضح عند إتمام العدد المطلوب
                    if (soundOn) {
                        try { audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.8f) } catch (_: Exception) {}
                    }
                    if (vibrationOn) {
                        try {
                            if (vibrator.hasVibrator()) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    vibrator.vibrate(VibrationEffect.createOneShot(45L, 120))
                                } else {
                                    @Suppress("DEPRECATION")
                                    vibrator.vibrate(45L)
                                }
                            } else {
                                holder.cardAzkarRoot.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            }
                        } catch (_: Exception) {}
                    }
                } else {
                    // نقرة خفيفة أثناء العد
                    if (vibrationOn) {
                        try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && vibrator.hasVibrator()) {
                                vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
                            } else {
                                holder.cardAzkarRoot.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                        } catch (_: Exception) {}
                    }
                    if (soundOn) {
                        try { audioManager.playSoundEffect(AudioManager.FX_KEY_CLICK, 0.3f) } catch (_: Exception) {}
                    }
                }
                
                updateCountUI()
            }
        }
    }

    override fun getItemCount() = azkarList.size
}
