package com.example.game.hooks

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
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

    @Volatile
    private var menuThemePlayer: MediaPlayer? = null

    @Volatile
    private var huntMediaPlayer: MediaPlayer? = null

    @Volatile
    private var ambientNoisePlayer: MediaPlayer? = null

    private val activeReverbs = mutableListOf<PresetReverb>()

    private var menuFadeJob: Job? = null
    private var huntFadeJob: Job? = null
    private var ambientFadeJob: Job? = null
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
    private var currentAmbientPan = 0f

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

    private val mediaLock = Any()

    @Volatile
    private var menuSessionGen = 0L

    @Volatile
    private var huntSessionGen = 0L

    @Volatile
    private var wakeCueGen = 0L

    @Volatile
    private var startupVoiceGen = 0L

    @Volatile
    private var isReleased = false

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
        if (isReleased) return
        isPausedOrStopped = false
        pauseFadeJob?.cancel()
        pauseFadeJob = null
        isInGameMode = inGame
        val targetGain = computeTargetMenuGain()
        val gen = ++menuSessionGen

        scope.launch {
            if (isReleased || gen != menuSessionGen || isPausedOrStopped) return@launch
            runCatching {
                val existing = synchronized(mediaLock) { menuThemePlayer }
                val player = existing ?: createMediaPlayerWithSpatial(R.raw.main_menu_theme, looping = true)?.also { created ->
                    if (isReleased || gen != menuSessionGen || isPausedOrStopped) {
                        runCatching { created.release() }
                        return@launch
                    }
                    synchronized(mediaLock) { menuThemePlayer = created }
                    attachManorReverb(created.audioSessionId, PresetReverb.PRESET_LARGEHALL)
                }
                if (player != null && !isReleased && gen == menuSessionGen && !isPausedOrStopped) {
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
        if (isReleased) return
        if (active == isHuntMusicPlaying) return
        isHuntMusicPlaying = active
        val gen = ++huntSessionGen

        // Duck menu background theme during active hunt, restore smoothly after
        if (menuThemePlayer != null && !isPausedOrStopped) {
            fadeMenuGainTo(computeTargetMenuGain(), durationMs = if (active) 280L else 850L)
        }

        if (active) {
            huntFadeJob?.cancel()
            huntFadeJob = null
            scope.launch {
                if (isReleased || gen != huntSessionGen || !isHuntMusicPlaying || isPausedOrStopped) return@launch
                runCatching {
                    val existing = synchronized(mediaLock) { huntMediaPlayer }
                    val mp = existing ?: createMediaPlayerWithSpatial(R.raw.hunt_music_nightmare, looping = true)?.also { created ->
                        if (isReleased || gen != huntSessionGen || !isHuntMusicPlaying || isPausedOrStopped) {
                            runCatching { created.release() }
                            return@launch
                        }
                        synchronized(mediaLock) { huntMediaPlayer = created }
                        attachManorReverb(created.audioSessionId, PresetReverb.PRESET_MEDIUMROOM)
                    }
                    if (mp != null && !isReleased && gen == huntSessionGen && isHuntMusicPlaying && !isPausedOrStopped) {
                        if (!mp.isPlaying) {
                            currentHuntGain = 0f
                            applyHuntVolume(0f)
                            mp.start()
                        }
                        fadeHuntGainTo(targetGain = 1.0f, durationMs = 260L, pauseAtZero = false)
                    }
                }
            }
        } else {
            fadeHuntGainTo(targetGain = 0f, durationMs = 520L, pauseAtZero = true)
        }
    }

    fun pauseAllMusic(immediate: Boolean = false) {
        isPausedOrStopped = true
        isRandomNoisesActive = false
        isHuntMusicPlaying = false
        menuSessionGen++
        huntSessionGen++
        randomNoiseJob?.cancel()
        randomNoiseJob = null
        menuFadeJob?.cancel()
        huntFadeJob?.cancel()
        ambientFadeJob?.cancel()
        pauseFadeJob?.cancel()

        if (immediate) {
            scope.launch { pauseAllTracksImmediately() }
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
                applyAmbientVolume(currentAmbientGain * musicVolume, currentAmbientPan)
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
        val menuP: MediaPlayer?
        val huntP: MediaPlayer?
        val ambientP: MediaPlayer?
        synchronized(mediaLock) {
            menuP = menuThemePlayer
            huntP = huntMediaPlayer
            ambientP = ambientNoisePlayer
            ambientNoisePlayer = null
        }
        runCatching {
            if (menuP?.isPlaying == true) {
                menuP.pause()
            }
        }
        runCatching {
            if (huntP?.isPlaying == true) {
                huntP.pause()
                huntP.seekTo(0)
            }
        }
        runCatching {
            if (ambientP?.isPlaying == true) {
                ambientP.stop()
            }
            ambientP?.release()
        }
    }

    fun resumeGameplayAudio(inGame: Boolean, isHunting: Boolean) {
        if (isReleased) return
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
        isReleased = true
        isPausedOrStopped = true
        menuSessionGen++
        huntSessionGen++
        wakeCueGen++
        startupVoiceGen++
        pauseFadeJob?.cancel()
        menuFadeJob?.cancel()
        huntFadeJob?.cancel()
        ambientFadeJob?.cancel()
        randomNoiseJob?.cancel()
        isRandomNoisesActive = false
        isHuntMusicPlaying = false

        val menuP: MediaPlayer?
        val huntP: MediaPlayer?
        val ambientP: MediaPlayer?
        val dayP: MediaPlayer?
        val wakeP: MediaPlayer?
        val voiceP: MediaPlayer?
        val bgP: MediaPlayer?
        synchronized(mediaLock) {
            menuP = menuThemePlayer; menuThemePlayer = null
            huntP = huntMediaPlayer; huntMediaPlayer = null
            ambientP = ambientNoisePlayer; ambientNoisePlayer = null
            dayP = dayShowingPlayer; dayShowingPlayer = null
            wakeP = wakeUpBedPlayer; wakeUpBedPlayer = null
            voiceP = startupVoicePlayer; startupVoicePlayer = null
            bgP = startupBgPlayer; startupBgPlayer = null
        }

        val poolToRelease = soundPool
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

        scope.launch {
            listOfNotNull(menuP, huntP, ambientP, dayP, wakeP, voiceP, bgP).forEach { mp ->
                runCatching {
                    mp.stop()
                    mp.release()
                }
            }
            synchronized(activeReverbs) {
                for (rev in activeReverbs) {
                    runCatching { rev.release() }
                }
                activeReverbs.clear()
            }
            runCatching { poolToRelease?.release() }
        }
    }

    fun stopWakeAndDayCues() {
        wakeCueGen++
        val dayP: MediaPlayer?
        val wakeP: MediaPlayer?
        synchronized(mediaLock) {
            dayP = dayShowingPlayer; dayShowingPlayer = null
            wakeP = wakeUpBedPlayer; wakeUpBedPlayer = null
        }
        if (dayP != null || wakeP != null) {
            scope.launch {
                runCatching {
                    dayP?.stop()
                    dayP?.release()
                }
                runCatching {
                    wakeP?.stop()
                    wakeP?.release()
                }
            }
        }
    }

    fun playStartupAhtmgVoice() {
        if (isReleased) return
        startupVoiceCompleted = false
        val gen = ++startupVoiceGen
        val prevVoice: MediaPlayer?
        val prevBg: MediaPlayer?
        synchronized(mediaLock) {
            prevVoice = startupVoicePlayer; startupVoicePlayer = null
            prevBg = startupBgPlayer; startupBgPlayer = null
        }

        scope.launch {
            runCatching { prevVoice?.stop(); prevVoice?.release() }
            runCatching { prevBg?.stop(); prevBg?.release() }
            if (isReleased || gen != startupVoiceGen) return@launch

            val createdVoice = createPreparedSpeechOrAudioPlayer(
                resId = R.raw.sfx_ahtmg_startup,
                contentType = AudioAttributes.CONTENT_TYPE_SPEECH
            )
            val createdBg = createPreparedSpeechOrAudioPlayer(
                resId = R.raw.sfx_startup_bg,
                contentType = AudioAttributes.CONTENT_TYPE_MUSIC
            )

            if (createdVoice == null || isReleased || gen != startupVoiceGen) {
                runCatching { createdVoice?.release() }
                runCatching { createdBg?.release() }
                return@launch
            }

            runCatching {
                val vol = sfxVolume.coerceIn(0.65f, 1f)
                if (createdBg != null) {
                    val bgVol = (vol * 0.90f).coerceIn(0f, 1f)
                    createdBg.setVolume(bgVol, bgVol)
                    createdBg.setOnCompletionListener { completed ->
                        runCatching { completed.release() }
                        synchronized(mediaLock) {
                            if (startupBgPlayer === completed) {
                                startupBgPlayer = null
                            }
                        }
                    }
                    createdBg.setOnErrorListener { failed, _, _ ->
                        runCatching { failed.release() }
                        synchronized(mediaLock) {
                            if (startupBgPlayer === failed) {
                                startupBgPlayer = null
                            }
                        }
                        true
                    }
                    synchronized(mediaLock) { startupBgPlayer = createdBg }
                }

                createdVoice.setVolume(vol, vol)
                createdVoice.setOnCompletionListener { completed ->
                    startupVoiceCompleted = true
                    runCatching { completed.release() }
                    synchronized(mediaLock) {
                        if (startupVoicePlayer === completed) {
                            startupVoicePlayer = null
                        }
                    }
                }
                createdVoice.setOnErrorListener { failed, _, _ ->
                    runCatching { failed.release() }
                    synchronized(mediaLock) {
                        if (startupVoicePlayer === failed) {
                            startupVoicePlayer = null
                        }
                    }
                    true
                }
                synchronized(mediaLock) { startupVoicePlayer = createdVoice }
                createdBg?.start()
                createdVoice.start()
            }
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
        val voiceP: MediaPlayer?
        val bgP: MediaPlayer?
        synchronized(mediaLock) {
            voiceP = startupVoicePlayer
            bgP = startupBgPlayer
        }
        if (voiceP != null || bgP != null) {
            scope.launch {
                runCatching {
                    if (voiceP?.isPlaying == true) voiceP.pause()
                }
                runCatching {
                    if (bgP?.isPlaying == true) bgP.pause()
                }
            }
        }
    }

    fun resumeStartupAhtmgVoice() {
        if (isReleased || startupVoiceCompleted) return
        val mp = synchronized(mediaLock) { startupVoicePlayer }
        if (mp == null) {
            playStartupAhtmgVoice()
            return
        }
        scope.launch {
            runCatching {
                val vol = sfxVolume.coerceIn(0.65f, 1f)
                synchronized(mediaLock) { startupBgPlayer }?.let { bg ->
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
    }

    fun stopStartupAhtmgVoice() {
        startupVoiceCompleted = true
        startupVoiceGen++
        val voiceP: MediaPlayer?
        val bgP: MediaPlayer?
        synchronized(mediaLock) {
            voiceP = startupVoicePlayer; startupVoicePlayer = null
            bgP = startupBgPlayer; startupBgPlayer = null
        }
        if (voiceP != null || bgP != null) {
            scope.launch {
                runCatching {
                    voiceP?.stop()
                    voiceP?.release()
                }
                runCatching {
                    bgP?.stop()
                    bgP?.release()
                }
            }
        }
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

    // =========================================================================
    // TACTILE UI & 3D SPATIAL GAMEPLAY SFX
    // =========================================================================
    fun playUiClick() {
        if (sfxVolume <= 0.01f) return
        playPoolSample(uiTapId, leftVol = (0.72f * sfxVolume).coerceIn(0f, 1f), rightVol = (0.72f * sfxVolume).coerceIn(0f, 1f), rate = 1.0f)
    }

    fun playDayShowing() {
        if (isReleased || sfxVolume <= 0.01f) return
        val gen = wakeCueGen
        scope.launch {
            if (isReleased || gen != wakeCueGen) return@launch
            val oldPlayer = synchronized(mediaLock) {
                val p = dayShowingPlayer
                dayShowingPlayer = null
                p
            }
            runCatching { oldPlayer?.stop(); oldPlayer?.release() }
            if (isReleased || gen != wakeCueGen) return@launch
            runCatching {
                val created = createMediaPlayerWithSpatial(R.raw.sfx_day_showing, looping = false) ?: return@launch
                if (isReleased || gen != wakeCueGen) {
                    runCatching { created.release() }
                    return@launch
                }
                val vol = (0.85f * sfxVolume).coerceIn(0f, 1f)
                created.setVolume(vol, vol)
                created.setOnCompletionListener { mp ->
                    runCatching { mp.release() }
                    synchronized(mediaLock) {
                        if (dayShowingPlayer === mp) dayShowingPlayer = null
                    }
                }
                created.setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    synchronized(mediaLock) {
                        if (dayShowingPlayer === mp) dayShowingPlayer = null
                    }
                    true
                }
                synchronized(mediaLock) { dayShowingPlayer = created }
                created.start()
            }
        }
    }

    fun playWakeUpFromBed() {
        if (isReleased || sfxVolume <= 0.01f) return
        val gen = wakeCueGen
        scope.launch {
            if (isReleased || gen != wakeCueGen) return@launch
            val oldPlayer = synchronized(mediaLock) {
                val p = wakeUpBedPlayer
                wakeUpBedPlayer = null
                p
            }
            runCatching { oldPlayer?.stop(); oldPlayer?.release() }
            if (isReleased || gen != wakeCueGen) return@launch
            runCatching {
                val created = createMediaPlayerWithSpatial(R.raw.sfx_wake_up_bed, looping = false) ?: return@launch
                if (isReleased || gen != wakeCueGen) {
                    runCatching { created.release() }
                    return@launch
                }
                val vol = (0.88f * sfxVolume).coerceIn(0f, 1f)
                created.setVolume(vol, vol)
                created.setOnCompletionListener { mp ->
                    runCatching { mp.release() }
                    synchronized(mediaLock) {
                        if (wakeUpBedPlayer === mp) wakeUpBedPlayer = null
                    }
                }
                created.setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    synchronized(mediaLock) {
                        if (wakeUpBedPlayer === mp) wakeUpBedPlayer = null
                    }
                    true
                }
                synchronized(mediaLock) { wakeUpBedPlayer = created }
                created.start()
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
        val vol = (0.44f * sfxVolume).coerceIn(0f, 1f)
        playPoolSample(uiTapId, leftVol = vol, rightVol = vol, rate = 1.15f)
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
                ItemType.VINTAGE_RADIO -> dropHeavyWoodId

                ItemType.CROWBAR,
                ItemType.WRENCH,
                ItemType.CUTTING_PLIERS,
                ItemType.SHOCK_TASER,
                ItemType.METAL_KETTLE -> dropToolId

                ItemType.PADLOCK_KEY,
                ItemType.SAFE_KEY,
                ItemType.GATE_KEY -> dropMetalClinkId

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
        val sampleId = when {
            itemType == ItemType.CERAMIC_VASE || itemType == ItemType.PORCELAIN_MUG -> dropCeramicId
            itemType == ItemType.TABLE_LAMP || itemType == ItemType.VINTAGE_RADIO -> dropHeavyWoodId
            itemType == ItemType.CROWBAR || itemType == ItemType.WRENCH || itemType == ItemType.CUTTING_PLIERS ||
                itemType == ItemType.SHOCK_TASER || itemType == ItemType.METAL_KETTLE -> dropToolId
            itemType == ItemType.PADLOCK_KEY || itemType == ItemType.SAFE_KEY || itemType == ItemType.GATE_KEY -> dropMetalClinkId
            itemType == ItemType.FUSE || itemType == ItemType.PEPPER_SPRAY -> dropLightId
            itemType == ItemType.BRASS_CANDLESTICK -> dropHeavyId
            label != null && (label.contains("Vase", ignoreCase = true) || label.contains("Ceramic", ignoreCase = true) || label.contains("Porcelain", ignoreCase = true)) -> dropCeramicId
            label != null && (label.contains("Lamp", ignoreCase = true) || label.contains("Wood", ignoreCase = true) || label.contains("Radio", ignoreCase = true)) -> dropHeavyWoodId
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
