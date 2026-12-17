package com.sabah.bikhushue

data class FortiesHadithItem(
    val id: Int,
    val bookId: Int,
    val bookTitle: String,
    val bookAuthor: String,
    val hadithNumber: Int,
    val arabicText: String,
    val englishNarrator: String,
    val englishText: String,
    val chapterName: String = "",
    val referenceText: String = "",
    var isFavorite: Boolean = false,
    var isTranslationExpanded: Boolean = false
) {
    fun getFormattedReference(): String {
        if (referenceText.isNotEmpty()) return referenceText
        val sb = StringBuilder(bookTitle)
        if (chapterName.isNotEmpty() && chapterName != bookTitle) {
            sb.append(" ✦ ").append(chapterName)
        }
        if (hadithNumber > 0) {
            sb.append(" ✦ حديث رقم: ").append(hadithNumber)
        }
        return sb.toString()
    }
}
