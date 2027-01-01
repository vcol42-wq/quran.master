package com.sabah.bikhushue.utils

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.util.Log

/**
 * مشغل صوت تلاوة القرآن الكريم مع دعم كامل لشاشات السيارات (Android Car / Bluetooth):
 * - إدارة التركيز الصوتي (AudioFocus): إيقاف راديو/صوت السيارة تلقائياً عند التلاوة،
 *   وتخفيض الصوت عند توجيهات الخرائط، والإيقاف عند المكالمات.
 * - جلسة وسائط النظام (MediaSession): الاستجابة لأزرار المقود (تشغيل/إيقاف/التالي/السابق)
 *   وعرض اسم السورة والقارئ على شاشة السيارة.
 */
class QuranAudioPlayer(
    private val context: Context,
    private val onTrackPrepared: (sura: Int, aya: Int) -> Unit,
    private val onTrackCompleted: (sura: Int, aya: Int) -> Unit,
    private val onPlaybackStateChanged: (isPlaying: Boolean) -> Unit,
    private val onError: (sura: Int, aya: Int, error: String) -> Unit,
    private val onMediaNext: (() -> Unit)? = null,
    private val onMediaPrev: (() -> Unit)? = null,
    private val onMediaStop: (() -> Unit)? = null
) {

    private var mediaPlayer: MediaPlayer? = null
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var mediaSession: MediaSession? = null
    private var resumeOnFocusGain = false

    var currentSura: Int = -1
        private set
    var currentAya: Int = -1
        private set

    val isPlaying: Boolean
        get() = try { mediaPlayer?.isPlaying == true } catch (_: Exception) { false }

    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .build()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeOnFocusGain = false
                pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (isPlaying) {
                    resumeOnFocusGain = true
                    pause()
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                try { mediaPlayer?.setVolume(0.28f, 0.28f) } catch (_: Exception) {}
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                try { mediaPlayer?.setVolume(1.0f, 1.0f) } catch (_: Exception) {}
                if (resumeOnFocusGain) {
                    resumeOnFocusGain = false
                    resume()
                }
            }
        }
    }

    init {
        initMediaSession()
    }

    private fun initMediaSession() {
        try {
            mediaSession = MediaSession(context.applicationContext, "SabbehQuranAudio").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() {
                        resume()
                    }
                    override fun onPause() {
                        pause()
                    }
                    override fun onSkipToNext() {
                        onMediaNext?.invoke()
                    }
                    override fun onSkipToPrevious() {
                        onMediaPrev?.invoke()
                    }
                    override fun onStop() {
                        stop()
                        onMediaStop?.invoke()
                    }
                })
                isActive = true
            }
        } catch (e: Exception) {
            Log.w("QuranAudioPlayer", "MediaSession init skipped: ${e.message}")
        }
    }

    fun updateNowPlayingMetadata(title: String, reciterName: String) {
        try {
            mediaSession?.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, reciterName)
                    .putString(MediaMetadata.METADATA_KEY_ALBUM, "سبح بخشوع - المصحف الصوتي")
                    .build()
            )
        } catch (_: Exception) {}
    }

    private fun updateMediaPlaybackState(playing: Boolean) {
        try {
            val actions = PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or
                PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                PlaybackState.ACTION_STOP
            val stateCode = if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
            mediaSession?.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(actions)
                    .setState(stateCode, PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (playing) 1.0f else 0f)
                    .build()
            )
        } catch (_: Exception) {}
    }

    private fun requestAudioFocus(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(audioAttributes)
                    .setAcceptsDelayedFocusGain(true)
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build().also { focusRequest = it }
                audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (_: Exception) {
            true
        }
    }

    private fun abandonAudioFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(focusChangeListener)
            }
        } catch (_: Exception) {}
    }

    fun play(sura: Int, aya: Int, dataSource: String) {
        currentSura = sura
        currentAya = aya
        resumeOnFocusGain = false
        requestAudioFocus()
        mediaSession?.isActive = true

        try {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(audioAttributes)
                setDataSource(dataSource)
                prepareAsync()

                setOnPreparedListener { mp ->
                    mp.setVolume(1.0f, 1.0f)
                    mp.start()
                    updateMediaPlaybackState(true)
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
                    updateMediaPlaybackState(false)
                    onPlaybackStateChanged(false)
                    onError(currentSura, currentAya, errorMsg)
                    true
                }
            }
        } catch (e: Exception) {
            Log.e("QuranAudioPlayer", "Failed to start audio: ${e.message}", e)
            updateMediaPlaybackState(false)
            onError(currentSura, currentAya, e.message ?: "Unknown error")
        }
    }

    fun pause() {
        mediaPlayer?.let {
            if (it.isPlaying) {
                it.pause()
                updateMediaPlaybackState(false)
                onPlaybackStateChanged(false)
            }
        }
    }

    fun resume() {
        mediaPlayer?.let {
            if (!it.isPlaying) {
                requestAudioFocus()
                it.setVolume(1.0f, 1.0f)
                it.start()
                updateMediaPlaybackState(true)
                onPlaybackStateChanged(true)
            }
        }
    }

    fun stop() {
        resumeOnFocusGain = false
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
        currentSura = -1
        currentAya = -1
        abandonAudioFocus()
        updateMediaPlaybackState(false)
        onPlaybackStateChanged(false)
    }

    fun release() {
        stop()
        try {
            mediaSession?.isActive = false
            mediaSession?.release()
        } catch (_: Exception) {}
        mediaSession = null
    }
}
