package com.sabah.bikhushue

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.text.Html
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton

sealed class UnifiedSearchItem {
    data class QuranItem(
        val verse: VerseModel,
        val tajweedText: String,
        val position: Int
    ) : UnifiedSearchItem()

    data class HadithSearchItem(
        val hadith: HadithItem,
        val searchQuery: String
    ) : UnifiedSearchItem()
}

class SearchAdapter(
    private val results: List<UnifiedSearchItem>,
    private val onVerseAction: ((VerseModel, String) -> Unit)? = null,
    private val onVerseNavigate: ((Int, VerseModel) -> Unit)? = null,
    private val onHadithClick: ((HadithItem) -> Unit)? = null
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        const val VIEW_TYPE_QURAN = 0
        const val VIEW_TYPE_HADITH = 1
    }

    override fun getItemViewType(position: Int): Int {
        return when (results[position]) {
            is UnifiedSearchItem.QuranItem -> VIEW_TYPE_QURAN
            is UnifiedSearchItem.HadithSearchItem -> VIEW_TYPE_HADITH
        }
    }

    class QuranViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val suraInfo: TextView = view.findViewById(R.id.tvSearchSuraInfo)
        val verseText: TextView = view.findViewById(R.id.tvSearchVerseText)
        val tafseer: TextView = view.findViewById(R.id.tvSearchTafseer)
        val btnGemini: View = view.findViewById(R.id.btnSearchGemini)
        val btnAudio: View = view.findViewById(R.id.btnSearchPlayAudio)
    }

    class HadithViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvBookBadge: TextView = view.findViewById(R.id.tvHadithBookBadge)
        val tvChapter: TextView = view.findViewById(R.id.tvHadithChapter)
        val tvArabicText: TextView = view.findViewById(R.id.tvHadithArabicText)
        val btnCopy: MaterialButton = view.findViewById(R.id.btnCopyHadith)
        val btnOpen: MaterialButton = view.findViewById(R.id.btnOpenInEncyclopedia)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == VIEW_TYPE_HADITH) {
            val view = inflater.inflate(R.layout.item_search_hadith_result, parent, false)
            HadithViewHolder(view)
        } else {
            val view = inflater.inflate(R.layout.item_search_result, parent, false)
            QuranViewHolder(view)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = results[position]) {
            is UnifiedSearchItem.QuranItem -> {
                val qHolder = holder as QuranViewHolder
                val verse = item.verse
                qHolder.suraInfo.text = "سورة ${verse.suraName} - آية ${verse.aya}"
                val cleanText = verse.textTajweed.replace(Regex("color=['\"]?#[0-9a-fA-F]+['\"]?", RegexOption.IGNORE_CASE), "")
                qHolder.verseText.text = Html.fromHtml(cleanText, Html.FROM_HTML_MODE_LEGACY)
                qHolder.tafseer.text = verse.tafsirAr

                qHolder.btnGemini.setOnClickListener { onVerseAction?.invoke(verse, "gemini") }
                qHolder.btnAudio.setOnClickListener { onVerseAction?.invoke(verse, "audio") }
                qHolder.itemView.setOnClickListener { onVerseNavigate?.invoke(item.position, verse) }
            }
            is UnifiedSearchItem.HadithSearchItem -> {
                val hHolder = holder as HadithViewHolder
                val hadith = item.hadith
                val context = hHolder.itemView.context

                hHolder.tvBookBadge.text = "${hadith.bookName} • حديث ${hadith.hadithNumber}"
                if (hadith.chapterName.isNotEmpty()) {
                    hHolder.tvChapter.visibility = View.VISIBLE
                    hHolder.tvChapter.text = hadith.chapterName
                } else {
                    hHolder.tvChapter.visibility = View.GONE
                }

                // Highlight Arabic search query
                hHolder.tvArabicText.text = highlightHadithQuery(hadith.arabicText, item.searchQuery)

                hHolder.btnCopy.setOnClickListener {
                    val clip = ClipData.newPlainText("hadith", "${hadith.arabicText}\n[${hadith.bookName} - حديث رقم ${hadith.hadithNumber}]")
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(clip)
                    Toast.makeText(context, "تم نسخ الحديث الشريف 📋", Toast.LENGTH_SHORT).show()
                }

                hHolder.btnOpen.setOnClickListener {
                    onHadithClick?.invoke(hadith)
                }

                hHolder.itemView.setOnClickListener {
                    onHadithClick?.invoke(hadith)
                }
            }
        }
    }

    override fun getItemCount() = results.size

    private fun highlightHadithQuery(text: String, query: String): CharSequence {
        if (query.isBlank()) return text
        val spannable = SpannableString(text)
        val normalizedQuery = HadithDatabaseHelper.normalizeArabic(query)
        val tokens = normalizedQuery.split("\\s+".toRegex()).filter { it.length > 1 }
        val searchTokens = if (tokens.isNotEmpty()) tokens else listOf(normalizedQuery)

        val normalizedText = HadithDatabaseHelper.normalizeArabic(text)
        for (token in searchTokens) {
            var startIndex = normalizedText.indexOf(token)
            while (startIndex >= 0) {
                val endIndex = (startIndex + token.length).coerceAtMost(text.length)
                val safeStart = startIndex.coerceAtMost(text.length)
                spannable.setSpan(
                    BackgroundColorSpan(Color.parseColor("#FFE082")),
                    safeStart,
                    endIndex,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                startIndex = normalizedText.indexOf(token, startIndex + token.length)
            }
        }
        return spannable
    }
}
