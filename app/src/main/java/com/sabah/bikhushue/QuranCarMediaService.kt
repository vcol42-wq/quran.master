package com.sabah.bikhushue

import android.media.MediaDescription
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.service.media.MediaBrowserService
import com.sabah.bikhushue.utils.QuranAudioManager
import com.sabah.bikhushue.utils.QuranAudioPlayer

/**
 * خدمة Android Auto الرسمية (MediaBrowserService):
 * تتيح تشغيل القرآن الصوتي أوفلاين من هاتف المستخدم مباشرة على شاشة السيارة (Android Auto)
 * بمساحة 0 MB على شاشة السيارة نفسها، مع دعم أزرار المقود وتصفح القراء والسور المنزّلة.
 */
class QuranCarMediaService : MediaBrowserService() {

    companion object {
        private const val ROOT_ID = "sabbeh_root"
        private const val NODE_CAR_PACK = "node_car_pack"
        private const val NODE_JUZ_AMMA = "node_juz_amma"
        private const val NODE_RECITERS = "node_reciters"
        private const val PREFIX_RECITER = "reciter:"
        private const val PREFIX_SURAH = "surah:"
    }

    private lateinit var session: MediaSession
    private var audioPlayer: QuranAudioPlayer? = null
    private var currentSura = 1
    private var currentAya = 1

    override fun onCreate() {
        super.onCreate()
        audioPlayer = QuranAudioPlayer(
            context = this,
            onTrackPrepared = { sura, aya ->
                val reciterName = QuranAudioManager.getSelectedReciter(this)?.nameAr ?: "سبح بخشوع"
                val suraTitle = QuranAudioManager.getSurahNameAr(this, sura)
                updateMetadata("$suraTitle • آية $aya", reciterName)
                updatePlaybackState(PlaybackState.STATE_PLAYING)
            },
            onTrackCompleted = { sura, aya ->
                playNextAyah(sura, aya)
            },
            onPlaybackStateChanged = { playing ->
                updatePlaybackState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED)
            },
            onError = { _, _, _ ->
                updatePlaybackState(PlaybackState.STATE_ERROR)
            },
            onMediaNext = { playNextAyah(currentSura, currentAya) },
            onMediaPrev = {
                if (currentAya > 1) playSurahAyah(currentSura, currentAya - 1)
                else if (currentSura > 1) playSurahAyah(currentSura - 1, 1)
            },
            onMediaStop = {
                audioPlayer?.stop()
                updatePlaybackState(PlaybackState.STATE_STOPPED)
            }
        )

