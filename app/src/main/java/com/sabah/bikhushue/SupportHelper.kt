package com.sabah.bikhushue

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView

/**
 * مكوّن مركزي لإدارة روابط نسخة سطح المكتب (Windows)
 * وقناة الدعم الفني والتحديثات عبر واتساب والتنزيل المباشر.
 */
object SupportHelper {

    /** رابط تطبيق سطح المكتب على متجر مايكروسوفت الرسمي */
    const val DESKTOP_STORE_URL = "https://apps.microsoft.com/detail/9N42JB717SKD?hl=ar&gl=IQ&ocid=pdpshare"

    /** رابط قناة الدعم الفني والتحديثات عبر واتساب */
    const val WHATSAPP_CHANNEL_URL = "https://whatsapp.com/channel/0029Vb9C7bs0QeaggKCbuI0J"

    /** رابط التنزيل المباشر لنسخة سطح المكتب */
    const val DESKTOP_DIRECT_DOWNLOAD_URL = "https://apps.microsoft.com/detail/9N42JB717SKD?hl=ar&gl=IQ&ocid=pdpshare"

    /**
     * فتح أي رابط خارجي بأمان داخل المتصفح أو التطبيق المختص
     */
    fun openUrl(context: Context, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "تعذر فتح الرابط، يرجى المحاولة لاحقاً", Toast.LENGTH_SHORT).show()
        }
    }

    /** فتح صفحة التطبيق في متجر مايكروسوفت */
    fun openDesktopStore(context: Context) {
        openUrl(context, DESKTOP_STORE_URL)
    }

    /** فتح قناة الدعم والتحديثات في واتساب */
    fun openWhatsAppChannel(context: Context) {
        openUrl(context, WHATSAPP_CHANNEL_URL)
    }

    /** فتح رابط التنزيل المباشر */
    fun openDirectDownload(context: Context) {
        openUrl(context, DESKTOP_DIRECT_DOWNLOAD_URL)
    }

    /**
     * عرض نافذة تعريفية راقية ومفصلة لنسخة سطح المكتب وقناة الدعم عبر واتساب
     */
    fun showDesktopAndSupportDialog(context: Context) {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 40, 48, 32)
            setBackgroundColor(Color.parseColor("#FAF8F5"))
        }

        // 1. أيقونة وعنوان رئيسي
        val headerLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val iconDesktop = ImageView(context).apply {
            setImageResource(R.drawable.ic_desktop_windows)
            setColorFilter(Color.parseColor("#2E5B42"))
            val size = (36 * context.resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                setMargins(0, 0, 24, 0)
            }
        }

        val tvTitle = TextView(context).apply {
            text = "سبح بخشوع - نسخة سطح المكتب 💻"
            textSize = 17f
            setTextColor(Color.parseColor("#2E5B42"))
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.RIGHT
        }

        headerLayout.addView(iconDesktop)
        headerLayout.addView(tvTitle)
        root.addView(headerLayout)

        // فاصل زخرفي
        val divider = View(context).apply {
            setBackgroundColor(Color.parseColor("#E0D5C1"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (1.5f * context.resources.displayMetrics.density).toInt()
            ).apply {
                setMargins(0, 24, 0, 24)
            }
        }
        root.addView(divider)

        // 2. النص التعريفي
        val tvDesc = TextView(context).apply {
            text = "«سبح بخشوع» متاح الآن لأجهزة الكمبيوتر ونظام Windows بواجهة عصرية مريحة للعين، تجمع المصحف الشريف بالرسم العثماني، التلاوات الصوتية لكبار القراء، الأذكار والأحاديث، ومواقيت الصلاة، والسبحة الذكية مع وضع الشاشة المصغرة المخصص للعمل والدراسة.\n\n✨ مجاني تماماً وبدون أي إعلانات أو قيود."
            textSize = 13.5f
            setTextColor(Color.parseColor("#3D2B1F"))
            setLineSpacing(6f, 1.2f)
            gravity = Gravity.RIGHT
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        root.addView(tvDesc)

        // مسافة
        val space = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 28)
        }
        root.addView(space)

        // 3. زر متجر مايكروسوفت
        val btnStore = MaterialButton(context).apply {
            text = "تثبيت من متجر مايكروسوفت (Microsoft Store) 🏪"
            textSize = 13f
            setBackgroundColor(Color.parseColor("#2E5B42"))
            setTextColor(Color.WHITE)
            cornerRadius = (10 * context.resources.displayMetrics.density).toInt()
            setIconResource(R.drawable.ic_desktop_windows)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconTint = android.content.res.ColorStateList.valueOf(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, 0, 16)
            }
        }
        root.addView(btnStore)

        // 4. زر التنزيل المباشر
        val btnDirect = MaterialButton(context).apply {
            text = "تنزيل نسخة الكمبيوتر (Windows) 📥"
            textSize = 13f
            setBackgroundColor(Color.parseColor("#1B6B46"))
            setTextColor(Color.WHITE)
            cornerRadius = (10 * context.resources.displayMetrics.density).toInt()
            setIconResource(R.drawable.ic_direct_download)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconTint = android.content.res.ColorStateList.valueOf(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, 0, 16)
            }
        }
        root.addView(btnDirect)

        // 5. زر قناة واتساب للدعم
        val btnWhatsapp = MaterialButton(context).apply {
            text = "قناة الدعم والتحديثات على واتساب (WhatsApp) 💬"
            textSize = 13f
            setBackgroundColor(Color.parseColor("#25D366"))
            setTextColor(Color.WHITE)
            cornerRadius = (10 * context.resources.displayMetrics.density).toInt()
            setIconResource(R.drawable.ic_whatsapp)
            iconGravity = MaterialButton.ICON_GRAVITY_TEXT_START
            iconTint = android.content.res.ColorStateList.valueOf(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(0, 0, 0, 8)
            }
        }
        root.addView(btnWhatsapp)

        val scrollView = ScrollView(context).apply {
            addView(root)
        }

        val dialog = AlertDialog.Builder(context)
            .setView(scrollView)
            .setPositiveButton("إغلاق", null)
            .create()

        btnStore.setOnClickListener {
            openDesktopStore(context)
            dialog.dismiss()
        }

        btnDirect.setOnClickListener {
            openDirectDownload(context)
            dialog.dismiss()
        }

        btnWhatsapp.setOnClickListener {
            openWhatsAppChannel(context)
            dialog.dismiss()
        }

        dialog.show()
    }
}
