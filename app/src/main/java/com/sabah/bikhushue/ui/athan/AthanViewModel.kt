package com.sabah.bikhushue.ui.athan

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sabah.bikhushue.data.repository.PrayerTimesRepository
import com.sabah.bikhushue.data.repository.SettingsRepository
import com.sabah.bikhushue.utils.AthanCloudManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AthanUiState(
    val schedule: PrayerTimesRepository.TodayPrayersSchedule? = null,
    val cityName: String = "الرياض",
    val regionName: String = "Asia/Riyadh",
    val latitude: Double = 24.7136,
    val longitude: Double = 46.6753,
    val selectedCalcMethodIndex: Int = 0,
    val jafariShowAsrIsha: Boolean = false,
    val isGlobalSoundEnabled: Boolean = true,
    val selectedRingtoneUri: String = "default",
    val selectedRingtoneTitle: String = "صوت الأذان الافتراضي (المدمج)",
    val gregorianDate: String = "",
    val hijriDate: String = "",
    val qiblaDegree: Double = 0.0,
    val isLoading: Boolean = false
)

class AthanViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository.getInstance(application)
    private val prayerRepo = PrayerTimesRepository.getInstance(application)

    private val _uiState = MutableStateFlow(AthanUiState())
    val uiState: StateFlow<AthanUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null

    init {
        loadData()
        startCountdownTicker()
    }

    fun loadData() {
        viewModelScope.launch {
            val settings = settingsRepo.getPrayerSettings()
            val schedule = prayerRepo.getTodayPrayersSchedule()
            val qibla = prayerRepo.getQiblaDirection(settings.latitude, settings.longitude)

            val isJafari = PrayerTimesRepository.isJafariMethod(settings.calcMethodIndex)
            val ringtoneTitle = when {
                isJafari && (settings.soundUri == AthanCloudManager.JAFARI_DEFAULT_URI || settings.soundUri == "default") ->
                    "أذان أباذر الحلواجي (الجعفري الافتراضي)"
                settings.soundUri == "default" ->
                    "صوت الأذان الافتراضي (المدمج)"
                else ->
                    settings.soundTitle.ifBlank { "نغمة مخصصة 🎵" }
            }

            _uiState.update { current ->
                current.copy(
                    schedule = schedule,
                    cityName = settings.cityName,
                    regionName = settings.regionName,
                    latitude = settings.latitude,
                    longitude = settings.longitude,
                    selectedCalcMethodIndex = settings.calcMethodIndex,
                    jafariShowAsrIsha = settings.jafariShowAsrIsha,
                    isGlobalSoundEnabled = settings.isSoundEnabled,
                    selectedRingtoneUri = settings.soundUri,
                    selectedRingtoneTitle = ringtoneTitle,
                    gregorianDate = schedule.gregorianDate,
                    hijriDate = schedule.hijriDate,
                    qiblaDegree = qibla,
                    isLoading = false
                )
            }
        }
    }

    private fun startCountdownTicker() {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                val currentSchedule = _uiState.value.schedule
                if (currentSchedule != null) {
                    val nextInfo = prayerRepo.getNextPrayerInfo()
                    _uiState.update { state ->
                        state.copy(
                            schedule = state.schedule?.copy(nextPrayer = nextInfo)
                        )
                    }
                }
            }
        }
    }

    fun updateLocation(latitude: Double, longitude: Double, cityName: String, regionName: String) {
        viewModelScope.launch {
            settingsRepo.saveLocation(latitude, longitude, cityName, regionName)
            prayerRepo.rescheduleAlarms()
            notifyWidgets()
            loadData()
        }
    }

    fun setCalculationMethod(index: Int) {
        viewModelScope.launch {
            settingsRepo.saveCalculationMethod(index)
            if (PrayerTimesRepository.isJafariMethod(index)) {
                val defaultJafari = AthanCloudManager.getDefaultJafariAthan()
                val ctx = getApplication<Application>()
                if (!AthanCloudManager.isDownloaded(ctx, defaultJafari)) {
                    AthanCloudManager.downloadSound(ctx, defaultJafari, onProgress = {}, onComplete = { _, _ -> })
                }
            }
            prayerRepo.rescheduleAlarms()
            notifyWidgets()
            loadData()
        }
    }

    fun setJafariShowAsrIsha(show: Boolean) {
        viewModelScope.launch {
            settingsRepo.saveJafariShowAsrIsha(show)
            prayerRepo.rescheduleAlarms()
            notifyWidgets()
            loadData()
        }
    }

    fun toggleGlobalSound(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.saveGlobalSoundEnabled(enabled)
            _uiState.update { it.copy(isGlobalSoundEnabled = enabled) }
            prayerRepo.rescheduleAlarms()
        }
    }

    fun togglePrayerSound(prayer: String, enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.savePrayerSoundEnabled(prayer, enabled)
            prayerRepo.rescheduleAlarms()
            loadData()
        }
    }

    fun adjustPrayerOffset(prayer: String, delta: Int) {
        viewModelScope.launch {
            val currentOffsets = settingsRepo.getPrayerSettings().prayerOffsets
            val current = currentOffsets[prayer] ?: 0
            val newOffset = current + delta
            settingsRepo.savePrayerOffset(prayer, newOffset)
            prayerRepo.rescheduleAlarms()
            notifyWidgets()
            loadData()
        }
    }

    fun setPrayerOffset(prayer: String, exactOffset: Int) {
        viewModelScope.launch {
            settingsRepo.savePrayerOffset(prayer, exactOffset)
            prayerRepo.rescheduleAlarms()
            notifyWidgets()
            loadData()
        }
    }

    private fun notifyWidgets() {
        try {
            val context = getApplication<Application>()
            val appWidgetManager = android.appwidget.AppWidgetManager.getInstance(context)
            val ids = appWidgetManager.getAppWidgetIds(android.content.ComponentName(context, com.sabah.bikhushue.PrayerWidgetProvider::class.java))
            val provider = com.sabah.bikhushue.PrayerWidgetProvider()
            for (id in ids) provider.updateAppWidget(context, appWidgetManager, id)
        } catch (_: Throwable) {}
    }

    fun setRingtone(uri: String, title: String) {
        viewModelScope.launch {
            settingsRepo.saveSoundUri(uri, title)
            _uiState.update {
                it.copy(
                    selectedRingtoneUri = uri,
                    selectedRingtoneTitle = title
                )
            }
            prayerRepo.rescheduleAlarms()
        }
    }

    override fun onCleared() {
        super.onCleared()
        countdownJob?.cancel()
    }
}
