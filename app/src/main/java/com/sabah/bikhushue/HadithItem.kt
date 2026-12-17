package com.sabah.bikhushue

data class HadithItem(
    val id: Int,
    val bookId: Int,
    val bookName: String,
    val bookAuthor: String,
    val chapterId: Int,
    val chapterName: String,
    val hadithNumber: Int,
    val arabicText: String,
    val arabicClean: String,
    val englishNarrator: String,
    val englishText: String,
    val referenceText: String,
    var isFavorite: Boolean = false,
    var isTranslationExpanded: Boolean = false
)
