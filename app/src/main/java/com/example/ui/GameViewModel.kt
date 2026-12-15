package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.hooks.GameAudioEngine
import com.example.game.hooks.HaseebAiController
import com.example.game.hooks.HaseebAiState
import com.example.game.model.DifficultyLevel
import com.example.game.model.GameScreenState
import com.example.game.model.HudUiState
import com.example.game.model.TargetFps
import com.example.game.world.HouseEngine
import com.example.game.world.HouseLayoutBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences("haseeb_house_prefs", Context.MODE_PRIVATE)
    private val saveStore = RunSaveStore(application)
    val audioEngine = GameAudioEngine(application)
    val haseebController = HaseebAiController(audioEngine)
    val engine = HouseEngine(audioEngine, haseebController)

    private val _uiState = MutableStateFlow(
        HudUiState(
            difficulty = runCatching {
                DifficultyLevel.valueOf(prefs.getString("difficulty", DifficultyLevel.NORMAL.name) ?: DifficultyLevel.NORMAL.name)
            }.getOrDefault(DifficultyLevel.NORMAL),
            darkMode = prefs.getBoolean("dark_mode", false),
            isFlashlightOn = prefs.getBoolean("dark_mode", false),
            targetFps = runCatching {
                TargetFps.valueOf(prefs.getString("target_fps", TargetFps.FPS_60.name) ?: TargetFps.FPS_60.name)
            }.getOrDefault(TargetFps.FPS_60),
            hasSavedRun = saveStore.summaryLabel() != null,
            savedRunSummary = saveStore.summaryLabel(),
            hasWatchedIntro = prefs.getBoolean("has_watched_intro", false),
            lookSensitivity = prefs.getFloat("sensitivity", 1.0f),
            sfxVolume = prefs.getFloat("sfx_vol_v2", 0.95f),
            musicVolume = prefs.getFloat("music_vol_v2", 0.92f),
            stormWeatherEnabled = prefs.getBoolean("storm_weather_enabled", true),
            volumetricFxEnabled = prefs.getBoolean("volumetric_fx_enabled", true),
            dynamicBlackoutsEnabled = prefs.getBoolean("dynamic_blackouts_enabled", true),
            vhsFilterEnabled = prefs.getBoolean("vhs_filter_enabled", false)
        )
    )
    val uiState: StateFlow<HudUiState> = _uiState.asStateFlow()

    private var hudSyncAccumulator = 0f
    private var autoSaveAccumulator = 0f
    private var introStartsNewGame = false

    private val loadingPhases = listOf(
        "Unbolting rusted manor shutters...",
        "Inspecting corridors and stairwells...",
        "Sealing the front doors and gate...",
        "Waking inside Haseeb's House..."
    )

    private val startupPhases = listOf(
        "Kindling manor lanterns...",
        "Preparing candlelit hallways...",
        "Awakening the manor...",
        "The front door is unlatched"
    )

    init {
        audioEngine.sfxVolume = _uiState.value.sfxVolume
        audioEngine.musicVolume = _uiState.value.musicVolume
        engine.stormWeatherEnabled = _uiState.value.stormWeatherEnabled
        engine.volumetricFxEnabled = _uiState.value.volumetricFxEnabled
        engine.dynamicBlackoutsEnabled = _uiState.value.dynamicBlackoutsEnabled
        startAppStartupLoading()
    }

    private fun startAppStartupLoading() {
        viewModelScope.launch {
            delay(140)
            if (_uiState.value.screenState == GameScreenState.STARTUP_LOADING) {
                audioEngine.playStartupAhtmgVoice()
            }
            val letterThresholdsMs = intArrayOf(390, 1440, 2530, 3540, 4530)
            val enjoyThresholdMs = 5020
            val startWallMs = System.currentTimeMillis()
            var lastRealPosMs = -1

            while (_uiState.value.screenState == GameScreenState.STARTUP_LOADING) {
                val playerPosMs = audioEngine.getStartupVoicePositionMs()
                if (playerPosMs >= 0) {
                    lastRealPosMs = maxOf(lastRealPosMs, playerPosMs)
                }
                val wallElapsedMs = (System.currentTimeMillis() - startWallMs).toInt()
                val syncMs = when {
                    audioEngine.isStartupVoiceCompleted() -> 6000
                    lastRealPosMs > 0 -> maxOf(lastRealPosMs, wallElapsedMs.coerceAtMost(lastRealPosMs + 120))
                    else -> wallElapsedMs
                }

                var revealedCount = 0
                for (threshold in letterThresholdsMs) {
                    if (syncMs >= threshold) revealedCount++
                }
                val showEnjoy = syncMs >= enjoyThresholdMs

                val cur = _uiState.value
                if (cur.startupLettersCount != revealedCount || cur.startupShowEnjoy != showEnjoy) {
                    _uiState.update {
                        it.copy(
                            startupLettersCount = revealedCount,
                            startupShowEnjoy = showEnjoy
                        )
                    }
                }

                val audioDone = audioEngine.isStartupVoiceCompleted() ||
                    (!audioEngine.isStartupVoiceActive() && wallElapsedMs >= 5800) ||
                    wallElapsedMs >= 6400
                val glReady = cur.isMenuGlFirstFrameReady || wallElapsedMs >= 6600
                if (revealedCount >= 5 && showEnjoy && audioDone && glReady) {
                    break
                }
                delay(25)
            }

            if (_uiState.value.screenState != GameScreenState.STARTUP_LOADING) return@launch
            _uiState.update {
                it.copy(
                    startupLettersCount = 5,
                    startupShowEnjoy = true,
                    loadingProgress = 1.0f
                )
            }
            delay(240)
            if (_uiState.value.screenState == GameScreenState.STARTUP_LOADING) {
                audioEngine.startMenuMusic(inGame = false)
                audioEngine.updateStormAmbience(
                    active = _uiState.value.stormWeatherEnabled,
                    outdoorExposure = 0.35f,
                    enabled = _uiState.value.stormWeatherEnabled
                )
                _uiState.update { it.copy(screenState = GameScreenState.TITLE) }
            }
        }
    }

    fun onMenuGlFirstFrameRendered() {
        _uiState.update { it.copy(isMenuGlFirstFrameReady = true) }
    }

    fun finishStartupLoadingImmediately() {
        audioEngine.stopStartupAhtmgVoice()
        _uiState.update {
            if (it.screenState == GameScreenState.STARTUP_LOADING) {
                it.copy(
                    screenState = GameScreenState.TITLE,
                    loadingProgress = 1f,
                    startupLettersCount = 5,
                    startupShowEnjoy = true,
                    isMenuGlFirstFrameReady = true
                )
            } else it
        }
        if (_uiState.value.screenState == GameScreenState.TITLE) {
            audioEngine.updateStormAmbience(
                active = _uiState.value.stormWeatherEnabled,
                outdoorExposure = 0.35f,
                enabled = _uiState.value.stormWeatherEnabled
            )
        }
    }

    fun playUiClick() {
        audioEngine.playUiClick()
    }

    fun setDifficulty(level: DifficultyLevel) {
        audioEngine.playUiClick()
        prefs.edit().putString("difficulty", level.name).apply()
        _uiState.update { it.copy(difficulty = level) }
    }

    fun setDarkMode(enabled: Boolean) {
        audioEngine.playUiClick()
        prefs.edit().putBoolean("dark_mode", enabled).apply()
        _uiState.update { it.copy(darkMode = enabled, isFlashlightOn = enabled) }
    }

    fun setTargetFps(fps: TargetFps) {
        audioEngine.playUiClick()
        prefs.edit().putString("target_fps", fps.name).apply()
        _uiState.update { it.copy(targetFps = fps) }
    }

    fun updateMaxDisplayHz(maxHz: Int) {
        _uiState.update { it.copy(maxDisplayHz = maxHz.coerceAtLeast(60)) }
    }

    fun onEnterHouseClicked() {
        val watched = prefs.getBoolean("has_watched_intro", false)
        if (!watched) {
            audioEngine.playUiClick()
            introStartsNewGame = true
            audioEngine.pauseAllMusic()
            _uiState.update {
                it.copy(
                    screenState = GameScreenState.INTRO_VIDEO,
                    showSettingsDialog = false,
                    showHowToPlayDialog = false
                )
            }
        } else {
            startNewGame()
        }
    }

    fun onWatchIntroAgainClicked() {
        audioEngine.playUiClick()
        introStartsNewGame = false
        audioEngine.pauseAllMusic()
        _uiState.update {
            it.copy(
                screenState = GameScreenState.INTRO_VIDEO,
                showSettingsDialog = false,
                showHowToPlayDialog = false
            )
        }
    }

    fun onIntroCompletedOrSkipped() {
        if (!prefs.getBoolean("has_watched_intro", false)) {
            prefs.edit().putBoolean("has_watched_intro", true).apply()
        }
        _uiState.update { it.copy(hasWatchedIntro = true) }
        if (introStartsNewGame) {
            introStartsNewGame = false
            startNewGame()
        } else {
            _uiState.update { it.copy(screenState = GameScreenState.TITLE) }
            audioEngine.startMenuMusic(inGame = false)
            audioEngine.updateStormAmbience(
                active = _uiState.value.stormWeatherEnabled,
                outdoorExposure = 0.35f,
                enabled = _uiState.value.stormWeatherEnabled
            )
        }
    }

    fun onGameplayGlFirstFrameRendered() {
        _uiState.update { it.copy(isGlFirstFrameReady = true) }
    }

    fun startNewGame() {
        audioEngine.playUiClick()
        saveStore.clear()
        // Keep Main Menu Theme playing uninterrupted and fade quieter for gameplay BGM
        audioEngine.startMenuMusic(inGame = true)
        audioEngine.setHuntMusicActive(false)
        audioEngine.setGameplayRandomNoisesActive(false)

        val selectedDifficulty = _uiState.value.difficulty
        val selectedDarkMode = _uiState.value.darkMode
        _uiState.update {
            it.copy(
                screenState = GameScreenState.LOADING,
                hasSavedRun = false,
                savedRunSummary = null,
                loadingProgress = 0.08f,
                loadingPhaseLabel = loadingPhases[0],
                loadingTip = "",
                mountGameplayViewport = false,
                isGlFirstFrameReady = false,
                showSettingsDialog = false,
                showHowToPlayDialog = false,
                showEscapeChecklist = false,
                balconyCutsceneCaption = null
            )
        }

        viewModelScope.launch {
            for (step in 1..3) {
                delay(280)
                val phase = loadingPhases[(step - 1).coerceIn(0, loadingPhases.lastIndex)]
                _uiState.update {
                    it.copy(
                        loadingProgress = step * 0.22f,
                        loadingPhaseLabel = phase
                    )
                }
            }
            withContext(Dispatchers.Default) {
                engine.newGame(difficulty = selectedDifficulty, darkMode = selectedDarkMode)
            }
            // Mount the 3D viewport BEHIND the loading screen so textures & VBOs compile and render Frame 1 cleanly
            _uiState.update {
                it.copy(
                    mountGameplayViewport = true,
                    loadingProgress = 0.84f,
                    loadingPhaseLabel = loadingPhases.last()
                )
            }
            val startWaitMs = System.currentTimeMillis()
            while (!_uiState.value.isGlFirstFrameReady && (System.currentTimeMillis() - startWaitMs) < 2800L) {
                delay(40)
            }
            _uiState.update {
                it.copy(
                    loadingProgress = 1.0f,
                    loadingPhaseLabel = "Manor gates unbarred"
                )
            }
            delay(260)
            audioEngine.setGameplayRandomNoisesActive(true)
            _uiState.update { it.copy(screenState = GameScreenState.PLAYING) }
            engine.triggerWakeUpAudioAfterLoading()
            syncHudNow()
        }
    }

    fun continueSavedRun() {
        val snap = saveStore.load() ?: run {
            _uiState.update { it.copy(hasSavedRun = false, savedRunSummary = null) }
            return
        }
        audioEngine.playUiClick()
        audioEngine.startMenuMusic(inGame = true)
        audioEngine.setHuntMusicActive(false)
        audioEngine.setGameplayRandomNoisesActive(false)

        _uiState.update {
            it.copy(
                screenState = GameScreenState.LOADING,
                loadingProgress = 0.18f,
                loadingPhaseLabel = "Restoring Day ${snap.currentDay}...",
                loadingTip = "",
                mountGameplayViewport = false,
                isGlFirstFrameReady = false,
                showSettingsDialog = false,
                showHowToPlayDialog = false,
                showEscapeChecklist = false,
                balconyCutsceneCaption = null
            )
        }

        viewModelScope.launch {
            delay(260)
            withContext(Dispatchers.Default) {
                engine.restoreFromRunSnapshot(snap)
            }
            _uiState.update {
                it.copy(
                    mountGameplayViewport = true,
                    loadingProgress = 0.82f,
                    loadingPhaseLabel = loadingPhases.last()
                )
            }
            val startWaitMs = System.currentTimeMillis()
            while (!_uiState.value.isGlFirstFrameReady && (System.currentTimeMillis() - startWaitMs) < 2800L) {
                delay(40)
            }
            _uiState.update {
                it.copy(
                    loadingProgress = 1.0f,
                    loadingPhaseLabel = "Day ${snap.currentDay} ready"
                )
            }
            delay(240)
            audioEngine.resumeGameplayAudio(inGame = true, isHunting = engine.isChasedByHaseeb)
            _uiState.update { it.copy(screenState = GameScreenState.PLAYING) }
            syncHudNow()
        }
    }

    fun persistCurrentRun() {
        val cur = _uiState.value.screenState
        if (cur != GameScreenState.PLAYING && cur != GameScreenState.PAUSED) return
        if (engine.isCollapsing || engine.isBalconyCutscene) return
        val snap = engine.exportRunSnapshot()
        saveStore.save(snap)
        val summary = saveStore.summaryLabel()
        _uiState.update { it.copy(hasSavedRun = summary != null, savedRunSummary = summary) }
    }

    fun resumeGame() {
        audioEngine.playUiClick()
        audioEngine.resumeGameplayAudio(inGame = true, isHunting = engine.isChasedByHaseeb)
        _uiState.update { it.copy(screenState = GameScreenState.PLAYING) }
    }

    fun pauseGame() {
        audioEngine.playUiClick()
        engine.moveInputX = 0f
        engine.moveInputY = 0f
        persistCurrentRun()
        audioEngine.pauseAllMusic()
        _uiState.update { it.copy(screenState = GameScreenState.PAUSED) }
    }

    fun returnToTitle() {
        audioEngine.playUiClick()
        engine.moveInputX = 0f
        engine.moveInputY = 0f
        persistCurrentRun()
        audioEngine.setHuntMusicActive(false)
        audioEngine.setGameplayRandomNoisesActive(false)
        audioEngine.startMenuMusic(inGame = false)
        audioEngine.updateStormAmbience(
            active = _uiState.value.stormWeatherEnabled,
            outdoorExposure = 0.35f,
            enabled = _uiState.value.stormWeatherEnabled
        )
        _uiState.update {
            it.copy(
                screenState = GameScreenState.TITLE,
                mountGameplayViewport = false,
                isGlFirstFrameReady = false
            )
        }
    }

    fun onAppBackgrounded() {
        engine.moveInputX = 0f
        engine.moveInputY = 0f
        persistCurrentRun()
        audioEngine.pauseAllMusic()
    }

    fun onAppForegrounded() {
        when (_uiState.value.screenState) {
            GameScreenState.STARTUP_LOADING -> audioEngine.resumeStartupAhtmgVoice()
            GameScreenState.TITLE -> {
                audioEngine.resumeGameplayAudio(inGame = false, isHunting = false)
                audioEngine.updateStormAmbience(
                    active = _uiState.value.stormWeatherEnabled,
                    outdoorExposure = 0.35f,
                    enabled = _uiState.value.stormWeatherEnabled
                )
            }
            GameScreenState.PLAYING,
            GameScreenState.CAUGHT_COLLAPSE,
            GameScreenState.DAY5_BALCONY_CUTSCENE -> {
                audioEngine.resumeGameplayAudio(inGame = true, isHunting = engine.isChasedByHaseeb)
            }
            GameScreenState.INTRO_VIDEO,
            GameScreenState.PAUSED,
            GameScreenState.LOADING,
            GameScreenState.GAME_OVER,
            GameScreenState.ESCAPED -> Unit
        }
    }

    fun onRenderFrame(dt: Float) {
        val curScreen = _uiState.value.screenState
        if (curScreen != GameScreenState.PLAYING &&
            curScreen != GameScreenState.CAUGHT_COLLAPSE &&
            curScreen != GameScreenState.DAY5_BALCONY_CUTSCENE
        ) return

        engine.step(
            dtRaw = dt,
            onDayResetCollapse = {
                _uiState.update { it.copy(screenState = GameScreenState.PLAYING) }
            },
            onBalconyCutsceneStarted = {
                _uiState.update { it.copy(screenState = GameScreenState.DAY5_BALCONY_CUTSCENE) }
            },
            onGameOver = {
                saveStore.clear()
                audioEngine.pauseAllMusic()
                _uiState.update {
                    it.copy(
                        screenState = GameScreenState.GAME_OVER,
                        hasSavedRun = false,
                        savedRunSummary = null
                    )
                }
            },
            onEscaped = {
                saveStore.clear()
                audioEngine.setHuntMusicActive(false)
                audioEngine.setGameplayRandomNoisesActive(false)
                _uiState.update {
                    it.copy(
                        screenState = GameScreenState.ESCAPED,
                        hasSavedRun = false,
                        savedRunSummary = null
                    )
                }
            }
        )

        autoSaveAccumulator += dt
        if (autoSaveAccumulator >= 10f && _uiState.value.screenState == GameScreenState.PLAYING) {
            autoSaveAccumulator = 0f
            persistCurrentRun()
        }

        hudSyncAccumulator += dt
        if (hudSyncAccumulator >= 0.065f) {
            hudSyncAccumulator = 0f
            syncHudNow()
        }
    }

    fun setMoveInput(x: Float, y: Float) {
        if (engine.isWakingUp) {
            engine.moveInputX = 0f
            engine.moveInputY = 0f
            return
        }
        engine.moveInputX = x
        engine.moveInputY = y
    }

    fun addLookDelta(dx: Float, dy: Float) {
        if (_uiState.value.screenState != GameScreenState.PLAYING || engine.isWakingUp) return
        engine.addLookDelta(dx, dy, _uiState.value.lookSensitivity)
    }

    fun onInteractClicked() {
        if (_uiState.value.screenState != GameScreenState.PLAYING || engine.isWakingUp) return
        if (!engine.interact()) {
            audioEngine.playUiClick()
        }
        syncHudNow()
    }

    fun onCrouchClicked() {
        if (_uiState.value.screenState != GameScreenState.PLAYING || engine.isWakingUp) return
        engine.toggleCrouch()
        syncHudNow()
    }

    fun onFlashlightClicked() {
        if (_uiState.value.screenState != GameScreenState.PLAYING || engine.isWakingUp) return
        engine.toggleFlashlight()
        syncHudNow()
    }

    fun onThrowClicked() {
        if (_uiState.value.screenState != GameScreenState.PLAYING || engine.isWakingUp) return
        engine.throwHeldItem()
        syncHudNow()
    }

    fun onUseToolClicked() {
        if (_uiState.value.screenState != GameScreenState.PLAYING || engine.isWakingUp) return
        engine.useHeldDefenseTool()
        syncHudNow()
    }

    fun toggleChecklist() {
        audioEngine.playUiClick()
        _uiState.update { it.copy(showEscapeChecklist = !it.showEscapeChecklist) }
    }

    fun setSettingsOpen(open: Boolean) {
        audioEngine.playUiClick()
        _uiState.update { it.copy(showSettingsDialog = open) }
    }

    fun setHowToPlayOpen(open: Boolean) {
        audioEngine.playUiClick()
        _uiState.update { it.copy(showHowToPlayDialog = open) }
    }

    fun updateSensitivity(value: Float) {
        val clamped = value.coerceIn(0.4f, 2.2f)
        prefs.edit().putFloat("sensitivity", clamped).apply()
        _uiState.update { it.copy(lookSensitivity = clamped) }
    }

    fun updateSfxVolume(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        audioEngine.sfxVolume = clamped
        prefs.edit().putFloat("sfx_vol_v2", clamped).apply()
        _uiState.update { it.copy(sfxVolume = clamped) }
    }

    fun updateMusicVolume(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        audioEngine.musicVolume = clamped
        prefs.edit().putFloat("music_vol_v2", clamped).apply()
        _uiState.update { it.copy(musicVolume = clamped) }
    }

    fun setStormWeatherEnabled(enabled: Boolean) {
        audioEngine.playUiClick()
        prefs.edit().putBoolean("storm_weather_enabled", enabled).apply()
        engine.stormWeatherEnabled = enabled
        _uiState.update { it.copy(stormWeatherEnabled = enabled) }
        if (_uiState.value.screenState == GameScreenState.TITLE) {
            audioEngine.updateStormAmbience(active = enabled, outdoorExposure = 0.35f, enabled = enabled)
        } else if (!enabled) {
            audioEngine.updateStormAmbience(active = false, outdoorExposure = 0f, enabled = false)
        }
    }

    fun setVolumetricFxEnabled(enabled: Boolean) {
        audioEngine.playUiClick()
        prefs.edit().putBoolean("volumetric_fx_enabled", enabled).apply()
        engine.volumetricFxEnabled = enabled
        _uiState.update { it.copy(volumetricFxEnabled = enabled) }
    }

    fun setDynamicBlackoutsEnabled(enabled: Boolean) {
        audioEngine.playUiClick()
        prefs.edit().putBoolean("dynamic_blackouts_enabled", enabled).apply()
        engine.dynamicBlackoutsEnabled = enabled
        _uiState.update { it.copy(dynamicBlackoutsEnabled = enabled) }
    }

    fun setVhsFilterEnabled(enabled: Boolean) {
        audioEngine.playUiClick()
        prefs.edit().putBoolean("vhs_filter_enabled", enabled).apply()
        _uiState.update { it.copy(vhsFilterEnabled = enabled) }
    }

    private fun syncHudNow() {
        val (room, floor) = HouseLayoutBuilder.getRoomAndFloorName(engine.playerPos)
        val target = engine.currentTarget
        val hSnap = engine.haseebSnapshot
        val isChasing = hSnap.aiState == HaseebAiState.CHASING
        val nextScreen = when {
            engine.isBalconyCutscene -> GameScreenState.DAY5_BALCONY_CUTSCENE
            engine.isCollapsing -> GameScreenState.CAUGHT_COLLAPSE
            _uiState.value.screenState == GameScreenState.CAUGHT_COLLAPSE && !engine.isCollapsing -> GameScreenState.PLAYING
            else -> _uiState.value.screenState
        }

        _uiState.update { cur ->
            val next = cur.copy(
                screenState = nextScreen,
                difficulty = engine.difficulty,
                darkMode = engine.darkMode,
                currentDay = engine.currentDay,
                elapsedSeconds = engine.elapsedTimeSec.toInt(),
                playerMode = engine.playerMode,
                isFlashlightOn = engine.isFlashlightOn,
                heldItem = engine.heldItem,
                heldItemCharges = engine.heldItemCharges,
                taserCooldownSec = engine.taserCooldownSec,
                taserMaxCooldownSec = engine.taserMaxCooldownSec,
                noiseLevel = engine.noiseLevel,
                currentRoomName = room,
                currentFloorName = floor,
                interactPrompt = if (engine.isTrappedInBearTrap) "PRY BEAR TRAP OPEN!" else target?.prompt,
                canInteract = engine.isTrappedInBearTrap || (target?.actionable == true),
                toastMessage = null,
                frontLocks = engine.frontLocks,
                backyardLocks = engine.backyardLocks,
                doorsOpenedCount = engine.doorsOpenedCount,
                drawersSearchedCount = engine.drawersSearchedCount,
                isChasedByHaseeb = isChasing,
                isAdrenalineSprinting = isChasing,
                haseebStunnedSec = hSnap.stunRemainingSec,
                isTrappedInBearTrap = engine.isTrappedInBearTrap,
                bearTrapEscapeProgress = engine.bearTrapEscapeProgress,
                wasPulledFromHiding = engine.wasPulledFromHiding,
                haseebAlertBanner = null,
                knockoutFlashAlpha = engine.knockoutFlashAlpha,
                stunFlashAlpha = engine.stunFlashAlpha,
                isWakingUp = engine.isWakingUp,
                wakeEyelidOpen = engine.wakeEyelidOpen,
                balconyCutsceneCaption = engine.balconyCutsceneCaption,
                escapeRouteLabel = engine.escapeRouteLabel,
                tensionLevel = engine.tensionLevel,
                heartbeatPulse = engine.heartbeatPulse,
                lightningFlashAlpha = engine.lightningFlashAlpha,
                isPowerBlackout = engine.isCurrentZoneBlackedOut()
            )
            if (next == cur) cur else next
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
    }
}
