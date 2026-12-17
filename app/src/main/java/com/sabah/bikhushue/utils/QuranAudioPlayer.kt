package com.sabah.bikhushue.utils

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log

/**
 * مشغل صوت تلاوة القرآن الكريم لعزل عمليات MediaPlayer عن الأنشطة.
 */
class QuranAudioPlayer(
    private val onTrackPrepared: (sura: Int, aya: Int) -> Unit,
    private val onTrackCompleted: (sura: Int, aya: Int) -> Unit,
    private val onPlaybackStateChanged: (isPlaying: Boolean) -> Unit,
    private val onError: (sura: Int, aya: Int, error: String) -> Unit
) {

    private var mediaPlayer: MediaPlayer? = null
    var currentSura: Int = -1
        private set
    var currentAya: Int = -1
        private set

    val isPlaying: Boolean
        get() = mediaPlayer?.isPlaying == true

    fun play(sura: Int, aya: Int, dataSource: String) {
        currentSura = sura
        currentAya = aya

        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(dataSource)
                prepareAsync()

                setOnPreparedListener { mp ->
                    mp.start()
                    onTrackPrepared(currentSura, currentAya)
                    onPlaybackStateChanged(true)
                }

                setOnCompletionListener {
                    onPlaybackStateChanged(false)
                    onTrackCompleted(currentSura, currentAya)
                }

                setOnErrorListener { _, what, extra ->
                    val errorMsg = "Audio playback error: what=$what, extra=$extra"
                    Log.e("QuranAudioPlayer", errorMsg)
                    onPlaybackStateChanged(false)
                    onError(currentSura, currentAya, errorMsg)
                    true
                }
            }
        } catch (e: Exception) {
            Log.e("QuranAudioPlayer", "Failed to start audio: ${e.message}", e)
            onError(currentSura, currentAya, e.message ?: "Unknown error")
        }
    }

    fun pause() {
        mediaPlayer?.let {
            if (it.isPlaying) {
                it.pause()
                onPlaybackStateChanged(false)
            }
        }
    }

    fun resume() {
        mediaPlayer?.let {
            if (!it.isPlaying) {
                it.start()
                onPlaybackStateChanged(true)
            }
        }
    }

    fun stop() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
        currentSura = -1
        currentAya = -1
        onPlaybackStateChanged(false)
    }

    fun release() {
        stop()
    }
}