        session = MediaSession(this, "SabbehCarMediaService").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    if (audioPlayer?.currentSura ?: -1 > 0) {
                        audioPlayer?.resume()
                    } else {
                        playSurahAyah(currentSura, currentAya)
                    }
                }

                override fun onPause() {
                    audioPlayer?.pause()
                }

                override fun onStop() {
                    audioPlayer?.stop()
                    updatePlaybackState(PlaybackState.STATE_STOPPED)
                }

                override fun onSkipToNext() {
                    playNextAyah(currentSura, currentAya)
                }

                override fun onSkipToPrevious() {
                    if (currentAya > 1) playSurahAyah(currentSura, currentAya - 1)
                    else if (currentSura > 1) playSurahAyah(currentSura - 1, 1)
                }

                override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
                    if (mediaId.isNullOrBlank()) return
                    when {
                        mediaId.startsWith(PREFIX_RECITER) -> {
                            val rId = mediaId.removePrefix(PREFIX_RECITER)
                            QuranAudioManager.setSelectedReciter(this@QuranCarMediaService, rId)
                            playSurahAyah(currentSura, 1)
                        }
                        mediaId.startsWith(PREFIX_SURAH) -> {
                            val sura = mediaId.removePrefix(PREFIX_SURAH).toIntOrNull() ?: 1
                            playSurahAyah(sura, 1)
                        }
                    }
                }
            })
            isActive = true
        }
        sessionToken = session.sessionToken
        updatePlaybackState(PlaybackState.STATE_NONE)
    }

    private fun playSurahAyah(sura: Int, aya: Int) {
        val reciter = QuranAudioManager.getSelectedReciter(this)
            ?: QuranAudioManager.RECITERS.firstOrNull { QuranAudioManager.getDownloadedSurahCount(this, it.id) > 0 }
            ?: return
        currentSura = sura.coerceIn(1, 114)
        currentAya = aya.coerceIn(1, QuranAudioManager.getAyahCount(currentSura))
        val resolved = QuranAudioManager.resolveAudioSource(this, reciter.id, currentSura, currentAya) ?: return
        audioPlayer?.play(currentSura, currentAya, resolved.first)
    }

    private fun playNextAyah(sura: Int, aya: Int) {
        val maxAya = QuranAudioManager.getAyahCount(sura)
        if (aya < maxAya) {
            playSurahAyah(sura, aya + 1)
        } else if (sura < 114) {
            playSurahAyah(sura + 1, 1)
        } else {
            audioPlayer?.stop()
            updatePlaybackState(PlaybackState.STATE_STOPPED)
        }
    }

    private fun updateMetadata(title: String, artist: String) {
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, "سبّح بخشوع - القرآن الصوتي")
                .build()
        )
    }

    private fun updatePlaybackState(state: Int) {
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_STOP or
            PlaybackState.ACTION_PLAY_FROM_MEDIA_ID
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(state, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1.0f)
                .build()
        )
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot {
        return BrowserRoot(ROOT_ID, null)
    }

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowser.MediaItem>>) {
        val items = mutableListOf<MediaBrowser.MediaItem>()
        when (parentId) {
            ROOT_ID -> {
                items.add(browsableItem(NODE_CAR_PACK, "🚗 باقة السيارة والورد اليومي", "الكهف، السجدة، يس، الرحمن، الواقعة، الملك"))
                items.add(browsableItem(NODE_JUZ_AMMA, "📖 جزء عمّ (37 سورة)", "تلاوة متواصلة أوفلاين"))
                items.add(browsableItem(NODE_RECITERS, "🎙️ اختيار القارئ", "بدّل بين القراء المنزّلين أو المتاحين"))
            }
            NODE_CAR_PACK -> {
                val carLabels = mapOf(
                    18 to "سورة الكهف",
                    32 to "سورة السجدة",
                    36 to "سورة يس",
                    55 to "سورة الرحمن",
                    56 to "سورة الواقعة",
                    67 to "سورة الملك"
                )
                carLabels.forEach { (num, title) ->
                    items.add(playableItem("$PREFIX_SURAH$num", title, "تلاوة متواصلة"))
                }
            }
            NODE_JUZ_AMMA -> {
                for (sura in 78..114) {
                    val sName = QuranAudioManager.getSurahNameAr(this, sura)
                    items.add(playableItem("$PREFIX_SURAH$sura", sName, "جزء عمّ • تلاوة متواصلة"))
                }
            }
            NODE_RECITERS -> {
                QuranAudioManager.RECITERS.forEach { r ->
                    items.add(playableItem("$PREFIX_RECITER${r.id}", r.nameAr, r.styleAr))
                }
            }
        }
        result.sendResult(items)
    }

    private fun browsableItem(id: String, title: String, subtitle: String): MediaBrowser.MediaItem {
        val desc = MediaDescription.Builder()
            .setMediaId(id)
            .setTitle(title)
            .setSubtitle(subtitle)
            .build()
        return MediaBrowser.MediaItem(desc, MediaBrowser.MediaItem.FLAG_BROWSABLE)
    }

    private fun playableItem(id: String, title: String, subtitle: String): MediaBrowser.MediaItem {
        val desc = MediaDescription.Builder()
            .setMediaId(id)
            .setTitle(title)
            .setSubtitle(subtitle)
            .build()
        return MediaBrowser.MediaItem(desc, MediaBrowser.MediaItem.FLAG_PLAYABLE)
    }

    override fun onDestroy() {
        super.onDestroy()
        audioPlayer?.release()
        audioPlayer = null
        session.release()
    }
}
