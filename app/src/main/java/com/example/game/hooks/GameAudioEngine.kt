package com.example.game.hooks

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.SoundPool
import android.media.audiofx.PresetReverb
import android.os.Build
import com.example.R
import com.example.game.model.ItemType
import com.example.game.model.Vec3
import com.example.game.world.FootstepSurface
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Spatial & Dolby Atmos-aware audio engine combining bundled res/raw tracks with zero-lag SFX:
 * - Android Spatializer (API 32+ SPATIALIZATION_BEHAVIOR_AUTO) + subtle room acoustic reverb.
 * - Real-time 3D HRTF-inspired L/R stereo panning, distance roll-off, and wall occlusion.
 * - Smooth coroutine volume fades on every screen, hunt, pause, and main-menu transition (zero abrupt cuts).
 * - Stereo storm rain/wind ambience layer modulated smoothly between indoors and backyard outdoors.
 */
class GameAudioEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var menuThemePlayer: MediaPlayer? = null
    private var huntMediaPlayer: MediaPlayer? = null
    private var ambientNoisePlayer: MediaPlayer? = null
    private var fallbackChaseTrack: AudioTrack? = null
    private var stormAmbienceTrack: AudioTrack? = null

    private val activeReverbs = mutableListOf<PresetReverb>()

    private var menuFadeJob: Job? = null
    private var huntFadeJob: Job? = null
    private var ambientFadeJob: Job? = null
    private var pauseFadeJob: Job? = null
    private var stormFadeJob: Job? = null
    private var randomNoiseJob: Job? = null

    @Volatile
    private var isInGameMode = false

    @Volatile
    private var isHuntMusicPlaying = false

    @Volatile
    private var isRandomNoisesActive = false

    @Volatile
    private var isPausedOrStopped = false

    @Volatile
    private var currentMenuGain = 0f

    @Volatile
    private var currentHuntGain = 0f

    @Volatile
    private var currentAmbientGain = 0f

    @Volatile
    private var currentAmbientPan = 0f

    @Volatile
    private var currentStormGain = 0f

    @Volatile
    private var listenerIsOutdoors = false

    @Volatile
    private var listenerX = 0f

    @Volatile
    private var listenerY = 1.65f

    @Volatile
    private var listenerZ = 0f

    @Volatile
    private var listenerYawDeg = 0f

    @Volatile
    private var occlusionLosFn: ((Vec3, Vec3) -> Boolean)? = null

    @Volatile
    private var lastPlayerStepMs = 0L

    @Volatile
    private var lastHaseebStepMs = 0L

    private var dayShowingPlayer: MediaPlayer? = null
    private var wakeUpBedPlayer: MediaPlayer? = null
    private var startupVoicePlayer: MediaPlayer? = null
    private var startupBgPlayer: MediaPlayer? = null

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

    val isSpatialAudioSupported: Boolean by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                val sp = am?.spatializer
                sp != null && sp.isAvailable && sp.isEnabled
            } else {
                false
            }
        }.getOrDefault(false)
    }

    init {
        scope.launch {
            initSoundPool()
        }
    }

    private fun buildGameAudioAttributes(
        contentType: Int,
        spatialized: Boolean = true
    ): AudioAttributes {
        val builder = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(contentType)
            .setLegacyStreamType(AudioManager.STREAM_MUSIC)
        if (spatialized && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
            builder.setSpatializationBehavior(AudioAttributes.SPATIALIZATION_BEHAVIOR_AUTO)
        }
        return builder.build()
    }

    private fun attachManorReverb(audioSessionId: Int, preset: Short = PresetReverb.PRESET_MEDIUMROOM) {
        if (audioSessionId == 0) return
        runCatching {
            val reverb = PresetReverb(0, audioSessionId).apply {
                this.preset = preset
                enabled = true
            }
            synchronized(activeReverbs) {
                activeReverbs.add(reverb)
            }
        }
    }

    private fun initSoundPool() {
        runCatching {
            val attrs = buildGameAudioAttributes(AudioAttributes.CONTENT_TYPE_SONIFICATION, spatialized = true)
            val pool = SoundPool.Builder()
                .setMaxStreams(14)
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
                val bgV = (v * 0.90f).coerceIn(0f, 1f)
                startupBgPlayer?.setVolume(bgV, bgV)
            }
        }

    @Volatile
    var musicVolume: Float = 0.92f
        set(value) {
            field = value.coerceIn(0f, 1f)
            applyMenuVolume(currentMenuGain * field)
            applyHuntVolume(currentHuntGain * field)
            applyAmbientVolume(currentAmbientGain * field, currentAmbientPan)
            applyStormVolume(currentStormGain * field)
        }

    fun updateSpatialListener(
        pos: Vec3,
        yawDeg: Float,
        isOutdoors: Boolean = false,
        lineOfSightFn: ((Vec3, Vec3) -> Boolean)? = null
    ) {
        listenerX = pos.x
        listenerY = pos.y
        listenerZ = pos.z
        listenerYawDeg = yawDeg
        if (lineOfSightFn != null) {
            occlusionLosFn = lineOfSightFn
        }
        if (listenerIsOutdoors != isOutdoors) {
            listenerIsOutdoors = isOutdoors
            if (!isPausedOrStopped && isInGameMode) {
                fadeStormGainTo(computeTargetStormGain(), durationMs = 650L)
            }
        }
    }

    /**
     * Computes 3D spatial stereo (leftGain, rightGain) from distance, vertical separation,
     * listener horizontal orientation, rear darkening, and wall/door LOS occlusion.
     */
    fun computeSpatialGains(
        sourcePos: Vec3?,
        baseGain: Float,
        maxRange: Float = 18.5f,
        applyOcclusion: Boolean = true
    ): Pair<Float, Float> {
        val clampedBase = baseGain.coerceIn(0f, 1f)
        if (sourcePos == null) return clampedBase to clampedBase
        val dx = sourcePos.x - listenerX
        val dy = sourcePos.y - listenerY
        val dz = sourcePos.z - listenerZ
        val horizDistSq = dx * dx + dz * dz
        val horizDist = sqrt(horizDistSq)
        val effectiveDist = horizDist + abs(dy) * 1.38f
        if (effectiveDist >= maxRange) return 0f to 0f

        val att = if (effectiveDist <= 0.45f) 1f else (1f - (effectiveDist / maxRange)).coerceIn(0f, 1f)
        var gain = clampedBase * att * att

        if (applyOcclusion && effectiveDist > 1.35f) {
            val los = occlusionLosFn
            if (los != null) {
                val clear = runCatching {
                    los(
                        Vec3(listenerX, listenerY, listenerZ),
                        Vec3(sourcePos.x, sourcePos.y + 0.75f, sourcePos.z)
                    )
                }.getOrDefault(true)
                if (!clear) {
                    gain *= 0.56f
                }
            }
        }

        if (horizDist < 0.25f) {
            val g = gain.coerceIn(0f, 1f)
            return g to g
        }

        val yawRad = Math.toRadians(listenerYawDeg.toDouble())
        val fwdX = (-sin(yawRad)).toFloat()
        val fwdZ = (-cos(yawRad)).toFloat()
        val rightX = cos(yawRad).toFloat()
        val rightZ = (-sin(yawRad)).toFloat()

        val nx = dx / horizDist
        val nz = dz / horizDist
        val pan = (nx * rightX + nz * rightZ).coerceIn(-1f, 1f)
        val dotFwd = (nx * fwdX + nz * fwdZ).coerceIn(-1f, 1f)
        val rearFactor = if (dotFwd < 0f) 1f + dotFwd * 0.14f else 1f
        val spatialGain = (gain * rearFactor).coerceIn(0f, 1f)

        val absPan = abs(pan)
        val left = (spatialGain * if (pan >= 0f) (1f - absPan * 0.80f) else 1f).coerceIn(0f, 1f)
        val right = (spatialGain * if (pan <= 0f) (1f - absPan * 0.80f) else 1f).coerceIn(0f, 1f)
        return left to right
    }

    fun startMenuMusic(inGame: Boolean) {
        isPausedOrStopped = false
        pauseFadeJob?.cancel()
        pauseFadeJob = null
        isInGameMode = inGame
        val targetGain = computeTargetMenuGain()

        runCatching {
            val player = menuThemePlayer ?: createMediaPlayerWithSpatial(R.raw.main_menu_theme, looping = true)?.also {
                menuThemePlayer = it
                attachManorReverb(it.audioSessionId, PresetReverb.PRESET_LARGEHALL)
            }
            if (player != null) {
                if (!player.isPlaying) {
                    currentMenuGain = 0f
                    applyMenuVolume(0f)
                    player.start()
                    fadeMenuGainTo(targetGain, durationMs = if (inGame) 900L else 520L)
                } else {
                    fadeMenuGainTo(targetGain, durationMs = if (inGame) 1100L else 520L)
                }
            }
        }
        startOrFadeStormAmbience(computeTargetStormGain(), durationMs = 700L)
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
            fadeOutAndReleaseAmbientNoise(durationMs = 420L)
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
        if (menuThemePlayer != null && !isPausedOrStopped) {
            fadeMenuGainTo(computeTargetMenuGain(), durationMs = if (active) 280L else 850L)
        }

        if (active) {
            huntFadeJob?.cancel()
            huntFadeJob = null
            runCatching {
                val mp = huntMediaPlayer ?: createMediaPlayerWithSpatial(R.raw.hunt_music_nightmare, looping = true)?.also {
                    huntMediaPlayer = it
                    attachManorReverb(it.audioSessionId, PresetReverb.PRESET_MEDIUMROOM)
                }
                if (mp != null) {
                    if (!mp.isPlaying) {
                        currentHuntGain = 0f
                        applyHuntVolume(0f)
                        mp.start()
                    }
                    fadeHuntGainTo(targetGain = 1.0f, durationMs = 260L, pauseAtZero = false)
                    return
                }
            }
            startFallbackChaseLoop()
        } else {
            fadeHuntGainTo(targetGain = 0f, durationMs = 520L, pauseAtZero = true)
        }
    }

    fun pauseAllMusic(immediate: Boolean = false) {
        isPausedOrStopped = true
        isRandomNoisesActive = false
        isHuntMusicPlaying = false
        randomNoiseJob?.cancel()
        randomNoiseJob = null
        menuFadeJob?.cancel()
        huntFadeJob?.cancel()
        ambientFadeJob?.cancel()
        stormFadeJob?.cancel()
        pauseFadeJob?.cancel()

        if (immediate) {
            pauseAllTracksImmediately()
            pauseStartupAhtmgVoice()
            stopWakeAndDayCues()
            return
        }

        pauseStartupAhtmgVoice()
        stopWakeAndDayCues()

        pauseFadeJob = scope.launch {
            val startMenu = currentMenuGain
            val startHunt = currentHuntGain
            val startAmbient = currentAmbientGain
            val startStorm = currentStormGain
            val steps = 16
            val stepDelay = 20L // ~320ms smooth fade out
            for (i in 1..steps) {
                if (!isActive || !isPausedOrStopped) return@launch
                val rem = 1f - (i.toFloat() / steps)
                currentMenuGain = startMenu * rem
                currentHuntGain = startHunt * rem
                currentAmbientGain = startAmbient * rem
                currentStormGain = startStorm * rem
                applyMenuVolume(currentMenuGain * musicVolume)
                applyHuntVolume(currentHuntGain * musicVolume)
                applyAmbientVolume(currentAmbientGain * musicVolume, currentAmbientPan)
                applyStormVolume(currentStormGain * musicVolume)
                delay(stepDelay)
            }
            if (isPausedOrStopped) {
                pauseAllTracksImmediately()
            }
        }
    }

    private fun pauseAllTracksImmediately() {
        currentMenuGain = 0f
        currentHuntGain = 0f
        currentAmbientGain = 0f
        currentStormGain = 0f
        runCatching {
            if (menuThemePlayer?.isPlaying == true) {
                menuThemePlayer?.pause()
            }
        }
        runCatching {
            if (huntMediaPlayer?.isPlaying == true) {
                huntMediaPlayer?.pause()
                huntMediaPlayer?.seekTo(0)
            }
        }
        runCatching {
            if (ambientNoisePlayer?.isPlaying == true) {
                ambientNoisePlayer?.stop()
            }
            ambientNoisePlayer?.release()
        }
        ambientNoisePlayer = null
        runCatching { fallbackChaseTrack?.pause() }
        runCatching { stormAmbienceTrack?.pause() }
    }

    fun resumeGameplayAudio(inGame: Boolean, isHunting: Boolean) {
        isPausedOrStopped = false
        pauseFadeJob?.cancel()
        pauseFadeJob = null
        startMenuMusic(inGame = inGame)
        if (inGame) {
            setGameplayRandomNoisesActive(true)
            setHuntMusicActive(isHunting)
        } else {
            setHuntMusicActive(false)
            setGameplayRandomNoisesActive(false)
        }
    }

    fun release() {
        isPausedOrStopped = true
        pauseFadeJob?.cancel()
        menuFadeJob?.cancel()
        huntFadeJob?.cancel()
        ambientFadeJob?.cancel()
        stormFadeJob?.cancel()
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
            stormAmbienceTrack?.stop()
            stormAmbienceTrack?.release()
        }
        stormAmbienceTrack = null

        synchronized(activeReverbs) {
            for (rev in activeReverbs) {
                runCatching { rev.release() }
            }
            activeReverbs.clear()
        }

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
        runCatching {
            startupBgPlayer?.stop()
            startupBgPlayer?.release()
        }
        startupBgPlayer = null

        val createdVoice = createPreparedSpeechOrAudioPlayer(
            resId = R.raw.sfx_ahtmg_startup,
            contentType = AudioAttributes.CONTENT_TYPE_SPEECH
        )
        val createdBg = createPreparedSpeechOrAudioPlayer(
            resId = R.raw.sfx_startup_bg,
            contentType = AudioAttributes.CONTENT_TYPE_MUSIC
        )

        if (createdVoice == null) {
            runCatching { createdBg?.release() }
            return
        }

        runCatching {
            val vol = sfxVolume.coerceIn(0.65f, 1f)
            if (createdBg != null) {
                val bgVol = (vol * 0.90f).coerceIn(0f, 1f)
                createdBg.setVolume(bgVol, bgVol)
                createdBg.setOnCompletionListener { completed ->
                    runCatching { completed.release() }
                    if (startupBgPlayer === completed) {
                        startupBgPlayer = null
                    }
                }
                createdBg.setOnErrorListener { failed, _, _ ->
                    runCatching { failed.release() }
                    if (startupBgPlayer === failed) {
                        startupBgPlayer = null
                    }
                    true
                }
                startupBgPlayer = createdBg
            }

            createdVoice.setVolume(vol, vol)
            createdVoice.setOnCompletionListener { completed ->
                startupVoiceCompleted = true
                runCatching { completed.release() }
                if (startupVoicePlayer === completed) {
                    startupVoicePlayer = null
                }
            }
            createdVoice.setOnErrorListener { failed, _, _ ->
                runCatching { failed.release() }
                if (startupVoicePlayer === failed) {
                    startupVoicePlayer = null
                }
                true
            }
            startupVoicePlayer = createdVoice
            createdBg?.start()
            createdVoice.start()
        }
    }

    private fun createMediaPlayerWithSpatial(resId: Int, looping: Boolean): MediaPlayer? {
        val prepared = createPreparedSpeechOrAudioPlayer(resId, AudioAttributes.CONTENT_TYPE_MUSIC)
        return prepared?.apply { isLooping = looping }
    }

    private fun createPreparedSpeechOrAudioPlayer(resId: Int, contentType: Int): MediaPlayer? {
        return runCatching {
            val afd = context.resources.openRawResourceFd(resId)
            val mp = MediaPlayer()
            mp.setAudioAttributes(buildGameAudioAttributes(contentType, spatialized = true))
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.prepare()
            mp
        }.getOrElse {
            runCatching { MediaPlayer.create(context, resId) }.getOrNull()
        }
    }

    fun getStartupVoicePositionMs(): Int {
        val mp = startupVoicePlayer ?: return -1
        return runCatching {
            if (mp.isPlaying) mp.currentPosition else -1
        }.getOrDefault(-1)
    }

    fun isStartupVoiceActive(): Boolean = startupVoicePlayer != null && !startupVoiceCompleted

    fun isStartupBgActive(): Boolean = startupBgPlayer != null

    fun isStartupVoiceCompleted(): Boolean = startupVoiceCompleted

    fun pauseStartupAhtmgVoice() {
        runCatching {
            if (startupVoicePlayer?.isPlaying == true) {
                startupVoicePlayer?.pause()
            }
        }
        runCatching {
            if (startupBgPlayer?.isPlaying == true) {
                startupBgPlayer?.pause()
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
            val vol = sfxVolume.coerceIn(0.65f, 1f)
            startupBgPlayer?.let { bg ->
                if (!bg.isPlaying) {
                    val bgVol = (vol * 0.90f).coerceIn(0f, 1f)
                    bg.setVolume(bgVol, bgVol)
                    bg.start()
                }
            }
            if (!mp.isPlaying) {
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
        runCatching {
            startupBgPlayer?.stop()
            startupBgPlayer?.release()
        }
        startupBgPlayer = null
    }

    private fun computeTargetMenuGain(): Float {
        return when {
            !isInGameMode -> 1.0f
            isHuntMusicPlaying -> 0.14f
            else -> 0.46f
        }
    }

    private fun computeTargetStormGain(): Float {
        return when {
            !isInGameMode -> 0.24f
            listenerIsOutdoors -> 0.34f
            else -> 0.11f
        }
    }

    private fun applyMenuVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        runCatching { menuThemePlayer?.setVolume(clamped, clamped) }
    }

    private fun applyHuntVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        runCatching { huntMediaPlayer?.setVolume(clamped, clamped) }
        runCatching { fallbackChaseTrack?.setVolume((clamped * 0.92f).coerceIn(0f, 1f)) }
    }

    private fun applyAmbientVolume(vol: Float, pan: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        val absPan = abs(pan).coerceIn(0f, 1f)
        val left = (clamped * if (pan >= 0f) (1f - absPan * 0.65f) else 1f).coerceIn(0f, 1f)
        val right = (clamped * if (pan <= 0f) (1f - absPan * 0.65f) else 1f).coerceIn(0f, 1f)
        runCatching { ambientNoisePlayer?.setVolume(left, right) }
    }

    private fun applyStormVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        runCatching { stormAmbienceTrack?.setVolume(clamped) }
    }

    private fun fadeMenuGainTo(targetGain: Float, durationMs: Long) {
        menuFadeJob?.cancel()
        menuFadeJob = scope.launch {
            val startGain = currentMenuGain
            val steps = 18
            val stepDelay = (durationMs / steps).coerceAtLeast(16L)
            for (i in 1..steps) {
                if (!isActive || isPausedOrStopped) return@launch
                val t = i.toFloat() / steps
                currentMenuGain = startGain + (targetGain - startGain) * t
                applyMenuVolume(currentMenuGain * musicVolume)
                delay(stepDelay)
            }
            currentMenuGain = targetGain
            applyMenuVolume(currentMenuGain * musicVolume)
        }
    }

    private fun fadeHuntGainTo(targetGain: Float, durationMs: Long, pauseAtZero: Boolean) {
        huntFadeJob?.cancel()
        huntFadeJob = scope.launch {
            val startGain = currentHuntGain
            val steps = 16
            val stepDelay = (durationMs / steps).coerceAtLeast(16L)
            for (i in 1..steps) {
                if (!isActive) return@launch
                if (!pauseAtZero && isPausedOrStopped) return@launch
                val t = i.toFloat() / steps
                currentHuntGain = startGain + (targetGain - startGain) * t
                applyHuntVolume(currentHuntGain * musicVolume)
                delay(stepDelay)
            }
            currentHuntGain = targetGain
            applyHuntVolume(currentHuntGain * musicVolume)
            if (pauseAtZero && !isHuntMusicPlaying) {
                runCatching {
                    if (huntMediaPlayer?.isPlaying == true) {
                        huntMediaPlayer?.pause()
                        huntMediaPlayer?.seekTo(0)
                    }
                }
                runCatching { fallbackChaseTrack?.pause() }
            }
        }
    }

    private fun fadeStormGainTo(targetGain: Float, durationMs: Long) {
        stormFadeJob?.cancel()
        stormFadeJob = scope.launch {
            val startGain = currentStormGain
            val steps = 14
            val stepDelay = (durationMs / steps).coerceAtLeast(20L)
            for (i in 1..steps) {
                if (!isActive || isPausedOrStopped) return@launch
                val t = i.toFloat() / steps
                currentStormGain = startGain + (targetGain - startGain) * t
                applyStormVolume(currentStormGain * musicVolume)
                delay(stepDelay)
            }
            currentStormGain = targetGain
            applyStormVolume(currentStormGain * musicVolume)
        }
    }

    private fun startOrFadeStormAmbience(targetGain: Float, durationMs: Long) {
        if (stormAmbienceTrack == null) {
            scope.launch {
                val track = buildStereoLoopingTrack(durationSec = 4, sampleRate = 16000) { t, idx ->
                    val phase = t * 2.0 * PI
                    // Deep storm wind + spatial stereo rain shimmer
                    val windEnv = 0.55 + 0.45 * sin(phase * 0.25 + idx * 0.7)
                    val rainBase = sin(phase * 197.3 + idx * 1.1) * 0.12 +
                        sin(phase * 311.7 + idx * 2.3) * 0.10 +
                        (Random.nextFloat() * 2f - 1f) * 0.42
                    val rumble = sin(phase * 48.0 + sin(phase * 0.5) * 0.6) * (0.14 + 0.12 * sin(phase * 0.5))
                    ((rainBase * 0.28 * windEnv) + rumble).toFloat()
                }
                stormAmbienceTrack = track
                if (!isPausedOrStopped && track != null) {
                    runCatching {
                        currentStormGain = 0f
                        track.setVolume(0f)
                        track.play()
                        fadeStormGainTo(computeTargetStormGain(), durationMs)
                    }
                }
            }
        } else {
            runCatching {
                if (stormAmbienceTrack?.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    stormAmbienceTrack?.play()
                }
            }
            fadeStormGainTo(targetGain, durationMs)
        }
    }

    private fun fadeOutAndReleaseAmbientNoise(durationMs: Long) {
        ambientFadeJob?.cancel()
        val player = ambientNoisePlayer ?: return
        ambientFadeJob = scope.launch {
            val startGain = currentAmbientGain
            val steps = 12
            val stepDelay = (durationMs / steps).coerceAtLeast(16L)
            for (i in 1..steps) {
                if (!isActive) return@launch
                val rem = 1f - (i.toFloat() / steps)
                currentAmbientGain = startGain * rem
                applyAmbientVolume(currentAmbientGain * musicVolume, currentAmbientPan)
                delay(stepDelay)
            }
            currentAmbientGain = 0f
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
            if (ambientNoisePlayer === player) {
                ambientNoisePlayer = null
            }
        }
    }

    private fun playOneShotAmbientMp3(resId: Int) {
        ambientFadeJob?.cancel()
        runCatching {
            ambientNoisePlayer?.stop()
            ambientNoisePlayer?.release()
            val mp = createMediaPlayerWithSpatial(resId, looping = false) ?: return@runCatching
            attachManorReverb(mp.audioSessionId, PresetReverb.PRESET_LARGEHALL)
            currentAmbientPan = (Random.nextFloat() * 1.4f - 0.7f).coerceIn(-0.7f, 0.7f)
            currentAmbientGain = 0f
            mp.setVolume(0f, 0f)
            mp.setOnCompletionListener { completed ->
                runCatching { completed.release() }
                if (ambientNoisePlayer === completed) {
                    ambientNoisePlayer = null
                    currentAmbientGain = 0f
                }
            }
            ambientNoisePlayer = mp
            mp.start()
            ambientFadeJob = scope.launch {
                val steps = 14
                for (i in 1..steps) {
                    if (!isActive || !isRandomNoisesActive || isPausedOrStopped || ambientNoisePlayer !== mp) return@launch
                    currentAmbientGain = 0.82f * (i.toFloat() / steps)
                    applyAmbientVolume(currentAmbientGain * musicVolume, currentAmbientPan)
                    delay(32L)
                }
            }
        }
    }

    private fun startFallbackChaseLoop() {
        if (fallbackChaseTrack == null) {
            scope.launch {
                val track = buildStereoLoopingTrack(durationSec = 2, sampleRate = 16000) { t, idx ->
                    val beatPhase = (t * 4.0) % 1.0
                    val kickEnv = exp(-14.0 * beatPhase)
                    val kick = sin(2.0 * PI * (120.0 - 75.0 * beatPhase) * beatPhase) * kickEnv * 0.72
                    val pulse = sin(2.0 * PI * (146.8 + idx * 0.6) * t) * 0.25 +
                        sin(2.0 * PI * (155.6 - idx * 0.5) * t) * 0.25
                    ((kick + pulse) * 0.85).toFloat()
                }
                fallbackChaseTrack = track
                if (isHuntMusicPlaying && !isPausedOrStopped) {
                    runCatching {
                        track?.setVolume((currentHuntGain * musicVolume * 0.92f).coerceIn(0f, 1f))
                        track?.play()
                    }
                    fadeHuntGainTo(targetGain = 1.0f, durationMs = 260L, pauseAtZero = false)
                }
            }
        } else {
            runCatching {
                fallbackChaseTrack?.setVolume((currentHuntGain * musicVolume * 0.92f).coerceIn(0f, 1f))
                fallbackChaseTrack?.play()
            }
            fadeHuntGainTo(targetGain = 1.0f, durationMs = 260L, pauseAtZero = false)
        }
    }

    // =========================================================================
    // TACTILE UI & 3D SPATIAL GAMEPLAY SFX
    // =========================================================================
    fun playUiClick() {
        if (sfxVolume <= 0.01f) return
        playPoolSample(uiTapId, leftVol = (0.72f * sfxVolume).coerceIn(0f, 1f), rightVol = (0.72f * sfxVolume).coerceIn(0f, 1f), rate = 1.0f)
    }

    fun playDayShowing() {
        if (sfxVolume <= 0.01f) return
        runCatching {
            dayShowingPlayer?.release()
            dayShowingPlayer = createMediaPlayerWithSpatial(R.raw.sfx_day_showing, looping = false)?.apply {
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
            wakeUpBedPlayer = createMediaPlayerWithSpatial(R.raw.sfx_wake_up_bed, looping = false)?.apply {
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
        val vol = (0.50f * sfxVolume).coerceIn(0f, 1f)
        playToneBurst(durationMs = 44, startFreq = 920f, endFreq = 580f, noiseMix = 0.25f, leftVol = vol, rightVol = vol)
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
        playSurfaceStepSample(surface, leftVol = vol, rightVol = vol, rate = rate)
    }

    fun playHaseebFootstep(
        distance: Float,
        chasing: Boolean = false,
        surface: FootstepSurface = FootstepSurface.WOOD,
        sourcePos: Vec3? = null
    ) {
        if (sfxVolume <= 0.01f || distance > 18.5f) return
        val now = android.os.SystemClock.uptimeMillis()
        val minIntervalMs = if (chasing) 260L else 350L
        if (now - lastHaseebStepMs < minIntervalMs) return
        lastHaseebStepMs = now

        val base = (if (chasing) 0.98f else 0.70f) * sfxVolume
        val (left, right) = if (sourcePos != null) {
            computeSpatialGains(sourcePos, baseGain = base, maxRange = 18.5f)
        } else {
            val att = (1f - (distance / 18.5f)).coerceIn(0f, 1f)
            val g = (att * att * base).coerceIn(0f, 1f)
            g to g
        }
        if (left <= 0.02f && right <= 0.02f) return
        val baseRate = if (chasing) 0.95f else 0.86f
        val rate = (baseRate + Random.nextFloat() * 0.06f - 0.03f).coerceIn(0.80f, 1.04f)
        playSurfaceStepSample(surface, leftVol = left, rightVol = right, rate = rate)
    }

    private fun playSurfaceStepSample(
        surface: FootstepSurface,
        leftVol: Float,
        rightVol: Float,
        rate: Float
    ) {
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
        playPoolSample(bank[pickIdx], leftVol = leftVol, rightVol = rightVol, rate = rate)
    }

    private fun playPoolSample(
        soundId: Int,
        leftVol: Float,
        rightVol: Float,
        rate: Float = 1.0f
    ) {
        val pool = soundPool ?: return
        if (soundId == 0 || (leftVol <= 0.01f && rightVol <= 0.01f)) return
        runCatching {
            pool.play(soundId, leftVol.coerceIn(0f, 1f), rightVol.coerceIn(0f, 1f), 1, 0, rate)
        }
    }

    fun playThrowWhoosh() {
        if (sfxVolume <= 0.01f) return
        val vol = (0.52f * sfxVolume).coerceIn(0f, 1f)
        playToneBurst(durationMs = 110, startFreq = 420f, endFreq = 185f, noiseMix = 0.72f, leftVol = vol, rightVol = vol)
    }

    fun playPepperSpray() {
        if (sfxVolume <= 0.01f) return
        val vol = (0.78f * sfxVolume).coerceIn(0f, 1f)
        playToneBurst(durationMs = 260, startFreq = 1750f, endFreq = 1180f, noiseMix = 0.94f, leftVol = vol, rightVol = vol)
    }

    fun playTaserZap() {
        playShortCircuitSparks()
    }

    fun playShortCircuitSparks(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val rate = (0.96f + Random.nextFloat() * 0.08f).coerceIn(0.92f, 1.06f)
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.90f * sfxVolume, maxRange = 16.0f, applyOcclusion = false)
        playPoolSample(shortCircuitId, leftVol = l, rightVol = r, rate = rate)
    }

    fun playDoorCreak(opening: Boolean, distance: Float = 0f, sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f || distance > 18.5f) return
        val baseGain = (if (opening) 0.85f else 0.55f) * sfxVolume
        val (l, r) = if (sourcePos != null) {
            computeSpatialGains(sourcePos, baseGain = baseGain, maxRange = 18.5f)
        } else {
            val att = if (distance <= 0.5f) 1f else (1f - (distance / 18.5f)).coerceIn(0f, 1f)
            val g = (att * att * baseGain).coerceIn(0f, 1f)
            g to g
        }
        val rate = if (opening) 1.02f else 0.94f
        playPoolSample(doorOpenId, leftVol = l, rightVol = r, rate = rate)
    }

    fun playDoorCloseImpact(distance: Float = 0f, sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f || distance > 18.5f) return
        val baseGain = 0.96f * sfxVolume
        val (l, r) = if (sourcePos != null) {
            computeSpatialGains(sourcePos, baseGain = baseGain, maxRange = 18.5f)
        } else {
            val att = if (distance <= 0.5f) 1f else (1f - (distance / 18.5f)).coerceIn(0f, 1f)
            val g = (att * att * baseGain).coerceIn(0f, 1f)
            g to g
        }
        val rate = (0.97f + Random.nextFloat() * 0.06f).coerceIn(0.94f, 1.05f)
        playPoolSample(doorCloseId, leftVol = l, rightVol = r, rate = rate)
    }

    fun playDrawerSlide(opening: Boolean, sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val rate = (if (opening) 1.02f else 0.95f) + (Random.nextFloat() * 0.04f - 0.02f)
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.82f * sfxVolume, maxRange = 12.0f, applyOcclusion = false)
        playPoolSample(drawerOpenId, leftVol = l, rightVol = r, rate = rate.coerceIn(0.9f, 1.08f))
    }

    fun playCabinetOpen(isSmall: Boolean, opening: Boolean, sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val sampleId = if (isSmall) smallCabinetOpenId else cabinetOpenId
        val rate = (if (opening) 1.03f else 0.95f) + (Random.nextFloat() * 0.04f - 0.02f)
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.84f * sfxVolume, maxRange = 12.0f, applyOcclusion = false)
        playPoolSample(sampleId, leftVol = l, rightVol = r, rate = rate.coerceIn(0.9f, 1.08f))
    }

    fun playPickupItem() {
        if (sfxVolume <= 0.01f) return
        val vol = (0.56f * sfxVolume).coerceIn(0f, 1f)
        playToneBurst(durationMs = 120, startFreq = 520f, endFreq = 840f, noiseMix = 0.05f, leftVol = vol, rightVol = vol)
    }

    fun playDropItem(itemType: ItemType? = null, lightImpact: Boolean = false, sourcePos: Vec3? = null) {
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
        val baseVol = (if (lightImpact) 0.58f else 0.86f) * sfxVolume
        val (l, r) = computeSpatialGains(sourcePos, baseGain = baseVol, maxRange = 18.0f)
        val rate = (0.96f + Random.nextFloat() * 0.08f).coerceIn(0.92f, 1.06f)
        playPoolSample(sampleId, leftVol = l, rightVol = r, rate = rate)
    }

    fun playUnlock(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.68f * sfxVolume, maxRange = 12.0f, applyOcclusion = false)
        playToneBurst(durationMs = 190, startFreq = 440f, endFreq = 690f, noiseMix = 0.10f, leftVol = l, rightVol = r)
    }

    fun playLockedRattle(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.65f * sfxVolume, maxRange = 12.0f, applyOcclusion = false)
        playToneBurst(durationMs = 110, startFreq = 138f, endFreq = 88f, noiseMix = 0.72f, leftVol = l, rightVol = r)
    }

    fun playNoiseClatter(itemType: ItemType? = null, label: String? = null, sourcePos: Vec3? = null) {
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
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.88f * sfxVolume, maxRange = 19.0f)
        val rate = (0.95f + Random.nextFloat() * 0.08f).coerceIn(0.90f, 1.05f)
        playPoolSample(sampleId, leftVol = l, rightVol = r, rate = rate)
    }

    fun playCeramicShatter(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.98f * sfxVolume, maxRange = 20.0f)
        playPoolSample(dropCeramicId, leftVol = l, rightVol = r, rate = 1.06f)
    }

    fun playBearTrapSnap(distance: Float = 0f, sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f || distance > 20.0f) return
        val (l, r) = if (sourcePos != null) {
            computeSpatialGains(sourcePos, baseGain = 0.96f * sfxVolume, maxRange = 20.0f)
        } else {
            val att = if (distance <= 0.8f) 1f else (1f - (distance / 20.0f)).coerceIn(0f, 1f)
            val g = (att * att * 0.96f * sfxVolume).coerceIn(0f, 1f)
            g to g
        }
        playPoolSample(trapActivateId, leftVol = l, rightVol = r, rate = 1.0f)
    }

    fun playBearTrapDrop(distance: Float = 0f, sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f || distance > 18.5f) return
        val (l, r) = if (sourcePos != null) {
            computeSpatialGains(sourcePos, baseGain = 0.85f * sfxVolume, maxRange = 18.5f)
        } else {
            val att = if (distance <= 0.8f) 1f else (1f - (distance / 18.5f)).coerceIn(0f, 1f)
            val g = (att * att * 0.85f * sfxVolume).coerceIn(0f, 1f)
            g to g
        }
        playPoolSample(trapDropId, leftVol = l, rightVol = r, rate = 0.98f)
    }

    fun playHideToggle() {
        if (sfxVolume <= 0.01f) return
        val vol = (0.48f * sfxVolume).coerceIn(0f, 1f)
        playToneBurst(durationMs = 120, startFreq = 195f, endFreq = 108f, noiseMix = 0.48f, leftVol = vol, rightVol = vol)
    }

    fun playHaseebAlert(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.80f * sfxVolume, maxRange = 22.0f, applyOcclusion = false)
        playToneBurst(durationMs = 300, startFreq = 260f, endFreq = 540f, noiseMix = 0.18f, leftVol = l, rightVol = r)
    }

    fun playHaseebDisappointed(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.68f * sfxVolume, maxRange = 20.0f, applyOcclusion = true)
        playToneBurst(durationMs = 390, startFreq = 240f, endFreq = 110f, noiseMix = 0.22f, leftVol = l, rightVol = r)
    }

    fun playKnockoutCatch(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val (l1, r1) = computeSpatialGains(sourcePos, baseGain = 0.96f * sfxVolume, maxRange = 16.0f, applyOcclusion = false)
        playToneBurst(durationMs = 175, startFreq = 190f, endFreq = 52f, noiseMix = 0.48f, leftVol = l1, rightVol = r1)
        scope.launch {
            delay(150L)
            val (l2, r2) = computeSpatialGains(sourcePos, baseGain = 0.90f * sfxVolume, maxRange = 16.0f, applyOcclusion = false)
            playToneBurst(durationMs = 390, startFreq = 110f, endFreq = 34f, noiseMix = 0.35f, leftVol = l2, rightVol = r2)
        }
    }

    private fun buildStereoLoopingTrack(
        durationSec: Int,
        sampleRate: Int,
        generator: (Double, Int) -> Float
    ): AudioTrack? {
        return runCatching {
            val frameCount = sampleRate * durationSec
            val buffer = ShortArray(frameCount * 2)
            for (i in 0 until frameCount) {
                val t = i.toDouble() / sampleRate
                val sL = generator(t, 0).coerceIn(-1f, 1f)
                val sR = generator(t, 1).coerceIn(-1f, 1f)
                buffer[i * 2] = (sL * Short.MAX_VALUE).toInt().toShort()
                buffer[i * 2 + 1] = (sR * Short.MAX_VALUE).toInt().toShort()
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(buildGameAudioAttributes(AudioAttributes.CONTENT_TYPE_MUSIC, spatialized = true))
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(buffer.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(buffer, 0, buffer.size)
            track.setLoopPoints(0, frameCount, -1)
            attachManorReverb(track.audioSessionId, PresetReverb.PRESET_MEDIUMROOM)
            track
        }.getOrNull()
    }

    private fun playToneBurst(
        durationMs: Int,
        startFreq: Float,
        endFreq: Float,
        noiseMix: Float,
        leftVol: Float,
        rightVol: Float
    ) {
        if (leftVol <= 0.01f && rightVol <= 0.01f) return
        scope.launch {
            runCatching {
                val sampleRate = 16000
                val frameCount = (sampleRate * durationMs) / 1000
                val buffer = ShortArray(frameCount * 2)
                var phase = 0.0
                for (i in 0 until frameCount) {
                    val t = i.toFloat() / frameCount
                    val freq = startFreq + (endFreq - startFreq) * t
                    phase += (2.0 * PI * freq) / sampleRate
                    val env = exp((-4.5f * t).toDouble()).toFloat()
                    val tone = sin(phase).toFloat()
                    val noise = (Random.nextFloat() * 2f - 1f)
                    val baseSample = (tone * (1f - noiseMix) + noise * noiseMix) * env
                    buffer[i * 2] = ((baseSample * leftVol).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                    buffer[i * 2 + 1] = ((baseSample * rightVol).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(buildGameAudioAttributes(AudioAttributes.CONTENT_TYPE_SONIFICATION, spatialized = true))
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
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
