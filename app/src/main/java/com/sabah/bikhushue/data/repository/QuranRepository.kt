package com.sabah.bikhushue.data.repository

import android.content.Context
import com.sabah.bikhushue.DatabaseHelper
import com.sabah.bikhushue.ReviewMode
import com.sabah.bikhushue.VerseBlock
import com.sabah.bikhushue.VerseModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * مستودع إدارة بيانات المصحف الشريف والبحث وتجزئة الصفحات والركوعات.
 */
class QuranRepository(private val context: Context) {

    private val settingsRepo = SettingsRepository.getInstance(context)
    @Volatile private var cachedVerses: List<VerseModel>? = null
    @Volatile private var cachedBlocks: ArrayList<VerseBlock>? = null
    @Volatile private var cachedSuraNames: Map<Int, String>? = null

    fun clearMemoryCache() {
        cachedVerses = null
        cachedBlocks = null
        cachedSuraNames = null
    }

    companion object {
        @Volatile
        private var INSTANCE: QuranRepository? = null

        fun getInstance(context: Context): QuranRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: QuranRepository(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun clearMemoryCacheIfInitialized() {
            INSTANCE?.clearMemoryCache()
        }

        fun removeTashkeel(text: String): String {
            return text.replace(Regex("<[^>]*>"), "")
                .replace(Regex("\\[[^\\]]*\\]"), "")
                .replace(Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED]"), "")
                .replace(Regex("[أإآٱ]"), "ا")
                .replace("ة", "ه")
                .replace("ى", "ي")
        }
    }

    suspend fun getProcessedVerseBlocks(): ArrayList<VerseBlock> = withContext(Dispatchers.IO) {
        cachedBlocks?.let { return@withContext it }

        val dbHelper = DatabaseHelper(context)
        dbHelper.checkAndCopyDatabase()
        val verses = dbHelper.getAllQuranVerses()
        val suraNames = dbHelper.getSuraNames()

        cachedVerses = verses
        cachedSuraNames = suraNames

        val blocks = groupVersesByPage(verses, suraNames)
        cachedBlocks = blocks
        blocks
    }

    suspend fun getAllVerses(): List<VerseModel> = withContext(Dispatchers.IO) {
        cachedVerses?.let { return@withContext it }
        val dbHelper = DatabaseHelper(context)
        dbHelper.checkAndCopyDatabase()
        val verses = dbHelper.getAllQuranVerses()
        cachedVerses = verses
        verses
    }

    suspend fun getSuraNames(): Map<Int, String> = withContext(Dispatchers.IO) {
        cachedSuraNames?.let { return@withContext it }
        val dbHelper = DatabaseHelper(context)
        val names = dbHelper.getSuraNames()
        cachedSuraNames = names
        names
    }

    private fun groupVersesByPage(verses: List<VerseModel>, suraNames: Map<Int, String>): ArrayList<VerseBlock> {
        val blocks = ArrayList<VerseBlock>()
        for (v in verses) {
            v.suraName = suraNames[v.sura] ?: "سورة ${v.sura}"
        }

        var currentBlockVerses = ArrayList<VerseModel>()
        var currentBlockPage = if (verses.isNotEmpty()) verses[0].page else -1

        for (v in verses) {
            val isNewSura = (v.sura != 1 && v.aya == 1) || (v.sura == 1 && v.aya == 2)

            if (v.page != currentBlockPage || isNewSura) {
                if (currentBlockVerses.isNotEmpty()) {
                    val firstV = currentBlockVerses[0]
                    val showH = (firstV.sura != 1 && firstV.aya == 1) || (firstV.sura == 1 && firstV.aya == 2)
                    blocks.add(VerseBlock(ArrayList(currentBlockVerses), currentBlockPage, firstV.juz, firstV.sura, firstV.suraName, showH))
                }
                currentBlockPage = v.page
                currentBlockVerses = ArrayList()
            }
            currentBlockVerses.add(v)
        }

        if (currentBlockVerses.isNotEmpty()) {
            val firstV = currentBlockVerses[0]
            val showH = (firstV.sura != 1 && firstV.aya == 1) || (firstV.sura == 1 && firstV.aya == 2)
            blocks.add(VerseBlock(ArrayList(currentBlockVerses), currentBlockPage, firstV.juz, firstV.sura, firstV.suraName, showH))
        }
        return blocks
    }

    suspend fun search(query: String, searchType: Int): List<VerseModel> = withContext(Dispatchers.IO) {
        val verses = getAllVerses()
        val cleanQuery = removeTashkeel(query.trim())
        if (cleanQuery.isEmpty()) return@withContext emptyList()

        when (searchType) {
            0 -> { // بحث في نص القرآن
                verses.filter { verse ->
                    val cleanVerse = if (verse.textClean.isNotEmpty()) verse.textClean else removeTashkeel(verse.textTajweed)
                    cleanVerse.contains(cleanQuery, ignoreCase = true)
                }
            }
            1 -> { // بحث في التفسير
                verses.filter { verse ->
                    removeTashkeel(verse.tafsirAr).contains(cleanQuery, ignoreCase = true)
                }
            }
            2 -> { // بحث في أسباب النزول
                verses.filter { verse ->
                    verse.asbabNuzul.isNotEmpty() && removeTashkeel(verse.asbabNuzul).contains(cleanQuery, ignoreCase = true)
                }
            }
            else -> emptyList()
        }
    }

    fun saveLastPosition(page: Int, offset: Int) {
        settingsRepo.saveLastReadingPosition(page, offset)
    }

    fun getLastPosition(): Pair<Int, Int> {
        val qSettings = settingsRepo.getQuranSettings()
        return Pair(qSettings.lastPage, qSettings.lastOffset)
    }

    fun saveReviewMode(mode: ReviewMode) {
        val modeInt = when (mode) {
            ReviewMode.HIFZ -> 1
            ReviewMode.CONSOLIDATION -> 2
            ReviewMode.RECITATION_VISIBLE -> 3
            ReviewMode.RECITATION_HIDDEN -> 4
            ReviewMode.MEMORIZATION_TUTOR -> 5
            ReviewMode.NONE -> 0
        }
        settingsRepo.saveReviewMode(modeInt)
    }

    fun getReviewMode(): ReviewMode {
        return when (settingsRepo.getQuranSettings().reviewMode) {
            1 -> ReviewMode.HIFZ
            2 -> ReviewMode.CONSOLIDATION
            3 -> ReviewMode.RECITATION_VISIBLE
            4 -> ReviewMode.RECITATION_HIDDEN
            5 -> ReviewMode.MEMORIZATION_TUTOR
            else -> ReviewMode.NONE
        }
    }

    fun getQuranSettings(): SettingsRepository.QuranSettings = settingsRepo.getQuranSettings()
}
