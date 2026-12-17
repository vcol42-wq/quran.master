package com.sabah.bikhushue

import android.animation.ObjectAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

class FortiesHadithAdapter(
    private val context: Context,
    private var hadithList: MutableList<FortiesHadithItem>,
    private var arabicFontSizeSp: Float = 18.5f,
    private val onFavoriteToggle: (item: FortiesHadithItem, position: Int) -> Unit
) : RecyclerView.Adapter<FortiesHadithAdapter.HadithViewHolder>() {

    private val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vibratorManager.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    private fun performHapticFeedback() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(25)
            }
        } catch (_: Exception) {}
    }

    fun updateData(newList: List<FortiesHadithItem>) {
        hadithList.clear()
        hadithList.addAll(newList)
        notifyDataSetChanged()
    }

    fun setFontSize(sizeSp: Float) {
        arabicFontSizeSp = sizeSp
        notifyDataSetChanged()
    }

    inner class HadithViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cardHadithRoot: MaterialCardView = view.findViewById(R.id.cardHadithRoot)
        val cardHadithNumberBadge: MaterialCardView = view.findViewById(R.id.cardHadithNumberBadge)
        val tvHadithNumber: TextView = view.findViewById(R.id.tvHadithNumber)
        val cardBookBadge: MaterialCardView = view.findViewById(R.id.cardBookBadge)
        val tvBookTitle: TextView = view.findViewById(R.id.tvBookTitle)
        val vHeaderDivider: View = view.findViewById(R.id.vHeaderDivider)
        val tvHadithArabic: TextView = view.findViewById(R.id.tvHadithArabic)

        val btnToggleTranslation: LinearLayout = view.findViewById(R.id.btnToggleTranslation)
        val tvToggleTranslation: TextView = view.findViewById(R.id.tvToggleTranslation)
        val ivTranslationArrow: ImageView = view.findViewById(R.id.ivTranslationArrow)
        val llTranslationContainer: LinearLayout = view.findViewById(R.id.llTranslationContainer)
        val tvEnglishNarrator: TextView = view.findViewById(R.id.tvEnglishNarrator)
        val tvEnglishText: TextView = view.findViewById(R.id.tvEnglishText)

        val cardHadithReference: MaterialCardView = view.findViewById(R.id.cardHadithReference)
        val tvRefLabel: TextView = view.findViewById(R.id.tvRefLabel)
        val tvHadithReference: TextView = view.findViewById(R.id.tvHadithReference)

        val btnFavoriteHadith: ImageView = view.findViewById(R.id.btnFavoriteHadith)
        val btnCopyHadith: ImageView = view.findViewById(R.id.btnCopyHadith)
        val btnShareHadith: ImageView = view.findViewById(R.id.btnShareHadith)
        val tvBookAuthor: TextView = view.findViewById(R.id.tvBookAuthor)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HadithViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_forties_hadith, parent, false)
        return HadithViewHolder(view)
    }

    override fun onBindViewHolder(holder: HadithViewHolder, position: Int) {
        val item = hadithList[position]
        val theme = ThemeHelper.getThemeColors(context)

        // Card Colors
        holder.cardHadithRoot.setCardBackgroundColor(theme.cardBg)
        holder.cardHadithRoot.strokeColor = theme.stroke
        holder.vHeaderDivider.setBackgroundColor(theme.shadow)

        // Number Badge
        val badgeBg = if (theme.isDark) Color.parseColor("#2A3B32") else Color.parseColor("#15C5A059")
        val badgeTextColor = if (theme.isDark) Color.parseColor("#80CBC4") else Color.parseColor("#2E5B42")
        val badgeStroke = if (theme.isDark) Color.parseColor("#4DB6AC") else theme.stroke

        holder.cardHadithNumberBadge.setCardBackgroundColor(badgeBg)
        holder.cardHadithNumberBadge.strokeColor = badgeStroke
        holder.tvHadithNumber.text = "الحديث ${toArabicNumber(item.hadithNumber)}"
        holder.tvHadithNumber.setTextColor(badgeTextColor)

        // Book Badge
        holder.cardBookBadge.setCardBackgroundColor(if (theme.isDark) Color.parseColor("#25282A") else Color.parseColor("#0D8B7355"))
        holder.cardBookBadge.strokeColor = if (theme.isDark) Color.parseColor("#546E7A") else Color.parseColor("#8B7355")
        holder.tvBookTitle.text = item.bookTitle
        holder.tvBookTitle.setTextColor(if (theme.isDark) Color.parseColor("#B0BEC5") else Color.parseColor("#8B7355"))

        // Arabic Text & Font size
        holder.tvHadithArabic.setTextSize(TypedValue.COMPLEX_UNIT_SP, arabicFontSizeSp)
        holder.tvHadithArabic.text = item.arabicText
        holder.tvHadithArabic.setTextColor(if (theme.isDark) Color.WHITE else Color.parseColor("#1E1E1E"))

        // Author
        holder.tvBookAuthor.text = item.bookAuthor
        holder.tvBookAuthor.setTextColor(if (theme.isDark) Color.parseColor("#78909C") else Color.parseColor("#9E9E9E"))

        // Reference / Attribution Banner
        val refBg = if (theme.isDark) Color.parseColor("#1C2E24") else Color.parseColor("#0D2E5B42")
        val refStroke = if (theme.isDark) Color.parseColor("#386B52") else Color.parseColor("#302E5B42")
        val refLabelColor = if (theme.isDark) Color.parseColor("#80CBC4") else Color.parseColor("#2E5B42")
        val refTextColor = if (theme.isDark) Color.parseColor("#CFD8DC") else Color.parseColor("#3D2B1F")

        holder.cardHadithReference.setCardBackgroundColor(refBg)
        holder.cardHadithReference.strokeColor = refStroke
        holder.tvRefLabel.setTextColor(refLabelColor)
        holder.tvHadithReference.setTextColor(refTextColor)
        holder.tvHadithReference.text = item.getFormattedReference()

        // English Translation setup
        val hasEnglish = item.englishText.isNotEmpty()
        if (hasEnglish) {
            holder.btnToggleTranslation.visibility = View.VISIBLE
            holder.llTranslationContainer.visibility = if (item.isTranslationExpanded) View.VISIBLE else View.GONE
            holder.ivTranslationArrow.rotation = if (item.isTranslationExpanded) 90f else 270f

            if (item.englishNarrator.isNotEmpty()) {
                holder.tvEnglishNarrator.visibility = View.VISIBLE
                holder.tvEnglishNarrator.text = item.englishNarrator
            } else {
                holder.tvEnglishNarrator.visibility = View.GONE
            }
            holder.tvEnglishText.text = item.englishText

            val transColor = if (theme.isDark) Color.parseColor("#90A4AE") else Color.parseColor("#607D8B")
            holder.tvToggleTranslation.setTextColor(transColor)
            holder.ivTranslationArrow.setColorFilter(transColor)
            holder.tvEnglishText.setTextColor(if (theme.isDark) Color.parseColor("#ECEFF1") else Color.parseColor("#37474F"))
            holder.llTranslationContainer.setBackgroundColor(if (theme.isDark) Color.parseColor("#18000000") else Color.parseColor("#0A000000"))

            holder.btnToggleTranslation.setOnClickListener {
                item.isTranslationExpanded = !item.isTranslationExpanded
                val targetRotation = if (item.isTranslationExpanded) 90f else 270f
                ObjectAnimator.ofFloat(holder.ivTranslationArrow, "rotation", targetRotation).apply {
                    duration = 200
                    start()
                }
                holder.llTranslationContainer.visibility = if (item.isTranslationExpanded) View.VISIBLE else View.GONE
            }
        } else {
            holder.btnToggleTranslation.visibility = View.GONE
            holder.llTranslationContainer.visibility = View.GONE
        }

        // Action Buttons: Favorite
        updateFavoriteIcon(holder.btnFavoriteHadith, item.isFavorite, theme.stroke)
        holder.btnFavoriteHadith.setOnClickListener {
            performHapticFeedback()
            item.isFavorite = !item.isFavorite
            updateFavoriteIcon(holder.btnFavoriteHadith, item.isFavorite, theme.stroke)
            onFavoriteToggle(item, holder.bindingAdapterPosition)
            val msg = if (item.isFavorite) "تمت الإضافة للمفضلة ❤️" else "تم الحذف من المفضلة"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }

        // Action Buttons: Copy
        val actionIconColor = if (theme.isDark) Color.parseColor("#B0BEC5") else Color.parseColor("#8B7355")
        holder.btnCopyHadith.setColorFilter(actionIconColor)
        holder.btnShareHadith.setColorFilter(actionIconColor)

        holder.btnCopyHadith.setOnClickListener {
            performHapticFeedback()
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val formatted = buildString {
                append("« ").append(item.arabicText).append(" »\n\n")
                append("📌 المصدر والتخريج: ").append(item.getFormattedReference())
                if (item.englishText.isNotEmpty()) {
                    append("\n\n---\n")
                    if (item.englishNarrator.isNotEmpty()) append(item.englishNarrator).append("\n")
                    append(item.englishText)
                }
                append("\n\n(تطبيق سبّح بخشوع)")
            }
            val clip = ClipData.newPlainText("Hadith", formatted)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(context, "تم نسخ الحديث والتخريج 📋", Toast.LENGTH_SHORT).show()
        }

        // Action Buttons: Share
        holder.btnShareHadith.setOnClickListener {
            performHapticFeedback()
            val formatted = buildString {
                append("📜 « ").append(item.arabicText).append(" »\n\n")
                append("📌 المصدر والتخريج: ").append(item.getFormattedReference())
                if (item.englishText.isNotEmpty()) {
                    append("\n\n---\n")
                    if (item.englishNarrator.isNotEmpty()) append(item.englishNarrator).append("\n")
                    append(item.englishText)
                }
                append("\n\n✨ سبّح بخشوع ✨")
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, item.getFormattedReference())
                putExtra(Intent.EXTRA_TEXT, formatted)
            }
            context.startActivity(Intent.createChooser(intent, "مشاركة الحديث الشريف"))
        }
    }

    private fun updateFavoriteIcon(iv: ImageView, isFav: Boolean, defaultStroke: Int) {
        if (isFav) {
            iv.setImageResource(R.drawable.ic_favorite_filled)
            iv.setColorFilter(Color.parseColor("#E53935"))
        } else {
            iv.setImageResource(R.drawable.ic_favorite_border)
            iv.setColorFilter(defaultStroke)
        }
    }

    private fun toArabicNumber(number: Int): String {
        val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
        val sb = StringBuilder()
        for (ch in number.toString()) {
            if (ch.isDigit()) {
                sb.append(arabicDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    override fun getItemCount(): Int = hadithList.size
}
