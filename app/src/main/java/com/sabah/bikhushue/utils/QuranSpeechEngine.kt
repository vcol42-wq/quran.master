package com.sabah.bikhushue.utils

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import java.util.Locale

/**
 * محرك التعرف على الصوت المخصص لتسميع القرآن الكريم
 * مع كتم أصوات تنبيهات النظام المزعجة ومنع القفز العشوائي بين الآيات
 */
class QuranSpeechEngine(
    private val context: Context,
    private val onSpeechReady: () -> Unit,
    private val onSpeechVolumeChanged: (rmsDb: Float) -> Unit,
    private val onSpeechRecognized: (spokenText: String) -> Unit,
    private val onWordsMatched: (matchedCount: Int, totalWords: Int, isCompleted: Boolean) -> Unit,
    private val onError: (errorMsg: String) -> Unit
) {

    private var speechRecognizer: SpeechRecognizer? = null
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isListening = false
    private var isPaused = false
    private var isAyahCompleted = false

    private var targetVerseWords: List<String> = emptyList()
    var currentMatchedCount: Int = 0
        private set

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    init {
        initSpeechRecognizer()
    }

    private fun muteSystemBeep() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                audioManager?.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0)
                audioManager?.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_MUTE, 0)
            } else {
                @Suppress("DEPRECATION")
                audioManager?.setStreamMute(AudioManager.STREAM_SYSTEM, true)
                @Suppress("DEPRECATION")
                audioManager?.setStreamMute(AudioManager.STREAM_NOTIFICATION, true)
            }
        } catch (_: Exception) {}
    }

    private fun unmuteSystemBeep() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                audioManager?.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0)
                audioManager?.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_UNMUTE, 0)
            } else {
                @Suppress("DEPRECATION")
                audioManager?.setStreamMute(AudioManager.STREAM_SYSTEM, false)
                @Suppress("DEPRECATION")
                audioManager?.setStreamMute(AudioManager.STREAM_NOTIFICATION, false)
            }
        } catch (_: Exception) {}
    }

    private fun initSpeechRecognizer() {
        if (!isAvailable) {
            Log.w("QuranSpeechEngine", "SpeechRecognizer not available on this device")
            return
        }

        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        if (isListening && !isPaused && !isAyahCompleted) {
                            onSpeechReady()
                        }
                    }

                    override fun onBeginningOfSpeech() {
                        unmuteSystemBeep()
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        if (isListening && !isPaused && !isAyahCompleted) {
                            onSpeechVolumeChanged(rmsdB)
                        }
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        if (isListening && !isPaused && !isAyahCompleted) {
                            restartListeningDelayed()
                        }
                    }

                    override fun onError(error: Int) {
                        unmuteSystemBeep()
                        if (isListening && !isPaused && !isAyahCompleted) {
                            restartListeningDelayed()
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        unmuteSystemBeep()
                        processRecognitionBundle(results)
                        if (isListening && !isPaused && !isAyahCompleted) {
                            restartListeningDelayed()
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        processRecognitionBundle(partialResults)
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }
        } catch (e: Exception) {
            Log.e("QuranSpeechEngine", "Failed to init SpeechRecognizer: ${e.message}", e)
        }
    }

    private fun extractMatches(bundle: Bundle?): List<String> {
        if (bundle == null) return emptyList()
        val results = mutableListOf<String>()
        bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.let { results.addAll(it) }
        bundle.getStringArrayList("android.speech.extra.UNSTABLE_TEXT")?.let { results.addAll(it) }
        bundle.getString("android.speech.extra.UNSTABLE_TEXT")?.let { if (it.isNotBlank()) results.add(it) }
        bundle.getStringArrayList("results_recognition")?.let { results.addAll(it) }
        bundle.getStringArrayList("android.speech.extra.PARTIAL_RESULTS")?.let { results.addAll(it) }
        return results.filter { it.isNotBlank() }.distinct()
    }

    private fun processRecognitionBundle(bundle: Bundle?) {
        if (isAyahCompleted || !isListening || isPaused) return

        val matches = extractMatches(bundle)
        if (matches.isNotEmpty()) {
            val primary = matches.first()
            onSpeechRecognized(primary)

            if (targetVerseWords.isNotEmpty()) {
                var bestMatched = currentMatchedCount
                for (spoken in matches) {
                    val m = QuranTextMatcher.matchWordsTolerant(targetVerseWords, spoken, currentMatchedCount)
                    if (m > bestMatched) {
                        bestMatched = m
                    }
                }
                if (bestMatched > currentMatchedCount) {
                    currentMatchedCount = bestMatched
                }
                val isCompleted = currentMatchedCount >= targetVerseWords.size && targetVerseWords.isNotEmpty()
                if (isCompleted) {
                    isAyahCompleted = true
                    isListening = false
                    mainHandler.removeCallbacksAndMessages("RESTART_SPEECH")
                    try {
                        speechRecognizer?.stopListening()
                    } catch (_: Exception) {}
                }
                onWordsMatched(currentMatchedCount, targetVerseWords.size, isCompleted)
            }
        }
    }

    fun startListening(verseWords: List<String>, initialMatchedCount: Int = 0) {
        targetVerseWords = verseWords
        currentMatchedCount = initialMatchedCount
        isListening = true
        isPaused = false
        isAyahCompleted = false
        startInternal()
    }

    fun resetMatchedCount() {
        currentMatchedCount = 0
        isAyahCompleted = false
    }

    private fun startInternal() {
        if (!isListening || isPaused || isAyahCompleted) return

        mainHandler.post {
            try {
                if (speechRecognizer == null) {
                    initSpeechRecognizer()
                }

                muteSystemBeep()

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-SA")
                    putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", arrayOf("ar", "ar-EG", "ar-AE", "ar-JO"))
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra("android.speech.extra.DICTATION_MODE", true)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 600L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 500L)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                }

                speechRecognizer?.startListening(intent)
            } catch (e: Exception) {
                unmuteSystemBeep()
                Log.e("QuranSpeechEngine", "Error starting speech listening: ${e.message}")
                onError(e.message ?: "فشل بدء الاستماع الصوتي")
            }
        }
    }

    private fun restartListeningDelayed() {
        if (!isListening || isPaused || isAyahCompleted) return
        mainHandler.removeCallbacksAndMessages("RESTART_SPEECH")
        mainHandler.postAtTime({
            if (isListening && !isPaused && !isAyahCompleted) {
                startInternal()
            }
        }, "RESTART_SPEECH", android.os.SystemClock.uptimeMillis() + 600)
    }

    fun pause() {
        isPaused = true
        mainHandler.removeCallbacksAndMessages("RESTART_SPEECH")
        unmuteSystemBeep()
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {}
    }

    fun resume() {
        if (isListening && !isAyahCompleted) {
            isPaused = false
            startInternal()
        }
    }

    fun stop() {
        isListening = false
        isPaused = false
        isAyahCompleted = false
        mainHandler.removeCallbacksAndMessages("RESTART_SPEECH")
        unmuteSystemBeep()
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (_: Exception) {}
    }

    fun destroy() {
        stop()
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {}
        speechRecognizer = null
    }
}
