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
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

enum class HapticStrength {
    LIGHT,
    MEDIUM,
    HEAVY
}

class AudioHapticsManager(private val context: Context) {

    private val soundPool: SoundPool
    private val loadedSounds = ConcurrentHashMap<String, Int>()
    private val readySoundIds = Collections.newSetFromMap(ConcurrentHashMap<Int, Boolean>())
    private val lastPlayedMs = ConcurrentHashMap<String, Long>()
    private val activeSfxStreams = Collections.synchronizedList(ArrayList<Int>(24))

    private val weaponLock = Any()
    private var activeWeaponStreamId: Int = 0
    private var activeWeaponName: String? = null
    private var activeWeaponBaseVol: Float = 0.5f

    private val musicLock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var currentTrack: String = ""
    private var isPausedByLifecycle: Boolean = false
    private var isPausedByGame: Boolean = false

    @Volatile
    var soundEnabled: Boolean = true

    @Volatile
    var musicVolume: Float = 0.55f

    @Volatile
    var sfxVolume: Float = 0.85f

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
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                readySoundIds.add(sampleId)
            }
        }
    }

    private fun effectiveMusicGain(): Float =
        if (!soundEnabled) 0f else (musicVolume.coerceIn(0f, 1f) * 0.65f)

    private fun effectiveSfxGain(baseVolume: Float): Float =
        if (!soundEnabled) 0f else (baseVolume * sfxVolume).coerceIn(0f, 1f)

    private fun isAudioBlocked(): Boolean = !soundEnabled || isPausedByLifecycle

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

    fun playSfx(name: String, volume: Float = 0.6f, minIntervalMs: Long = 55L) {
        if (isAudioBlocked() || isPausedByGame || sfxVolume <= 0.005f) return
        val soundId = loadedSounds[name] ?: return
        if (!readySoundIds.contains(soundId)) return
        val now = SystemClock.uptimeMillis()
        val prev = lastPlayedMs[name] ?: 0L
        if (now - prev < minIntervalMs) return
        lastPlayedMs[name] = now

        val gain = effectiveSfxGain(volume)
        if (gain <= 0.005f) return
        val streamId = soundPool.play(soundId, gain, gain, 1, 0, 1f)
        if (streamId != 0) {
            synchronized(activeSfxStreams) {
                if (activeSfxStreams.size >= 20) {
                    activeSfxStreams.removeAt(0)
                }
                activeSfxStreams.add(streamId)
            }
        }
    }

    fun playUiSfx(name: String, volume: Float = 0.45f) {
        if (isAudioBlocked() || sfxVolume <= 0.005f) return
        val soundId = loadedSounds[name] ?: return
        if (!readySoundIds.contains(soundId)) return
        val now = SystemClock.uptimeMillis()
        val prev = lastPlayedMs[name] ?: 0L
        if (now - prev < 45L) return
        lastPlayedMs[name] = now
        val gain = effectiveSfxGain(volume)
        if (gain > 0.005f) {
            soundPool.play(soundId, gain, gain, 2, 0, 1f)
        }
    }

    /**
     * Starts a continuous looping weapon sound (e.g., Fire Extinguisher stream or Guitar spin).
     * Never overlaps with itself or other weapon streams, and is halted immediately via [stopWeaponSfx].
     */
    fun startContinuousWeaponSfx(name: String, baseVolume: Float = 0.42f) {
        synchronized(weaponLock) {
            if (isAudioBlocked() || isPausedByGame || sfxVolume <= 0.005f) {
                stopWeaponSfxLocked()
                return
            }
            if (activeWeaponName == name && activeWeaponStreamId != 0) {
                return
            }
            stopWeaponSfxLocked()
            val soundId = loadedSounds[name] ?: return
            if (!readySoundIds.contains(soundId)) return
            val gain = effectiveSfxGain(baseVolume)
            if (gain <= 0.005f) return
            val streamId = soundPool.play(soundId, gain, gain, 3, -1, 1f)
            if (streamId != 0) {
                activeWeaponStreamId = streamId
                activeWeaponName = name
                activeWeaponBaseVol = baseVolume
            }
        }
    }

    /**
     * Plays a single non-looping weapon trigger SFX (Vinyl throw, Water Bomb lob, Teddy drop).
     * Cancels any previous weapon SFX stream so switching weapons never causes overlapping audio.
     */
    fun playOneShotWeaponSfx(name: String, baseVolume: Float = 0.55f) {
        synchronized(weaponLock) {
            stopWeaponSfxLocked()
            if (isAudioBlocked() || isPausedByGame || sfxVolume <= 0.005f) return
            val soundId = loadedSounds[name] ?: return
            if (!readySoundIds.contains(soundId)) return
            val gain = effectiveSfxGain(baseVolume)
            if (gain <= 0.005f) return
            val streamId = soundPool.play(soundId, gain, gain, 3, 0, 1f)
            if (streamId != 0) {
                activeWeaponStreamId = streamId
                activeWeaponName = name
                activeWeaponBaseVol = baseVolume
            }
        }
    }

    fun stopWeaponSfx() {
        synchronized(weaponLock) {
            stopWeaponSfxLocked()
        }
    }

    private fun stopWeaponSfxLocked() {
        if (activeWeaponStreamId != 0) {
            try {
                soundPool.stop(activeWeaponStreamId)
            } catch (_: Exception) {
            }
            activeWeaponStreamId = 0
            activeWeaponName = null
        }
    }

    fun stopAllSfx() {
        stopWeaponSfx()
        synchronized(activeSfxStreams) {
            for (streamId in activeSfxStreams) {
                try {
                    soundPool.stop(streamId)
                } catch (_: Exception) {
                }
            }
            activeSfxStreams.clear()
        }
    }

    fun playMusic(trackName: String, restartIfSame: Boolean = false) {
        synchronized(musicLock) {
            if (!restartIfSame && currentTrack == trackName && mediaPlayer != null) {
                syncMusicPlaybackLocked()
                return
            }
            stopMusicInternalLocked()
            currentTrack = trackName
            if (trackName.isEmpty()) return

            val shouldLoop = !trackName.contains("Game_Over")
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
                mp.isLooping = shouldLoop
                val gain = effectiveMusicGain()
                mp.setVolume(gain, gain)
                mp.setOnCompletionListener { player ->
                    if (shouldLoop && !isPausedByLifecycle && !isPausedByGame && effectiveMusicGain() > 0.005f) {
                        try {
                            player.seekTo(0)
                            player.start()
                        } catch (_: Exception) {
                        }
                    }
                }
                mp.setOnErrorListener { _, _, _ ->
                    // Recover cleanly by resetting track reference so next playMusic restores it
                    stopMusicInternalLocked()
                    currentTrack = ""
                    true
                }
                mp.prepare()
                mediaPlayer = mp
                syncMusicPlaybackLocked()
            } catch (_: Exception) {
                mediaPlayer = null
            }
        }
    }

    fun applyAudioSettings(soundOn: Boolean, musicVol: Float, sfxVol: Float) {
        soundEnabled = soundOn
        musicVolume = musicVol.coerceIn(0f, 1f)
        sfxVolume = sfxVol.coerceIn(0f, 1f)
        synchronized(musicLock) {
            syncMusicPlaybackLocked()
        }
        synchronized(weaponLock) {
            if (activeWeaponStreamId != 0) {
                val gain = effectiveSfxGain(activeWeaponBaseVol)
                if (gain <= 0.005f) {
                    stopWeaponSfxLocked()
                } else {
                    try {
                        soundPool.setVolume(activeWeaponStreamId, gain, gain)
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    fun setSound(enabled: Boolean) {
        applyAudioSettings(enabled, musicVolume, sfxVolume)
    }

    fun pauseGameAudio() {
        isPausedByGame = true
        stopWeaponSfx()
        soundPool.autoPause()
        synchronized(musicLock) {
            try {
                if (mediaPlayer?.isPlaying == true) {
                    mediaPlayer?.pause()
                }
            } catch (_: Exception) {
            }
        }
    }

    fun resumeGameAudio() {
        isPausedByGame = false
        if (!isPausedByLifecycle) {
            soundPool.autoResume()
            synchronized(musicLock) {
                syncMusicPlaybackLocked()
            }
        }
    }

    fun pauseForLifecycle() {
        isPausedByLifecycle = true
        stopWeaponSfx()
        soundPool.autoPause()
        synchronized(musicLock) {
            try {
                if (mediaPlayer?.isPlaying == true) {
                    mediaPlayer?.pause()
                }
            } catch (_: Exception) {
            }
        }
    }

    fun resumeForLifecycle() {
        isPausedByLifecycle = false
        if (!isPausedByGame) {
            soundPool.autoResume()
        }
        synchronized(musicLock) {
            syncMusicPlaybackLocked()
        }
    }

    private fun syncMusicPlaybackLocked() {
        val mp = mediaPlayer ?: return
        val gain = effectiveMusicGain()
        try {
            mp.setVolume(gain, gain)
            val shouldPlay = gain > 0.005f && !isPausedByLifecycle && !isPausedByGame
            if (shouldPlay) {
                if (!mp.isPlaying) mp.start()
            } else {
                if (mp.isPlaying) mp.pause()
            }
        } catch (_: Exception) {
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

    private fun stopMusicInternalLocked() {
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
        stopAllSfx()
        synchronized(musicLock) {
            stopMusicInternalLocked()
        }
        soundPool.release()
        loadedSounds.clear()
        readySoundIds.clear()
    }
}
