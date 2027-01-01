package com.sabah.bikhushue.ui.quran

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sabah.bikhushue.ReviewMode
import com.sabah.bikhushue.SeparatorType
import com.sabah.bikhushue.VerseBlock
import com.sabah.bikhushue.VerseModel
import com.sabah.bikhushue.data.repository.QuranRepository
import com.sabah.bikhushue.data.repository.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

data class QuranUiState(
    val isLoading: Boolean = true,
    val blocks: List<VerseBlock> = emptyList(),
    val currentPosition: Int = 0,
    val currentOffset: Int = 0,
    val currentBlock: VerseBlock? = null,
    val reviewMode: ReviewMode = ReviewMode.NONE,
    val separatorType: SeparatorType = SeparatorType.PAGE,
    val showHizb: Boolean = false,
    val showManzil: Boolean = false,
    val translationLang: String = "none",
    val fontSize: Int = 22,
    val isTajweedEnabled: Boolean = true,
    // Bar & Info
    val currentSuraRukoo: Int = 1,
    val currentTotalRukoo: Int = 1,
    val sessionRukooCount: Int = 0,
    val sessionTimerText: String = "00:00:00",
    val rukooTimerText: String = "00:00",
    val isAutoScrolling: Boolean = false,
    val scrollSpeedDelay: Long = 20L,
    // Audio
    val highlightedSura: Int = -1,
    val highlightedAya: Int = -1,
    val isAudioPlaying: Boolean = false,
    val currentAudioTitle: String = ""
)

class QuranViewModel(application: Application) : AndroidViewModel(application) {

    private val quranRepo = QuranRepository.getInstance(application)
    private val settingsRepo = SettingsRepository.getInstance(application)

    private val _uiState = MutableStateFlow(QuranUiState())
    val uiState: StateFlow<QuranUiState> = _uiState.asStateFlow()

    private var sessionTimerJob: Job? = null
    private var sessionSeconds: Int = 0

    // نقطة الأساس الثابتة للعدد الكلي عند فتح المصحف لحساب ركوعات الجلسة رياضياً:
    // ركوعات الجلسة = (العدد الكلي الحالي - نقطة الأساس)
    private var sessionStartTotalRukoo: Int = -1
    private var currentActiveVerse: VerseModel? = null

    init {
        loadQuranData()
        startSessionTimer()
    }

    fun loadQuranData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val blocks = quranRepo.getProcessedVerseBlocks()
            val (savedPage, savedOffset) = quranRepo.getLastPosition()
            val reviewMode = quranRepo.getReviewMode()
            val qSettings = quranRepo.getQuranSettings()

