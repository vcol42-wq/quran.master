package com.sabah.bikhushue

import android.content.Context
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

class HadithBookshelfAdapter(
    private val context: Context,
    private val books: MutableList<HadithBook>,
    private val prefs: SharedPreferences,
    private val onBookClick: (HadithBook) -> Unit
) : RecyclerView.Adapter<HadithBookshelfAdapter.BookViewHolder>() {

    fun updateBooks(newBooks: List<HadithBook>) {
        books.clear()
        books.addAll(newBooks)
        notifyDataSetChanged()
    }

    inner class BookViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cardBookVolume: MaterialCardView = view.findViewById(R.id.cardBookVolume)
        val cardInnerGoldFrame: MaterialCardView = view.findViewById(R.id.cardInnerGoldFrame)
        val vSpineGoldBand1: View = view.findViewById(R.id.vSpineGoldBand1)
        val vSpineGoldBand2: View = view.findViewById(R.id.vSpineGoldBand2)
        val vSpineGoldBand3: View = view.findViewById(R.id.vSpineGoldBand3)
        val tvShelfCategoryBadge: TextView = view.findViewById(R.id.tvShelfCategoryBadge)
        val tvActiveBookmarkFlag: TextView = view.findViewById(R.id.tvActiveBookmarkFlag)
        val cardVolumeMedallion: MaterialCardView = view.findViewById(R.id.cardVolumeMedallion)
        val tvVolumeMedallion: TextView = view.findViewById(R.id.tvVolumeMedallion)
        val tvShelfBookTitle: TextView = view.findViewById(R.id.tvShelfBookTitle)
        val tvShelfBookAuthor: TextView = view.findViewById(R.id.tvShelfBookAuthor)
        val tvShelfBookDesc: TextView = view.findViewById(R.id.tvShelfBookDesc)
        val tvShelfHadithCount: TextView = view.findViewById(R.id.tvShelfHadithCount)
        val tvShelfProgressPct: TextView = view.findViewById(R.id.tvShelfProgressPct)
        val pbShelfBookProgress: ProgressBar = view.findViewById(R.id.pbShelfBookProgress)
        val tvShelfProgressLabel: TextView = view.findViewById(R.id.tvShelfProgressLabel)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BookViewHolder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_hadith_book_shelf, parent, false)
        return BookViewHolder(v)
    }

    override fun onBindViewHolder(holder: BookViewHolder, position: Int) {
        val book = books[position]

        val spineColor = try {
            Color.parseColor(book.spineColorHex)
        } catch (_: Exception) {
            Color.parseColor("#1B4D3E")
        }
        val accentColor = try {
            Color.parseColor(book.spineAccentHex)
        } catch (_: Exception) {
            Color.parseColor("#D4AF37")
        }

        // Read saved progress for this book
        val lastGlobalBookId = prefs.getInt(FortiesHadithActivity.KEY_LAST_BOOK_ID, -1)
        val savedHadithNum = prefs.getInt("book_${book.id}_hadith_num", 0)
        val savedIndex = prefs.getInt("book_${book.id}_index", 0)
        val totalCount = book.length.coerceAtLeast(1)

        val hasProgress = savedHadithNum > 0 || savedIndex > 0
        val isLastActiveBook = (lastGlobalBookId == book.id) && hasProgress

        val progressPct = if (hasProgress) {
            val basePos = if (savedIndex > 0) savedIndex + 1 else savedHadithNum
            ((basePos.toFloat() / totalCount.toFloat()) * 100f).toInt().coerceIn(1, 100)
        } else {
            0
        }

        // Apply leather volume colors & golden border
        holder.cardBookVolume.setCardBackgroundColor(spineColor)
        holder.cardBookVolume.strokeColor = if (isLastActiveBook) Color.parseColor("#FFD700") else accentColor
        holder.cardBookVolume.strokeWidth = if (isLastActiveBook) {
            (2.4f * context.resources.displayMetrics.density).toInt()
        } else {
            (1.4f * context.resources.displayMetrics.density).toInt()
        }

        holder.vSpineGoldBand1.setBackgroundColor(accentColor)
        holder.vSpineGoldBand2.setBackgroundColor(accentColor)
        holder.vSpineGoldBand3.setBackgroundColor(accentColor)

        holder.cardVolumeMedallion.strokeColor = accentColor
        holder.tvVolumeMedallion.text = toArabicDigits(position + 1)
        holder.tvVolumeMedallion.setTextColor(accentColor)

        // Category & Active Bookmark Flag
        holder.tvShelfCategoryBadge.text = book.shortBadge.ifEmpty { book.categoryAr }
        if (isLastActiveBook) {
            holder.tvActiveBookmarkFlag.visibility = View.VISIBLE
            holder.tvActiveBookmarkFlag.text = "🔖 آخر قراءة"
            holder.tvActiveBookmarkFlag.setTextColor(Color.parseColor("#FFD700"))
        } else if (hasProgress) {
            holder.tvActiveBookmarkFlag.visibility = View.VISIBLE
            holder.tvActiveBookmarkFlag.text = "🔖 محفوظ"
            holder.tvActiveBookmarkFlag.setTextColor(Color.parseColor("#A7F3D0"))
        } else {
            holder.tvActiveBookmarkFlag.visibility = View.GONE
        }

        // Book Title, Author, Description
        holder.tvShelfBookTitle.text = book.titleAr
        holder.tvShelfBookAuthor.text = book.authorAr
        holder.tvShelfBookDesc.text = book.descriptionAr.ifEmpty { book.titleEn }

        // Hadith Count & Progress Bar
        holder.tvShelfHadithCount.text = "${toArabicDigits(book.length)} حديث"
        holder.pbShelfBookProgress.progress = progressPct
        holder.pbShelfBookProgress.progressTintList = ColorStateList.valueOf(
            if (isLastActiveBook) Color.parseColor("#FFD700") else Color.parseColor("#4ADE80")
        )

        if (hasProgress) {
            val displayNum = if (savedHadithNum > 0) savedHadithNum else (savedIndex + 1)
            holder.tvShelfProgressPct.visibility = View.VISIBLE
            holder.tvShelfProgressPct.text = "${toArabicDigits(progressPct)}٪"
            holder.tvShelfProgressLabel.text = "🔖 أكمل من الحديث ${toArabicDigits(displayNum)}"
            holder.tvShelfProgressLabel.setTextColor(Color.parseColor("#FFE082"))
        } else {
            holder.tvShelfProgressPct.visibility = View.GONE
            holder.tvShelfProgressLabel.text = "📖 افتح الكتاب للقراءة"
            holder.tvShelfProgressLabel.setTextColor(Color.WHITE)
        }

        holder.cardBookVolume.setOnClickListener {
            onBookClick(book)
        }
    }

    override fun getItemCount(): Int = books.size

    companion object {
        fun toArabicDigits(number: Int): String {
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
    }
}

