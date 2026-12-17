package com.sabah.bikhushue

import android.content.Intent
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.card.MaterialCardView

object BottomBarHelper {

    fun setupBottomBar(
        activity: AppCompatActivity,
        searchAction: (() -> Unit)? = null,
        assistantAction: (() -> Unit)? = null,
        onThemeChanged: (() -> Unit)? = null,
        onTajweedChanged: ((Boolean) -> Unit)? = null
    ) {
        val bottomBarLayout = activity.findViewById<MaterialCardView>(R.id.bottomBarLayout) ?: return
        val btnHome = activity.findViewById<ImageView>(R.id.btnHome)
        val btnSearch = activity.findViewById<ImageView>(R.id.btnSearch)
        val btnAssistant = activity.findViewById<ImageView>(R.id.btnAssistant)
        val btnSettings = activity.findViewById<ImageView>(R.id.btnSettings)
        
        val theme = ThemeHelper.getThemeColors(activity)
        val barColorInt = theme.bar
        val txtColorInt = theme.txt
        val subtleBorder = theme.shadow

        bottomBarLayout.setCardBackgroundColor(barColorInt)
        bottomBarLayout.strokeColor = subtleBorder
        bottomBarLayout.strokeWidth = 1
        
        activity.findViewById<View>(R.id.bottomBarInnerLayout)?.setBackgroundColor(Color.TRANSPARENT)

        btnHome?.setColorFilter(txtColorInt)
        btnSearch?.setColorFilter(txtColorInt)
        btnAssistant?.setColorFilter(txtColorInt)
        btnSettings?.setColorFilter(txtColorInt)

        // Handle System Navigation Bar Insets so bottom bar is never covered by phone gesture / navigation bar
        ViewCompat.setOnApplyWindowInsetsListener(bottomBarLayout) { v, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val lp = v.layoutParams as? ViewGroup.MarginLayoutParams
            if (lp != null) {
                val baseMargin = (16 * v.resources.displayMetrics.density).toInt()
                lp.bottomMargin = baseMargin + navBars.bottom
                v.layoutParams = lp
            }
            insets
        }

        btnHome?.setOnClickListener { 
            when (activity) {
                is HomeActivity -> {
                    val scrollView = activity.findViewById<android.widget.ScrollView>(R.id.expScrollView)
                        ?: activity.findViewById<android.widget.ScrollView>(R.id.homeScrollView)
                    scrollView?.smoothScrollTo(0, 0)
                }
                else -> {
                    if (activity.isTaskRoot) {
                        val intent = Intent(activity, HomeActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        activity.startActivity(intent)
                        activity.finish()
                    } else {
                        activity.finish()
                    }
                }
            }
        }
        
        btnSearch?.setOnClickListener {
            if (searchAction != null) {
                searchAction.invoke()
            } else {
                GlobalSearchHelper.show(activity)
            }
        }
        
        btnAssistant?.setOnClickListener {
            if (assistantAction != null) {
                assistantAction.invoke()
            } else {
                activity.startActivity(Intent(activity, AssistantActivity::class.java))
            }
        }
        
        btnSettings?.setOnClickListener {
            SettingsHelper.showSettingsDialog(activity, onThemeChanged = onThemeChanged ?: {
                activity.recreate()
            }, onTajweedChanged = onTajweedChanged)
        }
    }
}
