package com.example.game.hooks

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.SoundPool
import com.example.R
import com.example.game.model.ItemType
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
    private var stormRainTrack: AudioTrack? = null
    @Volatile
    private var isStormTrackActive = false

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

    private var dayShowingPlayer: MediaPlayer? = null
    private var wakeUpBedPlayer: MediaPlayer? = null
    private var startupVoicePlayer: MediaPlayer? = null

    @Volatile
    private var startupVoiceCompleted = false

    private var soundPool: SoundPool? = null
    private var woodStepIds: IntArray = intArrayOf()
    private var stoneStepIds: IntArray = intArrayOf()
    private var gravelStepIds: IntArray = intArrayOf()
    private val lastSurfaceVariantIdx = IntArray(FootstepSurface.entries.size) { -1 }

    private var uiTapId = 0
    private var trapActivateId = 0
    private var trapDropId = 0
    private var shortCircuitId = 0
    private var doorOpenId = 0
    private var doorCloseId = 0
    private var drawerOpenId = 0
    private var smallCabinetOpenId = 0
    private var cabinetOpenId = 0
    private var dropCeramicId = 0
    private var dropHeavyWoodId = 0
    private var dropToolId = 0
    private var dropMetalClinkId = 0
    private var dropLightId = 0
    private var dropHeavyId = 0

    init {
        scope.launch {
            initSoundPool()
        }
    }

    private fun initSoundPool() {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(10)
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
            uiTapId = pool.load(context, R.raw.sfx_ui_tap, 1)
            trapActivateId = pool.load(context, R.raw.sfx_trap_activate, 1)
            trapDropId = pool.load(context, R.raw.sfx_trap_drop, 1)
            shortCircuitId = pool.load(context, R.raw.sfx_short_circuit, 1)
            doorOpenId = pool.load(context, R.raw.sfx_door_open, 1)
            doorCloseId = pool.load(context, R.raw.sfx_door_close, 1)
            drawerOpenId = pool.load(context, R.raw.sfx_drawer_open, 1)
            smallCabinetOpenId = pool.load(context, R.raw.sfx_small_cabinet_open, 1)
            cabinetOpenId = pool.load(context, R.raw.sfx_cabinet_open, 1)
            dropCeramicId = pool.load(context, R.raw.sfx_drop_ceramic, 1)
            dropHeavyWoodId = pool.load(context, R.raw.sfx_drop_heavy_wood, 1)
            dropToolId = pool.load(context, R.raw.sfx_drop_tool, 1)
            dropMetalClinkId = pool.load(context, R.raw.sfx_drop_metal_clink, 1)
            dropLightId = pool.load(context, R.raw.sfx_drop_light, 1)
            dropHeavyId = pool.load(context, R.raw.sfx_drop_heavy, 1)
            soundPool = pool
        }
    }

    @Volatile
    var sfxVolume: Float = 0.95f
        set(value) {
            field = value.coerceIn(0f, 1f)
            runCatching {
                val v = field.coerceIn(0.25f, 1f)
                startupVoicePlayer?.setVolume(v, v)
            }
        }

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
        runCatching { stormRainTrack?.pause() }
        isStormTrackActive = false
        pauseStartupAhtmgVoice()
        stopWakeAndDayCues()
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

        runCatching {
            stormRainTrack?.stop()
            stormRainTrack?.release()
        }
        stormRainTrack = null
        isStormTrackActive = false

        stopStartupAhtmgVoice()
        stopWakeAndDayCues()

        runCatching { soundPool?.release() }
        soundPool = null
        woodStepIds = intArrayOf()
        stoneStepIds = intArrayOf()
        gravelStepIds = intArrayOf()
        uiTapId = 0
        trapActivateId = 0
        trapDropId = 0
        shortCircuitId = 0
        doorOpenId = 0
        doorCloseId = 0
        drawerOpenId = 0
        smallCabinetOpenId = 0
        cabinetOpenId = 0
        dropCeramicId = 0
        dropHeavyWoodId = 0
        dropToolId = 0
        dropMetalClinkId = 0
        dropLightId = 0
        dropHeavyId = 0
    }

    fun stopWakeAndDayCues() {
        runCatching {
            dayShowingPlayer?.stop()
            dayShowingPlayer?.release()
        }
        dayShowingPlayer = null
        runCatching {
            wakeUpBedPlayer?.stop()
            wakeUpBedPlayer?.release()
        }
        wakeUpBedPlayer = null
    }

    fun playStartupAhtmgVoice() {
        startupVoiceCompleted = false
        runCatching {
            startupVoicePlayer?.stop()
            startupVoicePlayer?.release()
        }
        startupVoicePlayer = null
        val created = runCatching {
            val afd = context.resources.openRawResourceFd(R.raw.sfx_ahtmg_startup)
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setLegacyStreamType(AudioManager.STREAM_MUSIC)
                    .build()
            )
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.prepare()
            mp
        }.getOrElse {
            runCatching { MediaPlayer.create(context, R.raw.sfx_ahtmg_startup) }.getOrNull()
        }

        if (created == null) {
            // Do not mark startupVoiceCompleted = true immediately on Robolectric/headless audio-less tests
            return
        }

        runCatching {
            val vol = sfxVolume.coerceIn(0.65f, 1f)
            created.setVolume(vol, vol)
            created.setOnCompletionListener { completed ->
                startupVoiceCompleted = true
                runCatching { completed.release() }
                if (startupVoicePlayer === completed) {
                    startupVoicePlayer = null
                }
            }
            created.setOnErrorListener { failed, _, _ ->
                runCatching { failed.release() }
                if (startupVoicePlayer === failed) {
                    startupVoicePlayer = null
                }
                true
            }
            startupVoicePlayer = created
            created.start()
        }
    }

    fun getStartupVoicePositionMs(): Int {
        val mp = startupVoicePlayer ?: return -1
        return runCatching {
            if (mp.isPlaying) mp.currentPosition else -1
        }.getOrDefault(-1)
    }

    fun isStartupVoiceActive(): Boolean = startupVoicePlayer != null && !startupVoiceCompleted

    fun isStartupVoiceCompleted(): Boolean = startupVoiceCompleted

    fun pauseStartupAhtmgVoice() {
        runCatching {
            if (startupVoicePlayer?.isPlaying == true) {
                startupVoicePlayer?.pause()
            }
        }
    }

    fun resumeStartupAhtmgVoice() {
        if (startupVoiceCompleted) return
        val mp = startupVoicePlayer
        if (mp == null) {
            playStartupAhtmgVoice()
            return
        }
        runCatching {
            if (!mp.isPlaying) {
                val vol = sfxVolume.coerceIn(0.65f, 1f)
                mp.setVolume(vol, vol)
                mp.start()
            }
        }
    }

    fun stopStartupAhtmgVoice() {
        startupVoiceCompleted = true
        runCatching {
            startupVoicePlayer?.stop()
            startupVoicePlayer?.release()
        }
        startupVoicePlayer = null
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
        playPoolSample(uiTapId, volume = (0.72f * sfxVolume).coerceIn(0f, 1f), rate = 1.0f)
    }

    fun playDayShowing() {
        if (sfxVolume <= 0.01f) return
        runCatching {
            dayShowingPlayer?.release()
            dayShowingPlayer = MediaPlayer.create(context, R.raw.sfx_day_showing)?.apply {
                val vol = (0.85f * sfxVolume).coerceIn(0f, 1f)
                setVolume(vol, vol)
                setOnCompletionListener { mp ->
                    runCatching { mp.release() }
                    if (dayShowingPlayer === mp) dayShowingPlayer = null
                }
                start()
            }
        }
    }

    fun playWakeUpFromBed() {
        if (sfxVolume <= 0.01f) return
        runCatching {
            wakeUpBedPlayer?.release()
            wakeUpBedPlayer = MediaPlayer.create(context, R.raw.sfx_wake_up_bed)?.apply {
                val vol = (0.88f * sfxVolume).coerceIn(0f, 1f)
                setVolume(vol, vol)
                setOnCompletionListener { mp ->
                    runCatching { mp.release() }
                    if (wakeUpBedPlayer === mp) wakeUpBedPlayer = null
                }
                start()
            }
        }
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
        val minIntervalMs = if (sprinting) 250L else 330L
        if (now - lastPlayerStepMs < minIntervalMs) return
        lastPlayerStepMs = now
        val vol = ((if (sprinting) 0.72f else 0.50f) * sfxVolume).coerceIn(0f, 1f)
        val baseRate = if (sprinting) 1.04f else 0.96f
        val rate = (baseRate + Random.nextFloat() * 0.06f - 0.03f).coerceIn(0.86f, 1.12f)
        playSurfaceStepSample(surface, volume = vol, rate = rate)
    }

    fun playHaseebFootstep(
        distance: Float,
        chasing: Boolean = false,
        surface: FootstepSurface = FootstepSurface.WOOD
    ) {
        if (sfxVolume <= 0.01f || distance > 18.0f) return
        val now = android.os.SystemClock.uptimeMillis()
        val minIntervalMs = if (chasing) 260L else 350L
        if (now - lastHaseebStepMs < minIntervalMs) return
        lastHaseebStepMs = now
        val att = (1f - (distance / 18.0f)).coerceIn(0f, 1f)
        val gain = (att * att * (if (chasing) 0.98f else 0.68f) * sfxVolume).coerceIn(0f, 1f)
        if (gain <= 0.02f) return
        val baseRate = if (chasing) 0.95f else 0.86f
        val rate = (baseRate + Random.nextFloat() * 0.06f - 0.03f).coerceIn(0.80f, 1.04f)
        playSurfaceStepSample(surface, volume = gain, rate = rate)
    }

    private fun playSurfaceStepSample(surface: FootstepSurface, volume: Float, rate: Float) {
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
        playPoolSample(bank[pickIdx], volume = volume, rate = rate)
    }

    private fun playPoolSample(soundId: Int, volume: Float, rate: Float = 1.0f) {
        val pool = soundPool ?: return
        if (soundId == 0 || volume <= 0.01f) return
        runCatching {
            pool.play(soundId, volume.coerceIn(0f, 1f), volume.coerceIn(0f, 1f), 1, 0, rate)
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
        playShortCircuitSparks()
    }

    fun playShortCircuitSparks() {
        if (sfxVolume <= 0.01f) return
        val rate = (0.96f + Random.nextFloat() * 0.08f).coerceIn(0.92f, 1.06f)
        playPoolSample(shortCircuitId, volume = (0.90f * sfxVolume).coerceIn(0f, 1f), rate = rate)
    }

    fun playDoorCreak(opening: Boolean, distance: Float = 0f) {
        if (sfxVolume <= 0.01f || distance > 18.0f) return
        val att = if (distance <= 0.5f) 1f else (1f - (distance / 18.0f)).coerceIn(0f, 1f)
        val baseGain = if (opening) 0.85f else 0.55f
        val vol = (att * att * baseGain * sfxVolume).coerceIn(0f, 1f)
        val rate = if (opening) 1.02f else 0.94f
        playPoolSample(doorOpenId, volume = vol, rate = rate)
    }

    fun playDoorCloseImpact(distance: Float = 0f) {
        if (sfxVolume <= 0.01f || distance > 18.0f) return
        val att = if (distance <= 0.5f) 1f else (1f - (distance / 18.0f)).coerceIn(0f, 1f)
        val vol = (att * att * 0.96f * sfxVolume).coerceIn(0f, 1f)
        val rate = (0.97f + Random.nextFloat() * 0.06f).coerceIn(0.94f, 1.05f)
        playPoolSample(doorCloseId, volume = vol, rate = rate)
    }

    fun playDrawerSlide(opening: Boolean) {
        if (sfxVolume <= 0.01f) return
        val rate = (if (opening) 1.02f else 0.95f) + (Random.nextFloat() * 0.04f - 0.02f)
        playPoolSample(drawerOpenId, volume = (0.82f * sfxVolume).coerceIn(0f, 1f), rate = rate.coerceIn(0.9f, 1.08f))
    }

    fun playCabinetOpen(isSmall: Boolean, opening: Boolean) {
        if (sfxVolume <= 0.01f) return
        val sampleId = if (isSmall) smallCabinetOpenId else cabinetOpenId
        val rate = (if (opening) 1.03f else 0.95f) + (Random.nextFloat() * 0.04f - 0.02f)
        playPoolSample(sampleId, volume = (0.84f * sfxVolume).coerceIn(0f, 1f), rate = rate.coerceIn(0.9f, 1.08f))
    }

    fun playPickupItem() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 120, startFreq = 520f, endFreq = 840f, noiseMix = 0.05f, volume = 0.56f * sfxVolume)
    }

    fun playDropItem(itemType: ItemType? = null, lightImpact: Boolean = false) {
        if (sfxVolume <= 0.01f) return
        val sampleId = if (lightImpact) {
            dropLightId
        } else {
            when (itemType) {
                ItemType.CERAMIC_VASE,
                ItemType.PORCELAIN_MUG -> dropCeramicId

                ItemType.TABLE_LAMP,
                ItemType.VINTAGE_RADIO,
                ItemType.HARDCOVER_BOOK -> dropHeavyWoodId

                ItemType.CROWBAR,
                ItemType.WRENCH,
                ItemType.CUTTING_PLIERS,
                ItemType.SHOCK_TASER,
                ItemType.METAL_KETTLE -> dropToolId

                ItemType.PADLOCK_KEY,
                ItemType.SAFE_KEY,
                ItemType.GATE_KEY,
                ItemType.ALARM_CLOCK -> dropMetalClinkId

                ItemType.FUSE,
                ItemType.PEPPER_SPRAY -> dropLightId

                ItemType.BRASS_CANDLESTICK,
                null -> dropHeavyId
            }
        }
        val baseVol = if (lightImpact) 0.58f else 0.86f
        val rate = (0.96f + Random.nextFloat() * 0.08f).coerceIn(0.92f, 1.06f)
        playPoolSample(sampleId, volume = (baseVol * sfxVolume).coerceIn(0f, 1f), rate = rate)
    }

    fun playUnlock() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 190, startFreq = 440f, endFreq = 690f, noiseMix = 0.10f, volume = 0.68f * sfxVolume)
    }

    fun playLockedRattle() {
        if (sfxVolume <= 0.01f) return
        playToneBurst(durationMs = 110, startFreq = 138f, endFreq = 88f, noiseMix = 0.72f, volume = 0.65f * sfxVolume)
    }

    fun playNoiseClatter(itemType: ItemType? = null, label: String? = null) {
        if (sfxVolume <= 0.01f) return
        val sampleId = when {
            itemType == ItemType.CERAMIC_VASE || itemType == ItemType.PORCELAIN_MUG -> dropCeramicId
            itemType == ItemType.TABLE_LAMP || itemType == ItemType.VINTAGE_RADIO || itemType == ItemType.HARDCOVER_BOOK -> dropHeavyWoodId
            itemType == ItemType.CROWBAR || itemType == ItemType.WRENCH || itemType == ItemType.CUTTING_PLIERS ||
                itemType == ItemType.SHOCK_TASER || itemType == ItemType.METAL_KETTLE -> dropToolId
            itemType == ItemType.PADLOCK_KEY || itemType == ItemType.SAFE_KEY || itemType == ItemType.GATE_KEY ||
                itemType == ItemType.ALARM_CLOCK -> dropMetalClinkId
            itemType == ItemType.FUSE || itemType == ItemType.PEPPER_SPRAY -> dropLightId
            itemType == ItemType.BRASS_CANDLESTICK -> dropHeavyId
            label != null && (label.contains("Vase", ignoreCase = true) || label.contains("Ceramic", ignoreCase = true) || label.contains("Porcelain", ignoreCase = true)) -> dropCeramicId
            label != null && (label.contains("Lamp", ignoreCase = true) || label.contains("Wood", ignoreCase = true) || label.contains("Tome", ignoreCase = true) || label.contains("Radio", ignoreCase = true)) -> dropHeavyWoodId
            else -> dropHeavyWoodId
        }
        val rate = (0.95f + Random.nextFloat() * 0.08f).coerceIn(0.90f, 1.05f)
        playPoolSample(sampleId, volume = (0.88f * sfxVolume).coerceIn(0f, 1f), rate = rate)
    }

    fun playCeramicShatter() {
        if (sfxVolume <= 0.01f) return
        playPoolSample(dropCeramicId, volume = (0.98f * sfxVolume).coerceIn(0f, 1f), rate = 1.06f)
    }

    fun playBearTrapSnap(distance: Float = 0f) {
        if (sfxVolume <= 0.01f || distance > 20.0f) return
        val att = if (distance <= 0.8f) 1f else (1f - (distance / 20.0f)).coerceIn(0f, 1f)
        val vol = (att * att * 0.96f * sfxVolume).coerceIn(0f, 1f)
        playPoolSample(trapActivateId, volume = vol, rate = 1.0f)
    }

    fun playBearTrapDrop(distance: Float = 0f) {
        if (sfxVolume <= 0.01f || distance > 18.0f) return
        val att = if (distance <= 0.8f) 1f else (1f - (distance / 18.0f)).coerceIn(0f, 1f)
        val vol = (att * att * 0.85f * sfxVolume).coerceIn(0f, 1f)
        playPoolSample(trapDropId, volume = vol, rate = 0.98f)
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

    private fun initStormRainTrack() {
        if (stormRainTrack != null) return
        stormRainTrack = buildLoopingTrack(durationSec = 2, sampleRate = 16000) { t ->
            val n1 = (Random.nextFloat() * 2f - 1f) * 0.45f
            val n2 = sin(2.0 * PI * 180.0 * t).toFloat() * 0.12f
            (n1 + n2).coerceIn(-1f, 1f)
        }
    }

    fun updateStormAmbience(active: Boolean, outdoorExposure: Float = 0.5f, enabled: Boolean = true) {
        if (!enabled || !active) {
            if (isStormTrackActive) {
                isStormTrackActive = false
                runCatching { stormRainTrack?.pause() }
            }
            return
        }
        val targetGain = ((0.12f + outdoorExposure.coerceIn(0f, 1f) * 0.58f) * sfxVolume).coerceIn(0f, 1f)
        if (stormRainTrack == null) {
            scope.launch {
                initStormRainTrack()
                runCatching {
                    stormRainTrack?.setVolume(targetGain)
                    stormRainTrack?.play()
                    isStormTrackActive = true
                }
            }
        } else {
            runCatching {
                stormRainTrack?.setVolume(targetGain)
                if (!isStormTrackActive) {
                    stormRainTrack?.play()
                    isStormTrackActive = true
                }
            }
        }
    }

    fun playLightSwitch(isOn: Boolean) {
        if (sfxVolume <= 0.01f) return
        val startF = if (isOn) 850f else 620f
        val endF = if (isOn) 1250f else 410f
        playToneBurst(durationMs = 45, startFreq = startF, endFreq = endF, noiseMix = 0.35f, volume = 0.65f * sfxVolume)
    }

    fun playThunderCrack(intensity: Float = 1.0f) {
        if (sfxVolume <= 0.01f) return
        val vol = (intensity.coerceIn(0.2f, 1.2f) * 0.95f * sfxVolume).coerceIn(0f, 1f)
        playToneBurst(durationMs = 280, startFreq = 220f, endFreq = 45f, noiseMix = 0.88f, volume = vol)
        scope.launch {
            delay(120)
            playToneBurst(durationMs = 450, startFreq = 95f, endFreq = 30f, noiseMix = 0.92f, volume = vol * 0.75f)
        }
    }

    fun playHeartbeatPulse(tension: Float) {
        if (sfxVolume <= 0.01f) return
        val vol = (0.35f + tension.coerceIn(0f, 1f) * 0.55f) * sfxVolume
        playToneBurst(durationMs = 90, startFreq = 85f, endFreq = 42f, noiseMix = 0.15f, volume = vol)
        scope.launch {
            delay(130)
            playToneBurst(durationMs = 110, startFreq = 72f, endFreq = 38f, noiseMix = 0.18f, volume = vol * 0.78f)
        }
    }

    fun playCreepyWhisper(distance: Float) {
        if (sfxVolume <= 0.01f || distance > 18.0f) return
        val att = (1f - (distance / 18.0f).coerceIn(0f, 1f))
        val vol = (att * att * 0.65f * sfxVolume).coerceIn(0f, 1f)
        playToneBurst(durationMs = 220, startFreq = 480f, endFreq = 260f, noiseMix = 0.82f, volume = vol)
    }
}
