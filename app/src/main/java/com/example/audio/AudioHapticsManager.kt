package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.ConcurrentHashMap

enum class HapticStrength {
    LIGHT,
    MEDIUM,
    HEAVY
}

class AudioHapticsManager(private val context: Context) {

    private val soundPool: SoundPool
    private val loadedSounds = ConcurrentHashMap<String, Int>()
    private val lastPlayedMs = ConcurrentHashMap<String, Long>()
    private var mediaPlayer: MediaPlayer? = null
    private var currentTrack: String = ""
    private var isPausedByLifecycle = false

    @Volatile
    var soundEnabled: Boolean = true

    @Volatile
    var hapticsEnabled: Boolean = true

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(12)
            .setAudioAttributes(attrs)
            .build()
    }

    fun preloadSfx() {
        val files = try {
            context.assets.list("audio") ?: emptyArray()
        } catch (_: Exception) {
            emptyArray()
        }
        for (file in files) {
            if (!file.endsWith(".mp3") || file.startsWith("MUSIC_")) continue
            val name = file.removeSuffix(".mp3")
            if (loadedSounds.containsKey(name)) continue
            try {
                context.assets.openFd("audio/$file").use { afd ->
                    val id = soundPool.load(afd, 1)
                    if (id != 0) {
                        loadedSounds[name] = id
                    }
                }
            } catch (_: Exception) {
                // Ignore missing or unreadable sound file gracefully
            }
        }
    }

    fun playSfx(name: String, volume: Float = 0.6f, minIntervalMs: Long = 35L) {
        if (!soundEnabled || isPausedByLifecycle) return
        val soundId = loadedSounds[name] ?: return
        val now = SystemClock.uptimeMillis()
        val prev = lastPlayedMs[name] ?: 0L
        if (now - prev < minIntervalMs) return
        lastPlayedMs[name] = now
        val clamped = volume.coerceIn(0f, 1f)
        soundPool.play(soundId, clamped, clamped, 1, 0, 1f)
    }

    fun playMusic(trackName: String) {
        if (currentTrack == trackName && mediaPlayer != null) {
            if (soundEnabled && !isPausedByLifecycle) {
                try {
                    if (mediaPlayer?.isPlaying == false) mediaPlayer?.start()
                } catch (_: Exception) {
                }
            }
            return
        }
        stopMusicInternal()
        currentTrack = trackName
        if (trackName.isEmpty()) return

        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            context.assets.openFd("audio/$trackName.mp3").use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.isLooping = !trackName.contains("Game_Over")
            mp.setVolume(0.35f, 0.35f)
            mp.prepare()
            mediaPlayer = mp
            if (soundEnabled && !isPausedByLifecycle) {
                mp.start()
            }
        } catch (_: Exception) {
            mediaPlayer = null
        }
    }

    fun setSound(enabled: Boolean) {
        soundEnabled = enabled
        val mp = mediaPlayer ?: return
        try {
            if (enabled && !isPausedByLifecycle) {
                if (!mp.isPlaying) mp.start()
            } else {
                if (mp.isPlaying) mp.pause()
            }
        } catch (_: Exception) {
        }
    }

    fun pauseForLifecycle() {
        isPausedByLifecycle = true
        try {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        } catch (_: Exception) {
        }
        soundPool.autoPause()
    }

    fun resumeForLifecycle() {
        isPausedByLifecycle = false
        soundPool.autoResume()
        if (soundEnabled) {
            try {
                if (mediaPlayer != null && mediaPlayer?.isPlaying == false) {
                    mediaPlayer?.start()
                }
            } catch (_: Exception) {
            }
        }
    }

    fun vibrate(strength: HapticStrength) {
        if (!hapticsEnabled) return
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val durationMs = when (strength) {
            HapticStrength.LIGHT -> 14L
            HapticStrength.MEDIUM -> 28L
            HapticStrength.HEAVY -> 55L
        }
        val amplitude = when (strength) {
            HapticStrength.LIGHT -> 75
            HapticStrength.MEDIUM -> 160
            HapticStrength.HEAVY -> 255
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        } catch (_: Exception) {
        }
    }

    private fun stopMusicInternal() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    fun release() {
        stopMusicInternal()
        soundPool.release()
        loadedSounds.clear()
    }
}
