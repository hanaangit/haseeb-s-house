package com.example.game.hooks

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.SoundPool
import com.example.R
import com.example.game.world.FootstepSurface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Audio engine combining bundled res/raw MP3 tracks with zero-lag procedural SFX:
 * - Main Menu Theme loops loud on Title screen, then continues uninterrupted and fades
 *   quieter as the all-game background track when Start is tapped.
 * - Hunt Music Nightmare loops whenever Haseeb actively chases the player.
 * - Background Noise 1 & 2 play infrequently at random intervals during gameplay.
 * - Tactile synthesized SFX for UI buttons, doors, drawers, cabinets, pickups, and knockouts.
 */
class GameAudioEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var menuThemePlayer: MediaPlayer? = null
    private var huntMediaPlayer: MediaPlayer? = null
    private var ambientNoisePlayer: MediaPlayer? = null
    private var fallbackChaseTrack: AudioTrack? = null

    private var fadeJob: Job? = null
    private var randomNoiseJob: Job? = null

    @Volatile
    private var isInGameMode = false

    @Volatile
    private var isHuntMusicPlaying = false

    @Volatile
    private var isRandomNoisesActive = false

    @Volatile
    private var currentMenuGain = 0.95f

    @Volatile
    private var lastPlayerStepMs = 0L

    @Volatile
    private var lastHaseebStepMs = 0L

    private var soundPool: SoundPool? = null
    private var woodStepIds: IntArray = intArrayOf()
    private var stoneStepIds: IntArray = intArrayOf()
    private var gravelStepIds: IntArray = intArrayOf()
    private val lastSurfaceVariantIdx = IntArray(FootstepSurface.entries.size) { -1 }

    init {
        initFootstepSoundPool()
    }

    private fun initFootstepSoundPool() {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(8)
                .setAudioAttributes(attrs)
                .build()
            woodStepIds = intArrayOf(
                pool.load(context, R.raw.sfx_step_wood_1, 1),
                pool.load(context, R.raw.sfx_step_wood_2, 1),
                pool.load(context, R.raw.sfx_step_wood_3, 1),
                pool.load(context, R.raw.sfx_step_wood_4, 1)
            )
            stoneStepIds = intArrayOf(
                pool.load(context, R.raw.sfx_step_stone_1, 1),
                pool.load(context, R.raw.sfx_step_stone_2, 1),
                pool.load(context, R.raw.sfx_step_stone_3, 1)
            )
            gravelStepIds = intArrayOf(
                pool.load(context, R.raw.sfx_step_gravel_1, 1),
                pool.load(context, R.raw.sfx_step_gravel_2, 1),
                pool.load(context, R.raw.sfx_step_gravel_3, 1)
            )
            soundPool = pool
        }
    }

    @Volatile
    var sfxVolume: Float = 0.95f

    @Volatile
    var musicVolume: Float = 0.92f
        set(value) {
            field = value.coerceIn(0f, 1f)
            applyMenuVolume(currentMenuGain * field)
            runCatching {
                val huntVol = field.coerceIn(0f, 1f)
                huntMediaPlayer?.setVolume(huntVol, huntVol)
            }
            runCatching { fallbackChaseTrack?.setVolume((field * 0.92f).coerceIn(0f, 1f)) }
            runCatching {
                val noiseVol = (field * 0.82f).coerceIn(0f, 1f)
                ambientNoisePlayer?.setVolume(noiseVol, noiseVol)
            }
        }

    fun startMenuMusic(inGame: Boolean) {
        isInGameMode = inGame
        val targetGain = computeTargetMenuGain()

        runCatching {
            val player = menuThemePlayer ?: MediaPlayer.create(context, R.raw.main_menu_theme)?.apply {
                isLooping = true
                menuThemePlayer = this
            }
            if (player != null) {
                if (!player.isPlaying) {
                    currentMenuGain = targetGain
                    applyMenuVolume(currentMenuGain * musicVolume)
                    player.start()
                } else {
                    fadeMenuGainTo(targetGain, durationMs = if (inGame) 1200L else 500L)
                }
            }
        }
    }

    fun startAmbientBackground() {
        startMenuMusic(inGame = true)
    }

    fun setGameplayRandomNoisesActive(active: Boolean) {
        if (isRandomNoisesActive == active) return
        isRandomNoisesActive = active
        randomNoiseJob?.cancel()
        randomNoiseJob = null

        if (!active) {
            runCatching {
                ambientNoisePlayer?.stop()
                ambientNoisePlayer?.release()
            }
            ambientNoisePlayer = null
            return
        }

        randomNoiseJob = scope.launch {
            var nextIndex = Random.nextInt(2)
            while (isActive && isRandomNoisesActive) {
                val waitMs = Random.nextLong(22_000L, 42_000L)
                delay(waitMs)
                if (!isActive || !isRandomNoisesActive) break
                if (isHuntMusicPlaying) continue

                val resId = if (nextIndex == 0) R.raw.background_noise_1 else R.raw.background_noise_2
                nextIndex = (nextIndex + 1) % 2
                playOneShotAmbientMp3(resId)
            }
        }
    }

    fun setChaseMusicActive(active: Boolean) {
        setHuntMusicActive(active)
    }

    fun setHuntMusicActive(active: Boolean) {
        if (active == isHuntMusicPlaying) return
        isHuntMusicPlaying = active

        // Duck menu background theme during active hunt, restore smoothly after
        if (menuThemePlayer != null) {
            fadeMenuGainTo(computeTargetMenuGain(), durationMs = if (active) 250L else 850L)
        }

        if (active) {
            runCatching {
                val mp = huntMediaPlayer ?: MediaPlayer.create(context, R.raw.hunt_music_nightmare)?.apply {
                    isLooping = true
                    huntMediaPlayer = this
                }
                if (mp != null) {
                    val v = musicVolume.coerceIn(0f, 1f)
                    mp.setVolume(v, v)
                    if (!mp.isPlaying) mp.start()
                    return
                }
            }
            startFallbackChaseLoop()
        } else {
            runCatching {
                if (huntMediaPlayer?.isPlaying == true) {
                    huntMediaPlayer?.pause()
                    huntMediaPlayer?.seekTo(0)
                }
            }
            runCatching { fallbackChaseTrack?.pause() }
        }
    }

    fun pauseAllMusic() {
        fadeJob?.cancel()
        setGameplayRandomNoisesActive(false)
        setHuntMusicActive(false)
        runCatching {
            if (menuThemePlayer?.isPlaying == true) {
                menuThemePlayer?.pause()
            }
        }
        runCatching {
            if (huntMediaPlayer?.isPlaying == true) {
                huntMediaPlayer?.pause()
            }
        }
        runCatching {
            if (ambientNoisePlayer?.isPlaying == true) {
                ambientNoisePlayer?.pause()
            }
        }
        runCatching { fallbackChaseTrack?.pause() }
    }

    fun resumeGameplayAudio(inGame: Boolean, isHunting: Boolean) {
        startMenuMusic(inGame = inGame)
        if (inGame) {
            setGameplayRandomNoisesActive(true)
            setHuntMusicActive(isHunting)
        }
    }

    fun release() {
        fadeJob?.cancel()
        randomNoiseJob?.cancel()
        isRandomNoisesActive = false
        isHuntMusicPlaying = false

        runCatching {
            menuThemePlayer?.stop()
            menuThemePlayer?.release()
        }
        menuThemePlayer = null

        runCatching {
            huntMediaPlayer?.stop()
            huntMediaPlayer?.release()
        }
        huntMediaPlayer = null

        runCatching {
            ambientNoisePlayer?.stop()
            ambientNoisePlayer?.release()
        }
        ambientNoisePlayer = null

        runCatching {
            fallbackChaseTrack?.stop()
            fallbackChaseTrack?.release()
        }
        fallbackChaseTrack = null

        runCatching { soundPool?.release() }
        soundPool = null
        woodStepIds = intArrayOf()
        stoneStepIds = intArrayOf()
        gravelStepIds = intArrayOf()
    }

    private fun computeTargetMenuGain(): Float {
        return when {
            !isInGameMode -> 1.0f
            isHuntMusicPlaying -> 0.14f
            else -> 0.46f
        }
    }

    private fun applyMenuVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        runCatching { menuThemePlayer?.setVolume(clamped, clamped) }
    }

    private fun fadeMenuGainTo(targetGain: Float, durationMs: Long) {
        fadeJob?.cancel()
        fadeJob = scope.launch {
            val startGain = currentMenuGain
            val steps = 18
            val stepDelay = (durationMs / steps).coerceAtLeast(16L)
            for (i in 1..steps) {
                if (!isActive) break
                val t = i.toFloat() / steps
                currentMenuGain = startGain + (targetGain - startGain) * t
                applyMenuVolume(currentMenuGain * musicVolume)
                delay(stepDelay)
            }
            currentMenuGain = targetGain
            applyMenuVolume(currentMenuGain * musicVolume)
        }
    }

    private fun playOneShotAmbientMp3(resId: Int) {
        runCatching {
            ambientNoisePlayer?.release()
            ambientNoisePlayer = MediaPlayer.create(context, resId)?.apply {
                val vol = (musicVolume * 0.82f).coerceIn(0f, 1f)
                setVolume(vol, vol)
                setOnCompletionListener { mp ->
                    runCatching { mp.release() }
                    if (ambientNoisePlayer === mp) ambientNoisePlayer = null
                }
                start()
            }
        }
    }

    private fun startFallbackChaseLoop() {
        if (fallbackChaseTrack == null) {
            scope.launch {
                val track = buildLoopingTrack(durationSec = 2, sampleRate = 16000) { t ->
                    val beatPhase = (t * 4.0) % 1.0
                    val kickEnv = exp(-14.0 * beatPhase)
                    val kick = sin(2.0 * PI * (120.0 - 75.0 * beatPhase) * beatPhase) * kickEnv * 0.72
                    val pulse = sin(2.0 * PI * 146.8 * t) * 0.25 + sin(2.0 * PI * 155.6 * t) * 0.25
                    ((kick + pulse) * 0.85).toFloat()
                }
                fallbackChaseTrack = track
                if (isHuntMusicPlaying) {
                    runCatching {
                        track?.setVolume((musicVolume * 0.92f).coerceIn(0f, 1f))
                        track?.play()
                    }
                }
            }
        } else {
            runCatching {
                fallbackChaseTrack?.setVolume((musicVolume * 0.92f).coerceIn(0f, 1f))
                fallbackChaseTrack?.play()
            }
        }
    }

    // =========================================================================
    // TACTILE UI & GAMEPLAY SFX
    // =========================================================================
    fun playUiClick() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 42, startFreq = 680f, endFreq = 420f, noiseMix = 0.15f, volume = 0.45f * sfxVolume)
    }

    fun playFlashlightClick() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 44, startFreq = 920f, endFreq = 580f, noiseMix = 0.25f, volume = 0.50f * sfxVolume)
    }

    fun playFootstep(
        crouching: Boolean,
        sprinting: Boolean = false,
        surface: FootstepSurface = FootstepSurface.WOOD
    ) {
        if (crouching || sfxVolume <= 0.01f) return
        val now = android.os.SystemClock.uptimeMillis()
        val minIntervalMs = if (sprinting) 150L else 190L
        if (now - lastPlayerStepMs < minIntervalMs) return
        lastPlayerStepMs = now
        val vol = ((if (sprinting) 0.72f else 0.50f) * sfxVolume).coerceIn(0f, 1f)
        val baseRate = if (sprinting) 1.07f else 1.00f
        val rate = (baseRate + Random.nextFloat() * 0.08f - 0.04f).coerceIn(0.88f, 1.18f)
        playSurfaceStepSample(surface, volume = vol, rate = rate)
    }

    fun playHaseebFootstep(
        distance: Float,
        chasing: Boolean = false,
        surface: FootstepSurface = FootstepSurface.WOOD
    ) {
        if (sfxVolume <= 0.01f || distance > 18.0f) return
        val now = android.os.SystemClock.uptimeMillis()
        val minIntervalMs = if (chasing) 165L else 220L
        if (now - lastHaseebStepMs < minIntervalMs) return
        lastHaseebStepMs = now
        val att = (1f - (distance / 18.0f)).coerceIn(0f, 1f)
        val gain = (att * att * (if (chasing) 0.98f else 0.68f) * sfxVolume).coerceIn(0f, 1f)
        if (gain <= 0.02f) return
        val baseRate = if (chasing) 0.96f else 0.87f
        val rate = (baseRate + Random.nextFloat() * 0.06f - 0.03f).coerceIn(0.80f, 1.06f)
        playSurfaceStepSample(surface, volume = gain, rate = rate)
    }

    private fun playSurfaceStepSample(surface: FootstepSurface, volume: Float, rate: Float) {
        val pool = soundPool ?: return
        val bank = when (surface) {
            FootstepSurface.WOOD -> woodStepIds
            FootstepSurface.STONE -> stoneStepIds
            FootstepSurface.GRAVEL -> gravelStepIds
        }
        if (bank.isEmpty()) return
        val surfaceSlot = surface.ordinal
        val prevIdx = lastSurfaceVariantIdx[surfaceSlot]
        val pickIdx = if (bank.size <= 1) {
            0
        } else {
            var idx = Random.nextInt(bank.size)
            if (idx == prevIdx) idx = (idx + 1) % bank.size
            idx
        }
        lastSurfaceVariantIdx[surfaceSlot] = pickIdx
        val soundId = bank[pickIdx]
        if (soundId != 0) {
            runCatching {
                pool.play(soundId, volume, volume, 1, 0, rate)
            }
        }
    }

    fun playThrowWhoosh() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 110, startFreq = 420f, endFreq = 185f, noiseMix = 0.72f, volume = 0.52f * sfxVolume)
    }

    fun playPepperSpray() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 260, startFreq = 1750f, endFreq = 1180f, noiseMix = 0.94f, volume = 0.78f * sfxVolume)
    }

    fun playTaserZap() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 240, startFreq = 980f, endFreq = 310f, noiseMix = 0.62f, volume = 0.86f * sfxVolume)
    }

    fun playDoorCreak(opening: Boolean) {
        if (sfxVolume <= 0.01f) return
        val f1 = if (opening) 235f else 310f
        val f2 = if (opening) 340f else 175f
        playToneBurst(durationMs = 230, startFreq = f1, endFreq = f2, noiseMix = 0.24f, volume = 0.62f * sfxVolume)
    }

    fun playDrawerSlide(opening: Boolean) {
        if (sfxVolume <= 0.01f) return
        val f1 = if (opening) 150f else 190f
        val f2 = if (opening) 210f else 110f
        playToneBurst(durationMs = 150, startFreq = f1, endFreq = f2, noiseMix = 0.58f, volume = 0.55f * sfxVolume)
    }

    fun playPickupItem() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 120, startFreq = 520f, endFreq = 840f, noiseMix = 0.05f, volume = 0.56f * sfxVolume)
    }

    fun playDropItem() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 140, startFreq = 320f, endFreq = 120f, noiseMix = 0.55f, volume = 0.62f * sfxVolume)
    }

    fun playUnlock() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 190, startFreq = 440f, endFreq = 690f, noiseMix = 0.10f, volume = 0.68f * sfxVolume)
    }

    fun playLockedRattle() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 110, startFreq = 138f, endFreq = 88f, noiseMix = 0.72f, volume = 0.65f * sfxVolume)
    }

    fun playNoiseClatter() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 280, startFreq = 640f, endFreq = 165f, noiseMix = 0.78f, volume = 0.80f * sfxVolume)
    }

    fun playCeramicShatter() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 260, startFreq = 2400f, endFreq = 620f, noiseMix = 0.85f, volume = 0.88f * sfxVolume)
        scope.launch {
            delay(55L)
            playToneBurst(durationMs = 140, startFreq = 3200f, endFreq = 1100f, noiseMix = 0.72f, volume = 0.68f * sfxVolume)
        }
    }

    fun playBearTrapSnap() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 150, startFreq = 1150f, endFreq = 135f, noiseMix = 0.82f, volume = 0.92f * sfxVolume)
    }

    fun playHideToggle() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 120, startFreq = 195f, endFreq = 108f, noiseMix = 0.48f, volume = 0.48f * sfxVolume)
    }

    fun playHaseebAlert() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 300, startFreq = 260f, endFreq = 540f, noiseMix = 0.18f, volume = 0.78f * sfxVolume)
    }

    fun playHaseebDisappointed() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 390, startFreq = 240f, endFreq = 110f, noiseMix = 0.22f, volume = 0.68f * sfxVolume)
    }

    fun playKnockoutCatch() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 175, startFreq = 190f, endFreq = 52f, noiseMix = 0.48f, volume = 0.96f * sfxVolume)
        scope.launch {
            delay(150L)
            playToneBurst(durationMs = 390, startFreq = 110f, endFreq = 34f, noiseMix = 0.35f, volume = 0.90f * sfxVolume)
        }
    }

    private fun buildLoopingTrack(
        durationSec: Int,
        sampleRate: Int,
        generator: (Double) -> Float
    ): AudioTrack? {
        return runCatching {
            val count = sampleRate * durationSec
            val buffer = ShortArray(count)
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                val s = generator(t).coerceIn(-1f, 1f)
                buffer[i] = (s * Short.MAX_VALUE).toInt().toShort()
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(buffer.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(buffer, 0, buffer.size)
            track.setLoopPoints(0, count, -1)
            track
        }.getOrNull()
    }

    private fun playToneBurst(
        durationMs: Int,
        startFreq: Float,
        endFreq: Float,
        noiseMix: Float,
        volume: Float
    ) {
        scope.launch {
            runCatching {
                val sampleRate = 16000
                val count = (sampleRate * durationMs) / 1000
                val buffer = ShortArray(count)
                var phase = 0.0
                for (i in 0 until count) {
                    val t = i.toFloat() / count
                    val freq = startFreq + (endFreq - startFreq) * t
                    phase += (2.0 * PI * freq) / sampleRate
                    val env = exp((-4.5f * t).toDouble()).toFloat()
                    val tone = sin(phase).toFloat()
                    val noise = (Random.nextFloat() * 2f - 1f)
                    val sample = ((tone * (1f - noiseMix) + noise * noiseMix) * env * volume)
                    buffer[i] = (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(buffer.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(buffer, 0, buffer.size)
                track.play()
                Thread.sleep(durationMs.toLong() + 30L)
                track.stop()
                track.release()
            }
        }
    }
}
