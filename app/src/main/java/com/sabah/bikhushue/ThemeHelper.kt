package com.sabah.bikhushue

import android.app.Activity
import android.content.Context
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat

data class ThemeColors(
    val bg: Int,
    val txt: Int,
    val bar: Int,
    val cardBg: Int,
    val stroke: Int,
    val shadow: Int,
    val dropdownBg: Int,
    val isDark: Boolean
)

object ThemeHelper {
    fun getThemeColors(context: Context): ThemeColors {
        val prefs = AppPreferences.app(context)
        val bgHex = prefs.getString("bg_color", "#121212") ?: "#121212"
        val txtHex = prefs.getString("txt_color", "#212121") ?: "#212121"
        val barHex = prefs.getString("bar_color", "#F9F6F0") ?: "#F9F6F0"
        
        val isDark = when (bgHex) {
            "#121212", "#455A64", "#37474F", "#263238", "#581825", "#4A0E17", "#800020" -> true
            else -> false
        }

        val isLunar = bgHex == "#455A64" || bgHex == "#37474F" || bgHex == "#263238" || bgHex == "#D4CEC4"
        val isBurgundy = bgHex == "#581825" || bgHex == "#4A0E17" || bgHex == "#800020"
        
        // Define gradients/shades based on theme - High contrast cards distinct from screen background
        val cardBgHex = when {
            bgHex == "#121212" -> "#1E1E1E" // Night
            isBurgundy -> "#320810"         // Deep rich Burgundy card distinct from background
            isLunar -> "#1E282D"            // Deep Lunar slate card distinct from background
            bgHex == "#E0F2F1" -> "#E8F5E9" // Emerald light tint
            bgHex == "#E3F2FD" -> "#E1F5FE" // Sky Blue light tint
            bgHex == "#FFF0F5" || bgHex == "#FCE4EC" -> "#FCE4EC" // Pink light tint
            bgHex == "#FBF3F4" -> "#F8BBD0" // Crimson light tint
            else -> "#FFFFFF"               // Creamy / Default
        }

        val strokeHex = when {
            bgHex == "#121212" -> "#424242" // Night stroke
            isBurgundy -> "#D4AF37"         // Burgundy stroke (Rich Gold)
            isLunar -> "#78909C"            // Lunar stroke
            bgHex == "#E0F2F1" -> "#4DB6AC" // Emerald stroke
            bgHex == "#E3F2FD" -> "#64B5F6" // Sky Blue stroke
            bgHex == "#FFF0F5" || bgHex == "#FCE4EC" -> "#F06292" // Pink stroke
            bgHex == "#FBF3F4" -> "#C2185B" // Crimson stroke
            else -> "#C5A059"               // Creamy / Warm Gold stroke
        }

        val shadowHex = when {
            bgHex == "#121212" -> "#000000" // Night shadow
            isBurgundy -> "#180205"         // Burgundy shadow
            isLunar -> "#12181B"            // Lunar shadow
            bgHex == "#E0F2F1" -> "#80CBC4" // Emerald shadow
            bgHex == "#E3F2FD" -> "#90CAF9" // Sky Blue shadow
            bgHex == "#FFF0F5" || bgHex == "#FCE4EC" -> "#F48FB1" // Pink shadow
            bgHex == "#FBF3F4" -> "#D38C9B" // Crimson shadow
            else -> "#20C5A059"             // Creamy shadow
        }

        val dropdownBgHex = when {
            bgHex == "#121212" -> "#1E1E1E" // Night dark dropdown
            isBurgundy -> "#320810" // Burgundy dropdown
            isLunar -> "#1E282D" // Lunar dropdown
            else -> "#FFFFFF" // Force white for light themes
        }

        val textColorHex = when {
            isDark -> "#FFFFFF"
            else -> if (txtHex == "#212121" || txtHex.isEmpty()) "#2E5B42" else txtHex
        }

        fun safeParse(hex: String, fallback: String): Int {
            return try {
                Color.parseColor(hex)
            } catch (_: Exception) {
                Color.parseColor(fallback)
            }
        }

        return ThemeColors(
            bg = safeParse(bgHex, "#121212"),
            txt = safeParse(textColorHex, "#212121"),
            bar = safeParse(if (isDark) "#252525" else barHex, "#F9F6F0"),
            cardBg = safeParse(cardBgHex, "#FFFFFF"),
            stroke = safeParse(strokeHex, "#C5A059"),
            shadow = safeParse(shadowHex, "#20C5A059"),
            dropdownBg = safeParse(dropdownBgHex, "#FFFFFF"),
            isDark = isDark
        )
    }

    fun applySystemWindowsColors(activity: Activity, statusBarBgOverride: Int? = null) {
        val theme = getThemeColors(activity)
        val topBarBg = statusBarBgOverride ?: theme.bg
        val isLightTopBar = ColorUtils.calculateLuminance(topBarBg) > 0.45
        val isLightNavBar = !theme.isDark

        activity.window.decorView.setBackgroundColor(theme.bg)

        (activity as? ComponentActivity)?.let { comp ->
            try {
                comp.enableEdgeToEdge(
                    statusBarStyle = if (isLightTopBar) {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isLightNavBar) {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    }
                )
            } catch (_: Exception) {}
        }

        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.isAppearanceLightStatusBars = isLightTopBar
        controller.isAppearanceLightNavigationBars = isLightNavBar
    }
}
