package com.sabah.bikhushue

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.widget.TextView
import android.widget.ViewFlipper
import com.google.android.material.button.MaterialButton
import com.sabah.bikhushue.data.repository.SettingsRepository

object OnboardingHelper {

    fun showOnboardingDialog(context: Context, settingsRepo: SettingsRepository, isFromSettings: Boolean = false) {
        try {
            val dialog = Dialog(context)
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            val view = LayoutInflater.from(context).inflate(R.layout.dialog_onboarding, null)
            dialog.setContentView(view)

            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            dialog.window?.setLayout(
                (context.resources.displayMetrics.widthPixels * 0.92).toInt(),
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT
            )
            dialog.setCancelable(true)

            val flipper = view.findViewById<ViewFlipper>(R.id.flipperOnboarding)
            val btnPrev = view.findViewById<MaterialButton>(R.id.btnGuidePrev)
            val btnNext = view.findViewById<MaterialButton>(R.id.btnGuideNext)
            val btnSkip = view.findViewById<TextView>(R.id.btnSkipOnboarding)
            val dots = listOf(
                view.findViewById<TextView>(R.id.dot0),
                view.findViewById<TextView>(R.id.dot1),
                view.findViewById<TextView>(R.id.dot2),
                view.findViewById<TextView>(R.id.dot3)
            )

            var currentStep = 0
            val totalSteps = 4

            fun updateUi() {
                btnPrev.visibility = if (currentStep == 0) View.INVISIBLE else View.VISIBLE
                btnNext.text = if (currentStep == totalSteps - 1) "ابدأ الآن بخشوع ✨" else "التالي"

                dots.forEachIndexed { index, dot ->
                    if (index == currentStep) {
                        dot.setBackgroundResource(R.drawable.bg_circle_indicator_green_soft)
                        dot.layoutParams.width = (12 * context.resources.displayMetrics.density).toInt()
                        dot.layoutParams.height = (12 * context.resources.displayMetrics.density).toInt()
                    } else {
                        dot.setBackgroundResource(R.drawable.bg_filled_circle)
                        dot.layoutParams.width = (8 * context.resources.displayMetrics.density).toInt()
                        dot.layoutParams.height = (8 * context.resources.displayMetrics.density).toInt()
                    }
                    dot.requestLayout()
                }
            }

            btnNext.setOnClickListener {
                if (currentStep < totalSteps - 1) {
                    currentStep++
                    flipper.showNext()
                    updateUi()
                } else {
                    settingsRepo.setHasSeenOnboarding(true)
                    dialog.dismiss()
                }
            }

            btnPrev.setOnClickListener {
                if (currentStep > 0) {
                    currentStep--
                    flipper.showPrevious()
                    updateUi()
                }
            }

            btnSkip.setOnClickListener {
                settingsRepo.setHasSeenOnboarding(true)
                dialog.dismiss()
            }

            dialog.setOnDismissListener {
                settingsRepo.setHasSeenOnboarding(true)
            }

            updateUi()
            dialog.show()
        } catch (e: Exception) {
            android.util.Log.e("OnboardingHelper", "Failed to show onboarding dialog: ${e.message}")
        }
    }
}
