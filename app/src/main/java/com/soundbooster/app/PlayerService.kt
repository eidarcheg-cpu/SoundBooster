package com.soundbooster.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Binder
import android.os.IBinder
import androidx.core.app.NotificationCompat

class PlayerService : Service() {

    private val binder = PlayerBinder()
    private var mediaPlayer: MediaPlayer? = null
    private var equalizer: Equalizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    private var currentSongs = mutableListOf<Song>()
    private var currentIndex = -1
    private var amplificationPercent = 0
    private var onUpdateListener: (() -> Unit)? = null

    inner class PlayerBinder : Binder() {
        fun getService(): PlayerService = this@PlayerService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("SoundBooster", "Готов к воспроизведению"))
    }

    fun setOnUpdateListener(listener: () -> Unit) {
        onUpdateListener = listener
    }

    fun playSong(song: Song, playlist: List<Song>, index: Int) {
        currentSongs.clear()
        currentSongs.addAll(playlist)
        currentIndex = index

        releasePlayer()

        try {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(applicationContext, song.uri)
                prepare()
                start()

                setOnCompletionListener { playNext() }
            }

            setupAudioEffects()
            updateNotification(song.title, song.artist)
            onUpdateListener?.invoke()

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun setupAudioEffects() {
        val audioSessionId = mediaPlayer?.audioSessionId ?: return

        // Loudness Enhancer for amplification
        try {
            loudnessEnhancer?.release()
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                enabled = true
                setTargetGain((amplificationPercent * 10).coerceAtMost(3000))
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Equalizer
        try {
            equalizer?.release()
            equalizer = Equalizer(0, audioSessionId).apply {
                enabled = true
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun togglePlayPause() {
        mediaPlayer?.let {
            if (it.isPlaying) it.pause() else it.start()
            onUpdateListener?.invoke()
        }
    }

    fun playNext() {
        if (currentSongs.isEmpty()) return
        currentIndex = (currentIndex + 1) % currentSongs.size
        playSong(currentSongs[currentIndex], currentSongs, currentIndex)
    }

    fun playPrevious() {
        if (currentSongs.isEmpty()) return
        currentIndex = if (currentIndex <= 0) currentSongs.size - 1 else currentIndex - 1
        playSong(currentSongs[currentIndex], currentSongs, currentIndex)
    }

    fun setAmplification(percent: Int) {
        amplificationPercent = percent
        try {
            loudnessEnhancer?.let {
                if (!it.hasControl()) return
                // LoudnessEnhancer max gain is ~3000 millibels = 30dB
                // 200% = roughly 20dB boost
                val gainMillibels = when {
                    percent == 0 -> 0
                    else -> (percent * 15).coerceAtMost(3000)
                }
                it.setTargetGain(gainMillibels)
                it.enabled = percent > 0
            }

            // Additional volume boost via MediaPlayer volume (up to 200%)
            mediaPlayer?.let { mp ->
                val vol = if (percent <= 100) {
                    1.0f + percent / 100.0f * 0.0f  // normal at 0%
                } else {
                    1.0f  // keep at max for media player
                }
                mp.setVolume(vol, vol)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setEqualizerBand(band: Int, valueMillibels: Short) {
        try {
            val eq = equalizer ?: return
            if (!eq.hasControl()) return
            val numBands = eq.numberOfBands
            if (band < numBands) {
                eq.setBandLevel(band.toShort(), valueMillibels)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun resetEqualizer() {
        try {
            equalizer?.let { eq ->
                for (i in 0 until eq.numberOfBands) {
                    eq.setBandLevel(i.toShort(), 0)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun isPlaying(): Boolean = mediaPlayer?.isPlaying ?: false
    fun getCurrentSong(): Song? = if (currentIndex >= 0 && currentIndex < currentSongs.size) currentSongs[currentIndex] else null
    fun getDuration(): Int = mediaPlayer?.duration ?: 0
    fun getCurrentPosition(): Int = try { mediaPlayer?.currentPosition ?: 0 } catch (e: Exception) { 0 }
    fun seekTo(position: Int) { try { mediaPlayer?.seekTo(position) } catch (e: Exception) {} }

    private fun releasePlayer() {
        equalizer?.release()
        equalizer = null
        loudnessEnhancer?.release()
        loudnessEnhancer = null
        mediaPlayer?.apply {
            if (isPlaying) stop()
            reset()
            release()
        }
        mediaPlayer = null
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "SoundBooster Player",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Управление воспроизведением"
        }
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    private fun buildNotification(title: String, text: String): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(pendingIntent)
            .setSilent(true)
            .build()
    }

    private fun updateNotification(title: String, artist: String) {
        val notification = buildNotification(title, artist)
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        releasePlayer()
    }

    companion object {
        const val CHANNEL_ID = "soundbooster_channel"
        const val NOTIFICATION_ID = 1
    }
}
