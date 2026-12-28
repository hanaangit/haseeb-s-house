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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Spatial & Dolby Atmos-aware audio engine combining bundled res/raw tracks with zero-lag SFX:
 * - Android Spatializer (API 32+ SPATIALIZATION_BEHAVIOR_AUTO) + subtle room acoustic reverb.
 * - Real-time 3D HRTF-inspired L/R stereo panning, distance roll-off, and wall occlusion.
 * - Smooth coroutine volume fades on every screen, hunt, pause, and main-menu transition (zero abrupt cuts).
 */
class GameAudioEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var menuThemePlayer: MediaPlayer? = null
    private var huntMediaPlayer: MediaPlayer? = null
    private var ambientNoisePlayer: MediaPlayer? = null

    private val activeReverbs = mutableListOf<PresetReverb>()

    private var menuFadeJob: Job? = null
    private var huntFadeJob: Job? = null
    private var ambientFadeJob: Job? = null
    private var ambientDuckFadeJob: Job? = null
    private var pauseFadeJob: Job? = null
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
    private var currentAmbientDuck = 1f

    @Volatile
    private var currentAmbientPan = 0f

    @Volatile
    private var currentMomWhereEnv = 0f

    @Volatile
    private var currentMommyEnv = 0f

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

    private var momWherePlayer: MediaPlayer? = null
    private var mommyHorrorPlayer: MediaPlayer? = null
    private var bgEventPlayer: MediaPlayer? = null
    private var jumpscareScreamPlayer: MediaPlayer? = null
    @Volatile
    private var jumpscareScreamStreamId: Int = 0
    private var jumpscareClearJob: Job? = null
    private var forgivePleaPlayer: MediaPlayer? = null
    private var balconyAudioPlayer: MediaPlayer? = null
    private var momWhereFadeJob: Job? = null
    private var mommyFadeJob: Job? = null
    private var bgEventFadeJob: Job? = null
    private var taserPlayJob: Job? = null
    @Volatile
    private var activeTaserTrack: AudioTrack? = null

    @Volatile
    private var currentMomWherePan = 0f

    @Volatile
    private var currentMommyPan = 0f

    @Volatile
    private var currentBgEventPan = 0f

    @Volatile
    private var currentBgEventEnv = 0f

    @Volatile
    private var currentBgEventPeakGain = 0.60f

    @Volatile
    var momWherePlayCount: Int = 0
        private set

    @Volatile
    var mommyHorrorPlayCount: Int = 0
        private set

    @Volatile
    var scaryLaughPlayCount: Int = 0
        private set

    @Volatile
    var womanScreamPlayCount: Int = 0
        private set

    @Volatile
    var horrorWindPlayCount: Int = 0
        private set

    @Volatile
    var iSeeYouPlayCount: Int = 0
        private set

    @Volatile
    private var momWhereCooldownSec: Float = 0f

    @Volatile
    private var mommyHorrorCooldownSec: Float = 0f

    @Volatile
    private var scaryLaughCooldownSec: Float = 0f

    @Volatile
    private var womanScreamCooldownSec: Float = 0f

    @Volatile
    private var horrorWindCooldownSec: Float = 0f

    @Volatile
    private var iSeeYouCooldownSec: Float = 0f

    @Volatile
    private var horrorVoiceGapSec: Float = 45f

    @Volatile
    var isMomWherePlaying: Boolean = false
        private set

    @Volatile
    var isMommyHorrorPlaying: Boolean = false
        private set

    @Volatile
    var isBgEventPlaying: Boolean = false
        private set

    @Volatile
    var activeBgEventKey: String? = null
        private set

    @Volatile
    var isJumpscareScreamPlaying: Boolean = false
        private set

    @Volatile
    var isForgivePleaPlaying: Boolean = false
        private set

    @Volatile
    var isForgivePleaCompleted: Boolean = false
        private set

    @Volatile
    private var forgivePleaDurationSec: Float = 3.0f

    @Volatile
    private var startupVoiceCompleted = false

    @Volatile
    var gameplayMusicEnabled: Boolean = false
        private set

    val isMomAudioPlaying: Boolean
        get() = isMomWherePlaying || isMommyHorrorPlaying

    companion object {
        const val MAX_AMBIENT_VOICE_PLAYS_PER_GAME = 2
        const val MAX_SCARY_LAUGH_PLAYS_PER_GAME = 1
        const val MAX_WOMAN_SCREAM_PLAYS_PER_GAME = 1
        const val MAX_HORROR_WIND_PLAYS_PER_GAME = 2
        const val MAX_I_SEE_YOU_PLAYS_PER_GAME = 1
        const val AMBIENT_VOICE_COOLDOWN_SEC = 210f
        const val INITIAL_HORROR_VOICE_DELAY_SEC = 45f
        const val SHARED_VOICE_GAP_SEC = 55f
        const val SCARY_LAUGH_MIN_HASEEB_DIST = 8.5f
        const val JUMPSCARE_CHANCE = 0.60f
        const val MOM_WHERE_FADE_IN_MS = 450L
        const val MOM_WHERE_FADE_OUT_MS = 2000L
        const val MOMMY_HORROR_FADE_IN_MS = 450L
        const val MOMMY_HORROR_FADE_OUT_MS = 4000L
        const val AMBIENT_NOISE_FADE_OUT_MS = 2500L
        const val HUNT_AMBIENT_DUCK_GAIN = 0.22f
        const val HUNT_AMBIENT_DUCK_DOWN_MS = 450L
        const val HUNT_AMBIENT_DUCK_UP_MS = 750L
        private const val RANDOM_VOICE_RATE_PER_SEC = 0.0055f
        private const val TASER_SAMPLE_RATE = 22050
        private const val TASER_DURATION_SEC = 2.2f
    }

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
    private var jumpscareScreamId = 0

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
        synchronized(activeReverbs) {
            if (activeReverbs.size >= 8) return
        }
        runCatching {
            val reverb = PresetReverb(0, audioSessionId).apply {
                this.preset = preset
                enabled = true
            }
            synchronized(activeReverbs) {
                if (activeReverbs.size < 8) {
                    activeReverbs.add(reverb)
                } else {
                    runCatching { reverb.release() }
                }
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
            jumpscareScreamId = pool.load(context, R.raw.sfx_jumpscare_scream, 1)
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
                if (isMomWherePlaying) {
                    applyMomWhereVolume()
                }
                if (isMommyHorrorPlaying) {
                    applyMommyVolume()
                }
                if (isBgEventPlaying) {
                    applyBgEventVolume()
                }
                if (isForgivePleaPlaying) {
                    val fv = field.coerceIn(0.80f, 1f)
                    forgivePleaPlayer?.setVolume(fv, fv)
                }
                balconyAudioPlayer?.let { bp ->
                    val bv = field.coerceIn(0.78f, 1f)
                    bp.setVolume(bv, bv)
                }
                if (isJumpscareScreamPlaying) {
                    val jv = field.coerceIn(0.75f, 1f)
                    jumpscareScreamPlayer?.setVolume(jv, jv)
                    val sid = jumpscareScreamStreamId
                    if (sid != 0) {
                        soundPool?.setVolume(sid, jv, jv)
                    }
                }
            }
        }

    @Volatile
    var musicVolume: Float = 0.92f
        set(value) {
            field = value.coerceIn(0f, 1f)
            applyMenuVolume(currentMenuGain * field)
            applyHuntVolume(currentHuntGain * field)
            applyAmbientVolume(currentAmbientGain * currentAmbientDuck * field, currentAmbientPan)
        }

    fun updateSpatialListener(
        pos: Vec3,
        yawDeg: Float,
        @Suppress("UNUSED_PARAMETER") isOutdoors: Boolean = false,
        lineOfSightFn: ((Vec3, Vec3) -> Boolean)? = null
    ) {
        listenerX = pos.x
        listenerY = pos.y
        listenerZ = pos.z
        listenerYawDeg = yawDeg
        if (lineOfSightFn != null) {
            occlusionLosFn = lineOfSightFn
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
                if (inGame && !gameplayMusicEnabled) {
                    fadeMenuGainTo(0f, durationMs = 280L)
                } else if (!player.isPlaying) {
                    currentMenuGain = 0f
                    applyMenuVolume(0f)
                    player.start()
                    fadeMenuGainTo(targetGain, durationMs = if (inGame) 900L else 520L)
                } else {
                    fadeMenuGainTo(targetGain, durationMs = if (inGame) 1100L else 520L)
                }
            }
        }
    }

    fun setGameplayMusicEnabled(enabled: Boolean) {
        gameplayMusicEnabled = enabled
        if (isInGameMode && !isPausedOrStopped) {
            if (enabled) {
                startMenuMusic(inGame = true)
            } else {
                fadeMenuGainTo(0f, durationMs = 280L)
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
            fadeOutAndReleaseAmbientNoise(durationMs = 420L)
            return
        }

        randomNoiseJob = scope.launch {
            var nextIndex = Random.nextInt(2)
            while (isActive && isRandomNoisesActive) {
                // Rare, generously spaced ambient noises — never obligated to play every match
                val waitMs = Random.nextLong(75_000L, 150_000L)
                delay(waitMs)
                if (!isActive || !isRandomNoisesActive) break
                if (isHuntMusicPlaying || isAnySpecialHorrorAudioActive() || isPausedOrStopped) continue
                if (ambientNoisePlayer != null || dayShowingPlayer != null || wakeUpBedPlayer != null) continue
                if (horrorVoiceGapSec > 0f) continue
                if (Random.nextFloat() < 0.45f) continue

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
            // Smoothly duck any already-playing bg audio event quieter instead of cutting it off
            fadeAmbientDuckTo(HUNT_AMBIENT_DUCK_GAIN, durationMs = HUNT_AMBIENT_DUCK_DOWN_MS)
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
        } else {
            // Smoothly fade any still-playing bg audio event back in once the chase ends
            fadeAmbientDuckTo(1.0f, durationMs = HUNT_AMBIENT_DUCK_UP_MS)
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
        ambientDuckFadeJob?.cancel()
        pauseFadeJob?.cancel()

        if (immediate) {
            pauseAllTracksImmediately()
            pauseStartupAhtmgVoice()
            stopWakeAndDayCues()
            stopAllSpecialHorrorAudio()
            return
        }

        pauseStartupAhtmgVoice()
        stopWakeAndDayCues()
        stopAllSpecialHorrorAudio()

        pauseFadeJob = scope.launch {
            val startMenu = currentMenuGain
            val startHunt = currentHuntGain
            val startAmbient = currentAmbientGain
            val steps = 16
            val stepDelay = 20L // ~320ms smooth fade out
            for (i in 1..steps) {
                if (!isActive || !isPausedOrStopped) return@launch
                val rem = 1f - (i.toFloat() / steps)
                currentMenuGain = startMenu * rem
                currentHuntGain = startHunt * rem
                currentAmbientGain = startAmbient * rem
                applyMenuVolume(currentMenuGain * musicVolume)
                applyHuntVolume(currentHuntGain * musicVolume)
                applyAmbientVolume(currentAmbientGain * currentAmbientDuck * musicVolume, currentAmbientPan)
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
    }

    fun resumeGameplayAudio(inGame: Boolean, isHunting: Boolean) {
        isPausedOrStopped = false
        pauseFadeJob?.cancel()
        pauseFadeJob = null
        currentAmbientDuck = if (isHunting) HUNT_AMBIENT_DUCK_GAIN else 1f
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
        ambientDuckFadeJob?.cancel()
        currentAmbientDuck = 1f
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

        synchronized(activeReverbs) {
            for (rev in activeReverbs) {
                runCatching { rev.release() }
            }
            activeReverbs.clear()
        }

        stopStartupAhtmgVoice()
        stopWakeAndDayCues()
        stopAllSpecialHorrorAudio()
        stopTaserTrack()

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
        jumpscareScreamId = 0
        jumpscareScreamStreamId = 0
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
            !gameplayMusicEnabled -> 0f
            isAnySpecialHorrorAudioActive() -> 0.14f
            isHuntMusicPlaying -> 0.14f
            else -> 0.46f
        }
    }

    private fun applyMenuVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        runCatching { menuThemePlayer?.setVolume(clamped, clamped) }
    }

    private fun applyHuntVolume(vol: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        runCatching { huntMediaPlayer?.setVolume(clamped, clamped) }
    }

    private fun applyAmbientVolume(vol: Float, pan: Float) {
        val clamped = vol.coerceIn(0f, 1f)
        val absPan = abs(pan).coerceIn(0f, 1f)
        val left = (clamped * if (pan >= 0f) (1f - absPan * 0.65f) else 1f).coerceIn(0f, 1f)
        val right = (clamped * if (pan <= 0f) (1f - absPan * 0.65f) else 1f).coerceIn(0f, 1f)
        runCatching { ambientNoisePlayer?.setVolume(left, right) }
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
            }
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
                applyAmbientVolume(currentAmbientGain * currentAmbientDuck * musicVolume, currentAmbientPan)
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

    private fun computeStereoPanGains(gain: Float, pan: Float): Pair<Float, Float> {
        val clamped = gain.coerceIn(0f, 1f)
        val absPan = abs(pan).coerceIn(0f, 1f)
        val left = (clamped * if (pan >= 0f) (1f - absPan * 0.72f) else 1f).coerceIn(0f, 1f)
        val right = (clamped * if (pan <= 0f) (1f - absPan * 0.72f) else 1f).coerceIn(0f, 1f)
        return left to right
    }

    private fun applyMomWhereVolume() {
        val (l, r) = computeStereoPanGains(0.95f * sfxVolume * currentMomWhereEnv * currentAmbientDuck, currentMomWherePan)
        runCatching { momWherePlayer?.setVolume(l, r) }
    }

    private fun applyMommyVolume() {
        val (l, r) = computeStereoPanGains(0.94f * sfxVolume * currentMommyEnv * currentAmbientDuck, currentMommyPan)
        runCatching { mommyHorrorPlayer?.setVolume(l, r) }
    }

    private fun applyBgEventVolume() {
        val (l, r) = computeStereoPanGains(currentBgEventPeakGain * sfxVolume * currentBgEventEnv * currentAmbientDuck, currentBgEventPan)
        runCatching { bgEventPlayer?.setVolume(l, r) }
    }

    private fun fadeAmbientDuckTo(targetDuck: Float, durationMs: Long) {
        ambientDuckFadeJob?.cancel()
        ambientDuckFadeJob = scope.launch {
            val startDuck = currentAmbientDuck
            val steps = (durationMs / 25L).toInt().coerceAtLeast(1)
            val stepDelay = (durationMs / steps).coerceAtLeast(16L)
            for (i in 1..steps) {
                if (!isActive || isPausedOrStopped) return@launch
                val t = i.toFloat() / steps
                currentAmbientDuck = startDuck + (targetDuck - startDuck) * t
                applyAmbientVolume(currentAmbientGain * currentAmbientDuck * musicVolume, currentAmbientPan)
                applyMomWhereVolume()
                applyMommyVolume()
                applyBgEventVolume()
                delay(stepDelay)
            }
            currentAmbientDuck = targetDuck
            applyAmbientVolume(currentAmbientGain * currentAmbientDuck * musicVolume, currentAmbientPan)
            applyMomWhereVolume()
            applyMommyVolume()
            applyBgEventVolume()
        }
    }

    private fun playOneShotAmbientMp3(resId: Int) {
        ambientFadeJob?.cancel()
        horrorVoiceGapSec = maxOf(horrorVoiceGapSec, SHARED_VOICE_GAP_SEC)
        runCatching {
            ambientNoisePlayer?.stop()
            ambientNoisePlayer?.release()
            val mp = createMediaPlayerWithSpatial(resId, looping = false) ?: return@runCatching
            attachManorReverb(mp.audioSessionId, PresetReverb.PRESET_LARGEHALL)
            currentAmbientPan = (Random.nextFloat() * 1.4f - 0.7f).coerceIn(-0.7f, 0.7f)
            currentAmbientGain = 0f
            mp.setVolume(0f, 0f)
            mp.setOnCompletionListener { completed ->
                if (ambientNoisePlayer === completed) {
                    ambientFadeJob?.cancel()
                    ambientFadeJob = null
                    ambientNoisePlayer = null
                    currentAmbientGain = 0f
                    horrorVoiceGapSec = maxOf(horrorVoiceGapSec, SHARED_VOICE_GAP_SEC)
                }
                runCatching { completed.release() }
            }
            ambientNoisePlayer = mp
            mp.start()
            ambientFadeJob = scope.launch {
                val durationMs = runCatching { mp.duration.toLong() }.getOrDefault(0L)
                val fadeInMs = 520L
                val peakGain = 0.78f
                while (isActive && isRandomNoisesActive && !isPausedOrStopped && ambientNoisePlayer === mp) {
                    if (isAnySpecialHorrorAudioActive()) {
                        stopAmbientNoiseImmediate()
                        return@launch
                    }
                    val posMs = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                    val fadeIn = (posMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
                    val fadeOut = if (durationMs > AMBIENT_NOISE_FADE_OUT_MS) {
                        val remaining = (durationMs - posMs).coerceAtLeast(0L)
                        if (remaining < AMBIENT_NOISE_FADE_OUT_MS) {
                            val linear = (remaining.toFloat() / AMBIENT_NOISE_FADE_OUT_MS.toFloat()).coerceIn(0f, 1f)
                            linear * linear
                        } else 1f
                    } else 1f
                    currentAmbientGain = peakGain * minOf(fadeIn, fadeOut)
                    applyAmbientVolume(currentAmbientGain * currentAmbientDuck * musicVolume, currentAmbientPan)
                    delay(40L)
                }
            }
        }
    }

    private fun stopAmbientNoiseImmediate() {
        ambientFadeJob?.cancel()
        ambientFadeJob = null
        currentAmbientGain = 0f
        val player = ambientNoisePlayer
        ambientNoisePlayer = null
        runCatching {
            if (player?.isPlaying == true) player.stop()
            player?.release()
        }
    }

    // =========================================================================
    // SPECIAL HORROR AUDIO (ZERO-OVERLAP COORDINATED)
    // =========================================================================
    fun isAnySpecialHorrorAudioActive(): Boolean {
        return isMomWherePlaying || isMommyHorrorPlaying || isBgEventPlaying || isJumpscareScreamPlaying || isForgivePleaPlaying
    }

    fun getMomWhereCooldownRemainingSec(): Float = momWhereCooldownSec

    fun getMommyHorrorCooldownRemainingSec(): Float = mommyHorrorCooldownSec

    fun getScaryLaughCooldownRemainingSec(): Float = scaryLaughCooldownSec

    fun getForgivePleaDurationSec(): Float = forgivePleaDurationSec

    fun resetHorrorEventState() {
        ambientDuckFadeJob?.cancel()
        ambientDuckFadeJob = null
        currentAmbientDuck = 1f
        stopAllSpecialHorrorAudio()
        stopAmbientNoiseImmediate()
        momWherePlayCount = 0
        mommyHorrorPlayCount = 0
        scaryLaughPlayCount = 0
        womanScreamPlayCount = 0
        horrorWindPlayCount = 0
        iSeeYouPlayCount = 0
        momWhereCooldownSec = 0f
        mommyHorrorCooldownSec = 0f
        scaryLaughCooldownSec = 0f
        womanScreamCooldownSec = 0f
        horrorWindCooldownSec = 0f
        iSeeYouCooldownSec = 0f
        horrorVoiceGapSec = INITIAL_HORROR_VOICE_DELAY_SEC
        isForgivePleaCompleted = false
    }

    fun stopAllAmbientHorrorAudio() {
        stopAmbientNoiseImmediate()
        stopMomWhereImmediate()
        stopMommyHorrorImmediate()
        stopBgEventImmediate()
    }

    fun stopAllSpecialHorrorAudio() {
        stopMomWhereImmediate()
        stopMommyHorrorImmediate()
        stopBgEventImmediate()
        stopJumpscareScreamImmediate()
        stopForgivePleaImmediate()
        stopBalconyAudioImmediate()
        restoreMenuDuckIfNeeded()
    }

    private fun restoreMenuDuckIfNeeded() {
        if (menuThemePlayer != null && !isPausedOrStopped && !isAnySpecialHorrorAudioActive()) {
            fadeMenuGainTo(computeTargetMenuGain(), durationMs = 650L)
        }
    }

    private fun stopMomWhereImmediate() {
        momWhereFadeJob?.cancel()
        momWhereFadeJob = null
        currentMomWhereEnv = 0f
        val player = momWherePlayer
        momWherePlayer = null
        val wasPlaying = isMomWherePlaying
        isMomWherePlaying = false
        runCatching {
            if (player?.isPlaying == true) player.stop()
            player?.release()
        }
        if (wasPlaying) {
            horrorVoiceGapSec = maxOf(horrorVoiceGapSec, SHARED_VOICE_GAP_SEC)
        }
    }

    private fun stopMommyHorrorImmediate() {
        mommyFadeJob?.cancel()
        mommyFadeJob = null
        currentMommyEnv = 0f
        val player = mommyHorrorPlayer
        mommyHorrorPlayer = null
        val wasPlaying = isMommyHorrorPlaying
        isMommyHorrorPlaying = false
        runCatching {
            if (player?.isPlaying == true) player.stop()
            player?.release()
        }
        if (wasPlaying) {
            horrorVoiceGapSec = maxOf(horrorVoiceGapSec, SHARED_VOICE_GAP_SEC)
        }
    }

    fun stopJumpscareScreamImmediate() {
        jumpscareClearJob?.cancel()
        jumpscareClearJob = null
        val sid = jumpscareScreamStreamId
        jumpscareScreamStreamId = 0
        if (sid != 0) {
            runCatching { soundPool?.stop(sid) }
        }
        val player = jumpscareScreamPlayer
        jumpscareScreamPlayer = null
        isJumpscareScreamPlaying = false
        runCatching {
            if (player?.isPlaying == true) player.stop()
            player?.release()
        }
        restoreMenuDuckIfNeeded()
    }

    fun stopForgivePleaImmediate() {
        val player = forgivePleaPlayer
        forgivePleaPlayer = null
        isForgivePleaPlaying = false
        runCatching {
            if (player?.isPlaying == true) player.stop()
            player?.release()
        }
        restoreMenuDuckIfNeeded()
    }

    fun stopBalconyAudioImmediate() {
        val player = balconyAudioPlayer
        balconyAudioPlayer = null
        runCatching {
            if (player?.isPlaying == true) player.stop()
            player?.release()
        }
    }

    private fun stopBgEventImmediate() {
        bgEventFadeJob?.cancel()
        bgEventFadeJob = null
        currentBgEventEnv = 0f
        val player = bgEventPlayer
        bgEventPlayer = null
        val wasPlaying = isBgEventPlaying
        isBgEventPlaying = false
        activeBgEventKey = null
        runCatching {
            if (player?.isPlaying == true) player.stop()
            player?.release()
        }
        if (wasPlaying) {
            horrorVoiceGapSec = maxOf(horrorVoiceGapSec, SHARED_VOICE_GAP_SEC)
        }
    }

    /**
     * Ticks cooldowns and rarely triggers one spatialized, Dolby-aware background horror event
     * with generous spacing (45s startup delay, 55s shared quiet gap, 210s per-clip cooldown)
     * and zero overlap with any other audio event, hunt music, or cutscene.
     * `scary_laugh` only triggers when Haseeb is far away (>= 8.5m).
     */
    fun tickRandomHorrorVoices(
        dt: Float,
        canTrigger: Boolean,
        haseebDistance: Float = Float.POSITIVE_INFINITY,
        randomFloat: (() -> Float)? = null
    ): String? {
        if (dt <= 0f) return null
        if (!isMomWherePlaying && momWhereCooldownSec > 0f) {
            momWhereCooldownSec = (momWhereCooldownSec - dt).coerceAtLeast(0f)
        }
        if (!isMommyHorrorPlaying && mommyHorrorCooldownSec > 0f) {
            mommyHorrorCooldownSec = (mommyHorrorCooldownSec - dt).coerceAtLeast(0f)
        }
        if (activeBgEventKey != "scary_laugh" && scaryLaughCooldownSec > 0f) {
            scaryLaughCooldownSec = (scaryLaughCooldownSec - dt).coerceAtLeast(0f)
        }
        if (activeBgEventKey != "woman_scream" && womanScreamCooldownSec > 0f) {
            womanScreamCooldownSec = (womanScreamCooldownSec - dt).coerceAtLeast(0f)
        }
        if (activeBgEventKey != "horror_wind" && horrorWindCooldownSec > 0f) {
            horrorWindCooldownSec = (horrorWindCooldownSec - dt).coerceAtLeast(0f)
        }
        if (activeBgEventKey != "i_see_you" && iSeeYouCooldownSec > 0f) {
            iSeeYouCooldownSec = (iSeeYouCooldownSec - dt).coerceAtLeast(0f)
        }
        if (!isAnySpecialHorrorAudioActive() && ambientNoisePlayer == null && horrorVoiceGapSec > 0f) {
            horrorVoiceGapSec = (horrorVoiceGapSec - dt).coerceAtLeast(0f)
        }

        if (!canTrigger || isPausedOrStopped || isHuntMusicPlaying) return null
        if (isAnySpecialHorrorAudioActive() || ambientNoisePlayer != null) return null
        if (dayShowingPlayer != null || wakeUpBedPlayer != null) return null
        if (horrorVoiceGapSec > 0f) return null

        val eligible = ArrayList<String>(6)
        if (momWherePlayCount < MAX_AMBIENT_VOICE_PLAYS_PER_GAME && momWhereCooldownSec <= 0f) {
            eligible.add("mom_where")
        }
        if (mommyHorrorPlayCount < MAX_AMBIENT_VOICE_PLAYS_PER_GAME && mommyHorrorCooldownSec <= 0f) {
            eligible.add("mommy_horror")
        }
        if (scaryLaughPlayCount < MAX_SCARY_LAUGH_PLAYS_PER_GAME &&
            scaryLaughCooldownSec <= 0f &&
            haseebDistance >= SCARY_LAUGH_MIN_HASEEB_DIST
        ) {
            eligible.add("scary_laugh")
        }
        if (womanScreamPlayCount < MAX_WOMAN_SCREAM_PLAYS_PER_GAME && womanScreamCooldownSec <= 0f) {
            eligible.add("woman_scream")
        }
        if (horrorWindPlayCount < MAX_HORROR_WIND_PLAYS_PER_GAME && horrorWindCooldownSec <= 0f) {
            eligible.add("horror_wind")
        }
        if (iSeeYouPlayCount < MAX_I_SEE_YOU_PLAYS_PER_GAME && iSeeYouCooldownSec <= 0f) {
            eligible.add("i_see_you")
        }
        if (eligible.isEmpty()) return null

        val nextRand = randomFloat ?: { Random.nextFloat() }
        val threshold = (RANDOM_VOICE_RATE_PER_SEC * dt).coerceIn(0f, 1f)
        if (nextRand() >= threshold) return null

        val pickIdx = (nextRand() * eligible.size).toInt().coerceIn(0, eligible.lastIndex)
        val picked = eligible[pickIdx]
        val started = playBgEventByKey(picked)
        return if (started) picked else null
    }

    /**
     * Immediately triggers a specific (or random) spatialized horror audio event for sandbox/mod testing.
     * Bypasses rare cooldowns and per-game play caps, cleanly stopping any currently active event first.
     */
    fun playForcedBgEvent(key: String = "random"): String? {
        if (isPausedOrStopped) return null
        val allKeys = listOf(
            "scary_laugh",
            "woman_scream",
            "horror_wind",
            "i_see_you",
            "mom_where",
            "mommy_horror"
        )
        val picked = if (key == "random" || key !in allKeys) {
            allKeys[Random.nextInt(allKeys.size)]
        } else {
            key
        }
        stopAllAmbientHorrorAudio()
        return if (playBgEventByKey(picked)) picked else null
    }

    private fun playBgEventByKey(picked: String): Boolean = when (picked) {
        "mom_where" -> playMomWhereWereYou()
        "mommy_horror" -> playMommyHorror()
        "scary_laugh" -> playSpatialBgEvent(
            key = "scary_laugh",
            resId = R.raw.bg_scary_laugh,
            contentType = AudioAttributes.CONTENT_TYPE_SONIFICATION,
            reverbPreset = PresetReverb.PRESET_LARGEHALL,
            peakGain = 0.46f,
            fadeInMs = 600L,
            fadeOutMs = 3000L,
            distant = true,
            panSweep = false
        )
        "woman_scream" -> playSpatialBgEvent(
            key = "woman_scream",
            resId = R.raw.bg_woman_scream,
            contentType = AudioAttributes.CONTENT_TYPE_SONIFICATION,
            reverbPreset = PresetReverb.PRESET_LARGEHALL,
            peakGain = 0.62f,
            fadeInMs = 180L,
            fadeOutMs = 1200L,
            distant = true,
            panSweep = false
        )
        "horror_wind" -> playSpatialBgEvent(
            key = "horror_wind",
            resId = R.raw.bg_horror_wind,
            contentType = AudioAttributes.CONTENT_TYPE_MUSIC,
            reverbPreset = PresetReverb.PRESET_LARGEROOM,
            peakGain = 0.58f,
            fadeInMs = 1100L,
            fadeOutMs = 2600L,
            distant = false,
            panSweep = true
        )
        "i_see_you" -> playSpatialBgEvent(
            key = "i_see_you",
            resId = R.raw.bg_i_see_you,
            contentType = AudioAttributes.CONTENT_TYPE_SPEECH,
            reverbPreset = PresetReverb.PRESET_MEDIUMROOM,
            peakGain = 0.66f,
            fadeInMs = 350L,
            fadeOutMs = 1400L,
            distant = false,
            panSweep = false
        )
        else -> false
    }

    private fun playSpatialBgEvent(
        key: String,
        resId: Int,
        contentType: Int,
        reverbPreset: Short,
        peakGain: Float,
        fadeInMs: Long,
        fadeOutMs: Long,
        distant: Boolean,
        panSweep: Boolean
    ): Boolean {
        if (isPausedOrStopped || isHuntMusicPlaying || isAnySpecialHorrorAudioActive()) return false
        stopAmbientNoiseImmediate()
        when (key) {
            "scary_laugh" -> {
                if (scaryLaughPlayCount >= MAX_SCARY_LAUGH_PLAYS_PER_GAME || scaryLaughCooldownSec > 0f) return false
                scaryLaughPlayCount++
                scaryLaughCooldownSec = AMBIENT_VOICE_COOLDOWN_SEC
            }
            "woman_scream" -> {
                if (womanScreamPlayCount >= MAX_WOMAN_SCREAM_PLAYS_PER_GAME || womanScreamCooldownSec > 0f) return false
                womanScreamPlayCount++
                womanScreamCooldownSec = AMBIENT_VOICE_COOLDOWN_SEC
            }
            "horror_wind" -> {
                if (horrorWindPlayCount >= MAX_HORROR_WIND_PLAYS_PER_GAME || horrorWindCooldownSec > 0f) return false
                horrorWindPlayCount++
                horrorWindCooldownSec = AMBIENT_VOICE_COOLDOWN_SEC
            }
            "i_see_you" -> {
                if (iSeeYouPlayCount >= MAX_I_SEE_YOU_PLAYS_PER_GAME || iSeeYouCooldownSec > 0f) return false
                iSeeYouPlayCount++
                iSeeYouCooldownSec = AMBIENT_VOICE_COOLDOWN_SEC
            }
            else -> return false
        }

        horrorVoiceGapSec = SHARED_VOICE_GAP_SEC
        isBgEventPlaying = true
        activeBgEventKey = key
        currentBgEventPeakGain = peakGain
        currentBgEventEnv = 0f
        val side = if (Random.nextBoolean()) 1f else -1f
        val basePan = if (distant) side * (0.68f + Random.nextFloat() * 0.24f) else side * (0.48f + Random.nextFloat() * 0.34f)
        currentBgEventPan = basePan.coerceIn(-0.92f, 0.92f)

        if (menuThemePlayer != null && !isPausedOrStopped) {
            fadeMenuGainTo(computeTargetMenuGain(), durationMs = 350L)
        }

        val mp = createPreparedSpeechOrAudioPlayer(resId = resId, contentType = contentType)
        if (mp == null) {
            isBgEventPlaying = false
            activeBgEventKey = null
            restoreMenuDuckIfNeeded()
            return true
        }
        runCatching {
            attachManorReverb(mp.audioSessionId, reverbPreset)
            mp.setVolume(0f, 0f)
            mp.setOnCompletionListener { completed ->
                bgEventFadeJob?.cancel()
                bgEventFadeJob = null
                currentBgEventEnv = 0f
                runCatching { completed.release() }
                if (bgEventPlayer === completed) {
                    bgEventPlayer = null
                    isBgEventPlaying = false
                    activeBgEventKey = null
                    horrorVoiceGapSec = maxOf(horrorVoiceGapSec, SHARED_VOICE_GAP_SEC)
                    restoreMenuDuckIfNeeded()
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                bgEventFadeJob?.cancel()
                bgEventFadeJob = null
                currentBgEventEnv = 0f
                runCatching { failed.release() }
                if (bgEventPlayer === failed) {
                    bgEventPlayer = null
                    isBgEventPlaying = false
                    activeBgEventKey = null
                    horrorVoiceGapSec = maxOf(horrorVoiceGapSec, SHARED_VOICE_GAP_SEC)
                    restoreMenuDuckIfNeeded()
                }
                true
            }
            bgEventPlayer = mp
            mp.start()

            bgEventFadeJob?.cancel()
            bgEventFadeJob = scope.launch {
                val durationMs = runCatching { mp.duration.toLong() }.getOrDefault(0L)
                while (isActive && bgEventPlayer === mp && isBgEventPlaying) {
                    val posMs = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                    if (panSweep && durationMs > 0L) {
                        val frac = (posMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        currentBgEventPan = (-side * 0.78f) + (side * 1.56f * frac)
                    }
                    val fadeIn = if (fadeInMs > 0L) {
                        (posMs.toFloat() / fadeInMs.toFloat()).coerceIn(0f, 1f)
                    } else 1f
                    val fadeOut = if (durationMs > fadeOutMs) {
                        val remaining = (durationMs - posMs).coerceAtLeast(0L)
                        if (remaining < fadeOutMs) {
                            val linear = (remaining.toFloat() / fadeOutMs.toFloat()).coerceIn(0f, 1f)
                            linear * linear
                        } else 1f
                    } else 1f
                    currentBgEventEnv = minOf(fadeIn, fadeOut)
                    applyBgEventVolume()
                    delay(45L)
                }
            }
        }.onFailure {
            stopBgEventImmediate()
            restoreMenuDuckIfNeeded()
        }
        return true
    }

    private fun playMomWhereWereYou(): Boolean {
        if (isPausedOrStopped || isHuntMusicPlaying || isAnySpecialHorrorAudioActive()) return false
        if (momWherePlayCount >= MAX_AMBIENT_VOICE_PLAYS_PER_GAME || momWhereCooldownSec > 0f) return false
        stopAmbientNoiseImmediate()
        momWherePlayCount++
        momWhereCooldownSec = AMBIENT_VOICE_COOLDOWN_SEC
        horrorVoiceGapSec = SHARED_VOICE_GAP_SEC
        isMomWherePlaying = true
        currentMomWherePan = (Random.nextFloat() * 1.2f - 0.6f).coerceIn(-0.6f, 0.6f)

        if (menuThemePlayer != null && !isPausedOrStopped) {
            fadeMenuGainTo(computeTargetMenuGain(), durationMs = 350L)
        }

        val mp = createPreparedSpeechOrAudioPlayer(
            resId = R.raw.voice_mom_where_were_you,
            contentType = AudioAttributes.CONTENT_TYPE_SPEECH
        )
        if (mp == null) {
            // Keep state clean on headless/test devices without active audio codec
            isMomWherePlaying = false
            restoreMenuDuckIfNeeded()
            return true
        }
        runCatching {
            attachManorReverb(mp.audioSessionId, PresetReverb.PRESET_LARGEROOM)
            currentMomWhereEnv = 0f
            mp.setVolume(0f, 0f)
            mp.setOnCompletionListener { completed ->
                momWhereFadeJob?.cancel()
                momWhereFadeJob = null
                currentMomWhereEnv = 0f
                runCatching { completed.release() }
                if (momWherePlayer === completed) {
                    momWherePlayer = null
                    isMomWherePlaying = false
                    horrorVoiceGapSec = maxOf(horrorVoiceGapSec, SHARED_VOICE_GAP_SEC)
                    restoreMenuDuckIfNeeded()
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                momWhereFadeJob?.cancel()
                momWhereFadeJob = null
                currentMomWhereEnv = 0f
                runCatching { failed.release() }
                if (momWherePlayer === failed) {
                    momWherePlayer = null
                    isMomWherePlaying = false
                    horrorVoiceGapSec = maxOf(horrorVoiceGapSec, SHARED_VOICE_GAP_SEC)
                    restoreMenuDuckIfNeeded()
                }
                true
            }
            momWherePlayer = mp
            mp.start()

            // Smooth fade-in and quadratic fade-out over the final 2 seconds (multiplied by hunt ducking)
            momWhereFadeJob?.cancel()
            momWhereFadeJob = scope.launch {
                val durationMs = runCatching { mp.duration.toLong() }.getOrDefault(0L)
                while (isActive && momWherePlayer === mp && isMomWherePlaying) {
                    val posMs = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                    val fadeIn = if (MOM_WHERE_FADE_IN_MS > 0L) {
                        (posMs.toFloat() / MOM_WHERE_FADE_IN_MS.toFloat()).coerceIn(0f, 1f)
                    } else 1f
                    val fadeOut = if (durationMs > MOM_WHERE_FADE_OUT_MS) {
                        val remaining = (durationMs - posMs).coerceAtLeast(0L)
                        if (remaining < MOM_WHERE_FADE_OUT_MS) {
                            val linear = (remaining.toFloat() / MOM_WHERE_FADE_OUT_MS.toFloat()).coerceIn(0f, 1f)
                            linear * linear
                        } else 1f
                    } else 1f
                    currentMomWhereEnv = minOf(fadeIn, fadeOut)
                    applyMomWhereVolume()
                    delay(45L)
                }
            }
        }.onFailure {
            stopMomWhereImmediate()
            restoreMenuDuckIfNeeded()
        }
        return true
    }

    private fun playMommyHorror(): Boolean {
        if (isPausedOrStopped || isHuntMusicPlaying || isAnySpecialHorrorAudioActive()) return false
        if (mommyHorrorPlayCount >= MAX_AMBIENT_VOICE_PLAYS_PER_GAME || mommyHorrorCooldownSec > 0f) return false
        stopAmbientNoiseImmediate()
        mommyHorrorPlayCount++
        mommyHorrorCooldownSec = AMBIENT_VOICE_COOLDOWN_SEC
        horrorVoiceGapSec = SHARED_VOICE_GAP_SEC
        isMommyHorrorPlaying = true
        currentMommyPan = (Random.nextFloat() * 1.2f - 0.6f).coerceIn(-0.6f, 0.6f)

        if (menuThemePlayer != null && !isPausedOrStopped) {
            fadeMenuGainTo(computeTargetMenuGain(), durationMs = 350L)
        }

        val mp = createPreparedSpeechOrAudioPlayer(
            resId = R.raw.voice_mommy_horror,
            contentType = AudioAttributes.CONTENT_TYPE_SPEECH
        )
        if (mp == null) {
            isMommyHorrorPlaying = false
            restoreMenuDuckIfNeeded()
            return true
        }
        runCatching {
            attachManorReverb(mp.audioSessionId, PresetReverb.PRESET_LARGEHALL)
            currentMommyEnv = 0f
            mp.setVolume(0f, 0f)
            mp.setOnCompletionListener { completed ->
                mommyFadeJob?.cancel()
                mommyFadeJob = null
                currentMommyEnv = 0f
                runCatching { completed.release() }
                if (mommyHorrorPlayer === completed) {
                    mommyHorrorPlayer = null
                    isMommyHorrorPlaying = false
                    horrorVoiceGapSec = maxOf(horrorVoiceGapSec, SHARED_VOICE_GAP_SEC)
                    restoreMenuDuckIfNeeded()
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                mommyFadeJob?.cancel()
                mommyFadeJob = null
                currentMommyEnv = 0f
                runCatching { failed.release() }
                if (mommyHorrorPlayer === failed) {
                    mommyHorrorPlayer = null
                    isMommyHorrorPlaying = false
                    horrorVoiceGapSec = maxOf(horrorVoiceGapSec, SHARED_VOICE_GAP_SEC)
                    restoreMenuDuckIfNeeded()
                }
                true
            }
            mommyHorrorPlayer = mp
            mp.start()

            // Smooth fade-in and quadratic fade-out over the final 4 seconds (multiplied by hunt ducking)
            mommyFadeJob?.cancel()
            mommyFadeJob = scope.launch {
                val durationMs = runCatching { mp.duration.toLong() }.getOrDefault(0L)
                while (isActive && mommyHorrorPlayer === mp && isMommyHorrorPlaying) {
                    val posMs = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                    val fadeIn = if (MOMMY_HORROR_FADE_IN_MS > 0L) {
                        (posMs.toFloat() / MOMMY_HORROR_FADE_IN_MS.toFloat()).coerceIn(0f, 1f)
                    } else 1f
                    val fadeOut = if (durationMs > MOMMY_HORROR_FADE_OUT_MS) {
                        val remaining = (durationMs - posMs).coerceAtLeast(0L)
                        if (remaining < MOMMY_HORROR_FADE_OUT_MS) {
                            val linear = (remaining.toFloat() / MOMMY_HORROR_FADE_OUT_MS.toFloat()).coerceIn(0f, 1f)
                            linear * linear
                        } else 1f
                    } else 1f
                    currentMommyEnv = minOf(fadeIn, fadeOut)
                    applyMommyVolume()
                    delay(45L)
                }
            }
        }.onFailure {
            stopMommyHorrorImmediate()
            restoreMenuDuckIfNeeded()
        }
        return true
    }

    /**
     * Plays the jumpscare scream on Days 2..5 with a 60% chance.
     * NEVER plays on Day 1. Stops any overlapping ambient horror audio first.
     */
    fun tryPlayJumpscareScream(currentDay: Int, rollOverride: Float? = null): Boolean {
        if (currentDay !in 2..5) return false
        val roll = rollOverride ?: Random.nextFloat()
        if (roll >= JUMPSCARE_CHANCE) return false

        stopAllAmbientHorrorAudio()
        stopForgivePleaImmediate()
        stopJumpscareScreamImmediate()
        isJumpscareScreamPlaying = true

        if (menuThemePlayer != null && !isPausedOrStopped) {
            fadeMenuGainTo(computeTargetMenuGain(), durationMs = 120L)
        }

        val vol = sfxVolume.coerceIn(0.75f, 1f)
        val pool = soundPool
        val soundId = jumpscareScreamId
        if (pool != null && soundId != 0) {
            val streamId = runCatching {
                pool.play(soundId, vol, vol, 10, 0, 1.0f)
            }.getOrDefault(0)
            if (streamId != 0) {
                jumpscareScreamStreamId = streamId
                jumpscareClearJob = scope.launch {
                    delay(1450L)
                    if (jumpscareScreamStreamId == streamId) {
                        jumpscareScreamStreamId = 0
                        isJumpscareScreamPlaying = false
                        restoreMenuDuckIfNeeded()
                    }
                }
                return true
            }
        }

        // Reverb-free fallback MediaPlayer if SoundPool sample isn't ready yet
        val mp = runCatching {
            val afd = context.resources.openRawResourceFd(R.raw.sfx_jumpscare_scream)
            val created = MediaPlayer()
            created.setAudioAttributes(
                buildGameAudioAttributes(AudioAttributes.CONTENT_TYPE_SONIFICATION, spatialized = false)
            )
            created.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            created.prepare()
            created
        }.getOrElse {
            runCatching { MediaPlayer.create(context, R.raw.sfx_jumpscare_scream) }.getOrNull()
        }
        if (mp == null) {
            isJumpscareScreamPlaying = false
            return true
        }
        runCatching {
            mp.setVolume(vol, vol)
            mp.setOnCompletionListener { completed ->
                runCatching { completed.release() }
                if (jumpscareScreamPlayer === completed) {
                    jumpscareScreamPlayer = null
                    isJumpscareScreamPlaying = false
                    restoreMenuDuckIfNeeded()
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                runCatching { failed.release() }
                if (jumpscareScreamPlayer === failed) {
                    jumpscareScreamPlayer = null
                    isJumpscareScreamPlaying = false
                    restoreMenuDuckIfNeeded()
                }
                true
            }
            jumpscareScreamPlayer = mp
            mp.start()
        }.onFailure {
            stopJumpscareScreamImmediate()
        }
        return true
    }

    /**
     * Plays the Day 1 Kashmiri plea ("Haseeb, please forgive me").
     * Stops any overlapping ambient audio, hunt music, or scream first.
     */
    fun playDay1ForgivePlea(onCompleted: () -> Unit = {}): Boolean {
        stopAllAmbientHorrorAudio()
        stopJumpscareScreamImmediate()
        stopForgivePleaImmediate()
        stopWakeAndDayCues()
        isForgivePleaCompleted = false
        isForgivePleaPlaying = true

        if (menuThemePlayer != null && !isPausedOrStopped) {
            fadeMenuGainTo(computeTargetMenuGain(), durationMs = 180L)
        }

        val mp = createPreparedSpeechOrAudioPlayer(
            resId = R.raw.voice_haseeb_forgive_me,
            contentType = AudioAttributes.CONTENT_TYPE_SPEECH
        )
        if (mp == null) {
            forgivePleaDurationSec = 2.95f
            return false
        }
        runCatching {
            attachManorReverb(mp.audioSessionId, PresetReverb.PRESET_MEDIUMROOM)
            val durMs = mp.duration
            forgivePleaDurationSec = if (durMs > 200) durMs / 1000f else 2.95f
            val vol = sfxVolume.coerceIn(0.80f, 1f)
            mp.setVolume(vol, vol)
            mp.setOnCompletionListener { completed ->
                runCatching { completed.release() }
                if (forgivePleaPlayer === completed) {
                    forgivePleaPlayer = null
                    isForgivePleaPlaying = false
                    isForgivePleaCompleted = true
                    restoreMenuDuckIfNeeded()
                    onCompleted()
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                runCatching { failed.release() }
                if (forgivePleaPlayer === failed) {
                    forgivePleaPlayer = null
                    isForgivePleaPlaying = false
                    isForgivePleaCompleted = true
                    restoreMenuDuckIfNeeded()
                    onCompleted()
                }
                true
            }
            forgivePleaPlayer = mp
            mp.start()
        }.onFailure {
            stopForgivePleaImmediate()
            isForgivePleaCompleted = true
            onCompleted()
            return false
        }
        return true
    }

    private fun playBalconyClip(resId: Int, contentType: Int, reverbPreset: Short): Boolean {
        stopBalconyAudioImmediate()
        val mp = createPreparedSpeechOrAudioPlayer(resId = resId, contentType = contentType)
            ?: return false
        runCatching {
            attachManorReverb(mp.audioSessionId, reverbPreset)
            val vol = sfxVolume.coerceIn(0.78f, 1f)
            mp.setVolume(vol, vol)
            mp.setOnCompletionListener { completed ->
                runCatching { completed.release() }
                if (balconyAudioPlayer === completed) {
                    balconyAudioPlayer = null
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                runCatching { failed.release() }
                if (balconyAudioPlayer === failed) {
                    balconyAudioPlayer = null
                }
                true
            }
            balconyAudioPlayer = mp
            mp.start()
        }.onFailure {
            stopBalconyAudioImmediate()
            return false
        }
        return true
    }

    /** Player begging Haseeb not to throw them off the balcony while struggling. */
    fun playBalconyBegging(): Boolean =
        playBalconyClip(R.raw.sfx_haseeb_begging, AudioAttributes.CONTENT_TYPE_SPEECH, PresetReverb.PRESET_LARGEROOM)

    /** Bone fracture crunch triggered the instant the player slams into the ground. */
    fun playBoneFracture(): Boolean =
        playBalconyClip(R.raw.sfx_bone_fracture, AudioAttributes.CONTENT_TYPE_SONIFICATION, PresetReverb.PRESET_MEDIUMROOM)

    /** Injured groan triggered right after the player sees their own blood pooling. */
    fun playBalconyGroan(): Boolean =
        playBalconyClip(R.raw.sfx_balcony_groan, AudioAttributes.CONTENT_TYPE_SPEECH, PresetReverb.PRESET_MEDIUMROOM)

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
                attachManorReverb(audioSessionId, PresetReverb.PRESET_LARGEHALL)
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
                attachManorReverb(audioSessionId, PresetReverb.PRESET_MEDIUMROOM)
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
        val vol = (0.55f * sfxVolume).coerceIn(0f, 1f)
        playPoolSample(uiTapId, leftVol = vol, rightVol = vol, rate = 1.32f)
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
        // Real item drop / clatter sound plays cleanly on physical landing instead of synth whoosh
    }

    fun playPepperSpray() {
        // Intentionally silent rather than harsh synthesized white-noise burst
    }

    fun playTaserZap() {
        if (sfxVolume <= 0.01f) return
        // Crisp initial spark snap layered under the sustained electric buzz
        playShortCircuitSparks()
        stopTaserTrack()

        val vol = sfxVolume.coerceIn(0f, 1f)
        taserPlayJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val sampleRate = TASER_SAMPLE_RATE
                val totalSamples = (sampleRate * TASER_DURATION_SEC).toInt()
                val pcm = synthesizeTaserBuzzPcm(totalSamples, sampleRate, vol)

                val minBufBytes = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(2048)
                val attrs = buildGameAudioAttributes(
                    contentType = AudioAttributes.CONTENT_TYPE_SONIFICATION,
                    spatialized = true
                )
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(maxOf(minBufBytes, 4096))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                activeTaserTrack = track
                track.play()

                val chunkSize = 1024
                var offset = 0
                while (offset < pcm.size && isActive && activeTaserTrack === track) {
                    val count = minOf(chunkSize, pcm.size - offset)
                    val written = track.write(pcm, offset, count)
                    if (written <= 0) break
                    offset += written
                }

                if (activeTaserTrack === track) {
                    activeTaserTrack = null
                }
                runCatching {
                    track.stop()
                    track.release()
                }
            }
        }
    }

    private fun stopTaserTrack() {
        taserPlayJob?.cancel()
        taserPlayJob = null
        val track = activeTaserTrack
        activeTaserTrack = null
        if (track != null) {
            runCatching {
                track.pause()
                track.flush()
                track.stop()
                track.release()
            }
        }
    }

    /**
     * Synthesizes a sustained ~2.2s electric stun-taser buzz with sawtooth harmonics,
     * 22 Hz pulse chopping, high-voltage arc crackle bursts, and a slight trailing droop.
     */
    private fun synthesizeTaserBuzzPcm(totalSamples: Int, sampleRate: Int, masterVol: Float): ShortArray {
        val out = ShortArray(totalSamples)
        val rng = Random(System.nanoTime())
        val twoPi = Math.PI * 2.0
        var phase = 0.0
        var crackleBurstSamples = 0
        var crackleGain = 0f
        var prevNoise = 0f
        val attackSamples = (sampleRate * 0.035f).toInt().coerceAtLeast(1)
        val releaseSamples = (sampleRate * 0.220f).toInt().coerceAtLeast(1)
        val droopStart = (totalSamples * 0.80f).toInt()

        for (i in 0 until totalSamples) {
            val t = i.toFloat() / sampleRate.toFloat()
            val progress = i.toFloat() / totalSamples.toFloat()

            // Slight pitch wobble and trailing battery/trigger droop near the end
            val droop = if (i > droopStart) {
                val d = (i - droopStart).toFloat() / (totalSamples - droopStart).toFloat()
                1f - d * 0.24f
            } else {
                1f
            }
            val wobble = 1f + sin(t * 17.5f) * 0.035f + sin(t * 53.0f) * 0.02f
            val baseFreq = 108.0 * droop * wobble
            phase += twoPi * baseFreq / sampleRate
            if (phase >= twoPi) phase -= twoPi

            // Gritty sawtooth-like harmonic stack (1x..6x)
            val buzz =
                sin(phase) * 0.42 +
                sin(phase * 2.0) * 0.28 +
                sin(phase * 3.0) * 0.20 +
                sin(phase * 4.0) * 0.14 +
                sin(phase * 6.0) * 0.09

            // Pulsed HV discharge chopper (~22 Hz with brief stutter near release)
            val chopFreq = 22.0 * (if (progress > 0.78f) 0.72 else 1.0)
            val pulseWave = sin(twoPi * chopFreq * t)
            val chopper = 0.36f + 0.64f * ((pulseWave * 0.5 + 0.5).toFloat()).let { it * it }

            // Random high-voltage arc crackle bursts & micro-snaps
            if (crackleBurstSamples <= 0 && rng.nextFloat() < 0.011f) {
                crackleBurstSamples = rng.nextInt(18, 95)
                crackleGain = 0.28f + rng.nextFloat() * 0.52f
            }
            val white = rng.nextFloat() * 2f - 1f
            // Simple high-pass differencing yields sharp electric snap texture
            val hpNoise = (white - prevNoise * 0.72f)
            prevNoise = white
            val arc = if (crackleBurstSamples > 0) {
                crackleBurstSamples--
                hpNoise * crackleGain
            } else {
                hpNoise * 0.07f
            }

            // Smooth attack and release envelope (no clicks)
            val env = when {
                i < attackSamples -> i.toFloat() / attackSamples.toFloat()
                i > totalSamples - releaseSamples -> ((totalSamples - i).toFloat() / releaseSamples.toFloat()).coerceIn(0f, 1f)
                else -> 1f
            }
            val raw = (buzz.toFloat() * chopper * 0.74f + arc * 0.68f) * env * masterVol * 0.62f
            // Soft saturation clip for authentic electric bite without harsh digital wrap
            val shaped = kotlin.math.tanh(raw.toDouble()).toFloat()
            out[i] = (shaped * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    fun playShortCircuitSparks(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val rate = (0.96f + Random.nextFloat() * 0.08f).coerceIn(0.92f, 1.06f)
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.90f * sfxVolume, maxRange = 16.0f, applyOcclusion = false)
        playPoolSample(shortCircuitId, leftVol = l, rightVol = r, rate = rate)
    }

    fun playTvTapeInsert(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.85f * sfxVolume, maxRange = 10.0f, applyOcclusion = false)
        playPoolSample(smallCabinetOpenId, leftVol = l, rightVol = r, rate = 1.24f)
        playPoolSample(dropLightId, leftVol = (l * 0.65f).coerceIn(0f, 1f), rightVol = (r * 0.65f).coerceIn(0f, 1f), rate = 1.38f)
    }

    fun playTvStaticBurst(durationSec: Float = 1.35f) {
        if (sfxVolume <= 0.01f) return
        val vol = (0.34f * sfxVolume).coerceIn(0f, 1f)
        val sr = 22050
        val count = (sr * durationSec.coerceIn(0.3f, 2.5f)).toInt()
        Thread {
            runCatching {
                val pcm = ShortArray(count)
                var lp = 0f
                val rng = Random(System.nanoTime())
                for (i in 0 until count) {
                    val env = (i / (sr * 0.14f)).coerceIn(0f, 1f)
                    val hum = kotlin.math.sin(2.0 * kotlin.math.PI * 60.0 * i / sr).toFloat() * 0.14f
                    val white = (rng.nextFloat() * 2f - 1f)
                    lp = lp * 0.35f + white * 0.65f
                    val sample = ((lp * 0.72f + hum) * env * vol).coerceIn(-1f, 1f)
                    pcm[i] = (sample * Short.MAX_VALUE).toInt().toShort()
                }
                val track = android.media.AudioTrack.Builder()
                    .setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_GAME)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        android.media.AudioFormat.Builder()
                            .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(android.media.AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep((durationSec * 1000f).toLong() + 120L)
                track.stop()
                track.release()
            }
        }.start()
    }

    fun playTvTapeBlast(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.98f * sfxVolume, maxRange = 16.0f, applyOcclusion = false)
        playPoolSample(shortCircuitId, leftVol = l, rightVol = r, rate = 0.86f)
        playPoolSample(dropHeavyId, leftVol = l, rightVol = r, rate = 0.68f)
        // Quick low thump + crackling hiss tail
        val vol = (0.48f * sfxVolume).coerceIn(0f, 1f)
        val sr = 22050
        val count = (sr * 0.85f).toInt()
        Thread {
            runCatching {
                val pcm = ShortArray(count)
                val rng = Random(System.nanoTime())
                var phase = 0.0
                for (i in 0 until count) {
                    val t = i.toFloat() / sr
                    val boomEnv = kotlin.math.exp(-t * 9.5f)
                    val freq = 110.0 * kotlin.math.exp(-t * 5.0)
                    phase += 2.0 * kotlin.math.PI * freq / sr
                    val boom = kotlin.math.sin(phase).toFloat() * boomEnv * 0.85f
                    val crackleEnv = kotlin.math.exp(-t * 3.8f)
                    val spark = (rng.nextFloat() * 2f - 1f) * crackleEnv * 0.55f
                    pcm[i] = ((boom + spark) * vol).coerceIn(-1f, 1f).let { (it * Short.MAX_VALUE).toInt().toShort() }
                }
                val track = android.media.AudioTrack.Builder()
                    .setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_GAME)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        android.media.AudioFormat.Builder()
                            .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(android.media.AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(980L)
                track.stop()
                track.release()
            }
        }.start()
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
        val vol = (0.44f * sfxVolume).coerceIn(0f, 1f)
        playPoolSample(uiTapId, leftVol = vol, rightVol = vol, rate = 1.15f)
    }

    fun playDropItem(itemType: ItemType? = null, lightImpact: Boolean = false, sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val baseVol = (if (lightImpact) 0.50f else 0.88f) * sfxVolume
        val jitter = Random.nextFloat() * 0.06f - 0.03f
        val bouncePitch = if (lightImpact) 1.08f else 1.0f

        val (primaryId, primaryRate, layerId, layerVol, layerRate) = when (itemType) {
            ItemType.PORCELAIN_MUG ->
                DropSoundSpec(dropCeramicId, (1.16f + jitter) * bouncePitch, 0, 0f, 1f)

            ItemType.TABLE_LAMP ->
                DropSoundSpec(dropHeavyWoodId, (0.96f + jitter) * bouncePitch, dropCeramicId, 0.34f, 1.12f)

            ItemType.VINTAGE_RADIO ->
                DropSoundSpec(dropHeavyWoodId, (0.86f + jitter) * bouncePitch, dropMetalClinkId, 0.22f, 0.90f)

            ItemType.CROWBAR ->
                DropSoundSpec(dropToolId, (0.88f + jitter) * bouncePitch, dropMetalClinkId, 0.35f, 0.82f)

            ItemType.WRENCH ->
                DropSoundSpec(dropToolId, (0.96f + jitter) * bouncePitch, dropMetalClinkId, 0.32f, 0.92f)

            ItemType.CUTTING_PLIERS ->
                DropSoundSpec(dropToolId, (1.06f + jitter) * bouncePitch, dropMetalClinkId, 0.28f, 1.05f)

            ItemType.METAL_KETTLE ->
                DropSoundSpec(dropMetalClinkId, (0.85f + jitter) * bouncePitch, dropToolId, 0.38f, 1.08f)

            ItemType.SHOCK_TASER ->
                DropSoundSpec(dropLightId, (0.94f + jitter) * bouncePitch, dropMetalClinkId, 0.20f, 1.14f)

            ItemType.PEPPER_SPRAY ->
                DropSoundSpec(dropLightId, (1.10f + jitter) * bouncePitch, dropMetalClinkId, 0.24f, 1.24f)

            ItemType.FUSE ->
                DropSoundSpec(dropCeramicId, (1.24f + jitter) * bouncePitch, dropMetalClinkId, 0.22f, 1.32f)

            ItemType.PADLOCK_KEY ->
                DropSoundSpec(dropMetalClinkId, (1.10f + jitter) * bouncePitch, 0, 0f, 1f)

            ItemType.SAFE_KEY ->
                DropSoundSpec(dropMetalClinkId, (1.18f + jitter) * bouncePitch, 0, 0f, 1f)

            ItemType.GATE_KEY ->
                DropSoundSpec(dropMetalClinkId, (1.04f + jitter) * bouncePitch, 0, 0f, 1f)

            ItemType.BRASS_CANDLESTICK ->
                DropSoundSpec(dropMetalClinkId, (0.82f + jitter) * bouncePitch, dropHeavyId, 0.42f, 1.02f)

            ItemType.VHS_TAPE ->
                DropSoundSpec(dropLightId, (0.92f + jitter) * bouncePitch, dropHeavyWoodId, 0.22f, 1.28f)

            null ->
                DropSoundSpec(dropHeavyId, (0.96f + jitter) * bouncePitch, 0, 0f, 1f)
        }

        val (l, r) = computeSpatialGains(sourcePos, baseGain = baseVol, maxRange = 18.0f)
        playPoolSample(primaryId, leftVol = l, rightVol = r, rate = primaryRate.coerceIn(0.65f, 1.55f))
        if (layerId != 0 && layerVol > 0.01f) {
            val (ll, lr) = computeSpatialGains(sourcePos, baseGain = baseVol * layerVol, maxRange = 18.0f)
            playPoolSample(layerId, leftVol = ll, rightVol = lr, rate = (layerRate * bouncePitch).coerceIn(0.65f, 1.55f))
        }
    }

    private data class DropSoundSpec(
        val primaryId: Int,
        val primaryRate: Float,
        val layerId: Int,
        val layerVol: Float,
        val layerRate: Float
    )

    fun playWellCrankTick(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.56f * sfxVolume, maxRange = 15.0f)
        val rate = (0.76f + Random.nextFloat() * 0.14f).coerceIn(0.70f, 0.95f)
        playPoolSample(drawerOpenId, leftVol = l, rightVol = r, rate = rate)
    }

    fun playUnlock(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.72f * sfxVolume, maxRange = 12.0f, applyOcclusion = false)
        playPoolSample(dropMetalClinkId, leftVol = l, rightVol = r, rate = 1.18f)
    }

    fun playLockedRattle(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.52f * sfxVolume, maxRange = 12.0f, applyOcclusion = false)
        playPoolSample(doorCloseId, leftVol = l, rightVol = r, rate = 1.24f)
    }

    fun playNoiseClatter(itemType: ItemType? = null, label: String? = null, sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        if (itemType != null) {
            playDropItem(itemType = itemType, lightImpact = false, sourcePos = sourcePos)
            return
        }
        val (sampleId, rate) = when {
            label != null && (label.contains("Vase", ignoreCase = true) || label.contains("Ceramic", ignoreCase = true)) -> dropCeramicId to 0.96f
            label != null && label.contains("Porcelain", ignoreCase = true) -> dropCeramicId to 1.18f
            label != null && (label.contains("Kettle", ignoreCase = true) || label.contains("Metal", ignoreCase = true) || label.contains("Candlestick", ignoreCase = true) || label.contains("Key", ignoreCase = true)) -> dropMetalClinkId to 0.90f
            label != null && (label.contains("Lamp", ignoreCase = true) || label.contains("Wood", ignoreCase = true) || label.contains("Radio", ignoreCase = true)) -> dropHeavyWoodId to 0.94f
            else -> dropHeavyWoodId to 0.96f
        }
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.88f * sfxVolume, maxRange = 19.0f)
        val jitterRate = (rate + Random.nextFloat() * 0.06f - 0.03f).coerceIn(0.75f, 1.35f)
        playPoolSample(sampleId, leftVol = l, rightVol = r, rate = jitterRate)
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
        playPoolSample(smallCabinetOpenId, leftVol = vol, rightVol = vol, rate = 0.88f)
    }

    fun playHaseebAlert(@Suppress("UNUSED_PARAMETER") sourcePos: Vec3? = null) {
        // Hunt music and spatial footsteps naturally signal Haseeb spotting the player
    }

    fun playHaseebDisappointed(@Suppress("UNUSED_PARAMETER") sourcePos: Vec3? = null) {
        // No synthesized trombone tone
    }

    fun playKnockoutCatch(sourcePos: Vec3? = null) {
        if (sfxVolume <= 0.01f) return
        val (l, r) = computeSpatialGains(sourcePos, baseGain = 0.96f * sfxVolume, maxRange = 16.0f, applyOcclusion = false)
        playPoolSample(dropHeavyId, leftVol = l, rightVol = r, rate = 0.82f)
    }
}