            val targetPos = if (savedPage < blocks.size) savedPage else 0
            val targetBlock = if (blocks.isNotEmpty()) blocks[targetPos] else null
            val sepType = SeparatorType.fromString(qSettings.separatorType)

            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    blocks = blocks,
                    currentPosition = targetPos,
                    currentOffset = savedOffset,
                    currentBlock = targetBlock,
                    reviewMode = reviewMode,
                    separatorType = sepType,
                    showHizb = qSettings.showHizb,
                    showManzil = qSettings.showManzil,
                    translationLang = qSettings.translationLang,
                    fontSize = qSettings.fontSize,
                    isTajweedEnabled = qSettings.isTajweedEnabled
                )
            }

            val initialVerse = targetBlock?.verses?.firstOrNull()
            if (initialVerse != null) {
                updateRukooForVerse(initialVerse, resetSessionBase = true)
            }
        }
    }

    fun refreshSettings() {
        val qSettings = settingsRepo.getQuranSettings()
        val reviewMode = quranRepo.getReviewMode()
        val newSepType = SeparatorType.fromString(qSettings.separatorType)
        val oldSepType = _uiState.value.separatorType

        _uiState.update { current ->
            current.copy(
                reviewMode = reviewMode,
                separatorType = newSepType,
                showHizb = qSettings.showHizb,
                showManzil = qSettings.showManzil,
                translationLang = qSettings.translationLang,
                fontSize = qSettings.fontSize,
                isTajweedEnabled = qSettings.isTajweedEnabled
            )
        }

        // عند تبديل نوع الركوع (ختمة 29 ↔ ختمة 30) نعيد قراءة الرقم الثابت للآية الحالية فوراً
        val activeVerse = currentActiveVerse ?: _uiState.value.currentBlock?.verses?.firstOrNull()
        if (activeVerse != null && newSepType != oldSepType) {
            val (rukuInSura, totalRuku) = extractRukooFromDb(activeVerse, newSepType)
            val prevSessionCount = _uiState.value.sessionRukooCount
            sessionStartTotalRukoo = totalRuku - prevSessionCount
            _uiState.update {
                it.copy(
                    currentSuraRukoo = rukuInSura,
                    currentTotalRukoo = totalRuku
                )
            }
        }
    }

    fun onScrolled(position: Int, offset: Int, visibleVerse: VerseModel? = null, saveToDisk: Boolean = false) {
        val blocks = _uiState.value.blocks
        if (position in blocks.indices) {
            val block = blocks[position]
            val cur = _uiState.value
            if (cur.currentPosition != position || cur.currentOffset != offset || cur.currentBlock !== block) {
                _uiState.update {
                    it.copy(
                        currentPosition = position,
                        currentOffset = offset,
                        currentBlock = block
                    )
                }
            }
            if (saveToDisk) {
                quranRepo.saveLastPosition(position, offset)
            }
            val targetVerse = visibleVerse ?: block.verses.firstOrNull()
            if (targetVerse != null && targetVerse.id != currentActiveVerse?.id) {
                updateRukooForVerse(targetVerse, resetSessionBase = false)
            }
        }
    }

    fun saveCurrentPositionNow() {
        val cur = _uiState.value
        if (cur.blocks.isNotEmpty() && cur.currentPosition in cur.blocks.indices) {
            quranRepo.saveLastPosition(cur.currentPosition, cur.currentOffset)
        }
    }

    /**
     * يُستدعى عند فتح المصحف على موضع محفوظ أو عند الانتقال المباشر إلى آية محددة من البحث أو الفهرس:
     * يضبط عداد السورة والعدد الكلي مباشرة من قاعدة البيانات للآية المفتوحة،
     * ويثبت نقطة الأساس بحيث يبدأ عداد الجلسة من 0 عند الفتح (أو يحافظ على رصيد الجلسة عند الانتقال اليدوي).
     */
    fun onVerseOpenedOrJumped(position: Int, offset: Int, verse: VerseModel?, isInitialOpen: Boolean = false) {
        val blocks = _uiState.value.blocks
        if (position in blocks.indices) {
            val block = blocks[position]
            val targetVerse = verse ?: block.verses.firstOrNull() ?: return
            _uiState.update {
                it.copy(
                    currentPosition = position,
                    currentOffset = offset,
                    currentBlock = block
                )
            }
            if (isInitialOpen) {
                updateRukooForVerse(targetVerse, resetSessionBase = true)
            } else {
                val (rukuInSura, totalRuku) = extractRukooFromDb(targetVerse, _uiState.value.separatorType)
                currentActiveVerse = targetVerse
                sessionStartTotalRukoo = totalRuku - _uiState.value.sessionRukooCount
                _uiState.update {
                    it.copy(
                        currentSuraRukoo = rukuInSura,
                        currentTotalRukoo = totalRuku
                    )
                }
            }
        }
    }

    private fun extractRukooFromDb(verse: VerseModel, sepType: SeparatorType): Pair<Int, Int> {
        return if (sepType == SeparatorType.RUKOO_KHATMA_30) {
            val suraRuku = verse.shRukuSuraNumber.takeIf { it > 0 } ?: 1
            val totalRuku = verse.shRukuTotalNumber.takeIf { it > 0 } ?: 1
            Pair(suraRuku, totalRuku)
        } else {
            val suraRuku = verse.arRukuSuraNumber.takeIf { it > 0 } ?: 1
            val totalRuku = verse.arRukuTotalNumber.takeIf { it > 0 } ?: 1
            Pair(suraRuku, totalRuku)
        }
    }

    private fun updateRukooForVerse(verse: VerseModel, resetSessionBase: Boolean) {
        currentActiveVerse = verse
        val (rukuInSura, totalRuku) = extractRukooFromDb(verse, _uiState.value.separatorType)

        if (resetSessionBase || sessionStartTotalRukoo == -1) {
            sessionStartTotalRukoo = totalRuku
        }

        // صيغة رياضية تعتمد حصراً على العدد الكلي الثابت من قاعدة البيانات:
        // عند الفتح يكون (totalRuku - sessionStartTotalRukoo = 0) ومع كل زيادة رقم في الكلي تزيد ركعة الجلسة
        val sessionCount = (totalRuku - sessionStartTotalRukoo).coerceAtLeast(0)

        _uiState.update {
            it.copy(
                currentSuraRukoo = rukuInSura,
                currentTotalRukoo = totalRuku,
                sessionRukooCount = sessionCount
            )
        }
    }

    fun setReviewMode(mode: ReviewMode) {
        quranRepo.saveReviewMode(mode)
        _uiState.update { it.copy(reviewMode = mode) }
    }

    fun setSeparatorType(type: SeparatorType) {
        settingsRepo.saveSeparatorType(type.name)
        _uiState.update { it.copy(separatorType = type) }
    }

    fun setFontSize(size: Int) {
        settingsRepo.saveFontSize(size)
        _uiState.update { it.copy(fontSize = size) }
    }

    fun setAutoScrolling(autoScroll: Boolean, speedDelay: Long? = null) {
        _uiState.update {
            it.copy(
                isAutoScrolling = autoScroll,
                scrollSpeedDelay = speedDelay ?: it.scrollSpeedDelay
            )
        }
    }

    fun setAudioHighlight(sura: Int, aya: Int, isPlaying: Boolean) {
        val title = if (sura > 0 && aya > 0) "سورة $sura - آية $aya" else ""
        _uiState.update {
            it.copy(
                highlightedSura = sura,
                highlightedAya = aya,
                isAudioPlaying = isPlaying,
                currentAudioTitle = title
            )
        }
    }

    private fun startSessionTimer() {
        sessionTimerJob?.cancel()
        sessionTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                sessionSeconds++
                val hrs = sessionSeconds / 3600
                val mins = (sessionSeconds % 3600) / 60
                val secs = sessionSeconds % 60
                val formatted = String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
                _uiState.update { it.copy(sessionTimerText = formatted) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        sessionTimerJob?.cancel()
    }
}
