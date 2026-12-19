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
import com.example.game.model.ItemType
import com.example.game.model.TargetFps
import com.example.game.model.Vec3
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
import java.util.concurrent.atomic.AtomicBoolean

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
            darkMode = prefs.getBoolean("dark_mode", true),
            isFlashlightOn = prefs.getBoolean("dark_mode", true),
            targetFps = runCatching {
                TargetFps.valueOf(prefs.getString("target_fps", TargetFps.FPS_60.name) ?: TargetFps.FPS_60.name)
            }.getOrDefault(TargetFps.FPS_60),
            hasSavedRun = saveStore.summaryLabel() != null,
            savedRunSummary = saveStore.summaryLabel(),
            hasWatchedIntro = prefs.getBoolean("has_watched_intro", false),
            lookSensitivity = prefs.getFloat("sensitivity", 1.0f),
            sfxVolume = prefs.getFloat("sfx_vol_v2", 0.95f),
            musicVolume = prefs.getFloat("music_vol_v2", 0.92f)
        )
    )
    val uiState: StateFlow<HudUiState> = _uiState.asStateFlow()

    private var hudSyncAccumulator = 0f
    private var lastSyncedPrompt: String? = null
    private var lastSyncedToast: String? = null
    private var autoSaveAccumulator = 0f
    private var introStartsNewGame = false
    private val isAutosaving = AtomicBoolean(false)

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
        startAppStartupLoading()
    }

    private fun startAppStartupLoading() {
        viewModelScope.launch {
            delay(140)
            if (_uiState.value.screenState == GameScreenState.STARTUP_LOADING) {
                audioEngine.playStartupAhtmgVoice()
            }
            // Exact onset timings of 0.3s-paused Oxley AHTMG audio (ms):
            // A=50ms, H=790ms, T=1610ms, M=2360ms, G=3120ms, Good luck=4020ms (4790ms total, bg 5120ms)
            val letterThresholdsMs = intArrayOf(35, 760, 1575, 2325, 3085)
            val enjoyThresholdMs = 3985
            val startWallMs = System.currentTimeMillis()
            var lastRealPosMs = -1
            var voiceCompletedAtMs = -1L

            while (_uiState.value.screenState == GameScreenState.STARTUP_LOADING) {
                val nowMs = System.currentTimeMillis()
                val wallElapsedMs = (nowMs - startWallMs).toInt()
                val voiceActive = audioEngine.isStartupVoiceActive()
                val voiceDone = audioEngine.isStartupVoiceCompleted()

                val playerPosMs = audioEngine.getStartupVoicePositionMs()
                if (playerPosMs >= 0) {
                    lastRealPosMs = maxOf(lastRealPosMs, playerPosMs)
                }

                val syncMs = when {
                    voiceDone -> {
                        if (voiceCompletedAtMs < 0L) voiceCompletedAtMs = nowMs
                        4820
                    }
                    voiceActive -> lastRealPosMs.coerceAtLeast(0)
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

                val bgTailDone = !audioEngine.isStartupBgActive() ||
                    (voiceCompletedAtMs >= 0L && (nowMs - voiceCompletedAtMs) >= 350L)
                val audioFinished = (voiceDone && bgTailDone) ||
                    (!voiceActive && !voiceDone && wallElapsedMs >= 5150) ||
                    wallElapsedMs >= 6400
                val glReady = cur.isMenuGlFirstFrameReady || wallElapsedMs >= 6400
                if (revealedCount >= 5 && showEnjoy && audioFinished && glReady) {
                    break
                }
                delay(16)
            }

            if (_uiState.value.screenState != GameScreenState.STARTUP_LOADING) return@launch
            _uiState.update {
                it.copy(
                    startupLettersCount = 5,
                    startupShowEnjoy = true,
                    loadingProgress = 1.0f
                )
            }
            delay(90)
            if (_uiState.value.screenState == GameScreenState.STARTUP_LOADING) {
                audioEngine.stopStartupAhtmgVoice()
                audioEngine.startMenuMusic(inGame = false)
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
                loadingProgress = 0.14f,
                loadingPhaseLabel = loadingPhases[0],
                loadingTip = "",
                mountGameplayViewport = false,
                isGlFirstFrameReady = false,
                showSettingsDialog = false,
                showHowToPlayDialog = false,
                showEscapeChecklist = false,
                showModMenu = false,
                balconyCutsceneCaption = null
            )
        }

        viewModelScope.launch {
            delay(140)
            _uiState.update {
                it.copy(
                    loadingProgress = 0.44f,
                    loadingPhaseLabel = loadingPhases[1]
                )
            }
            val loadedOk = try {
                withContext(Dispatchers.Default) {
                    engine.newGame(difficulty = selectedDifficulty, darkMode = selectedDarkMode)
                }
                true
            } catch (t: Throwable) {
                CrashReportHelper.recordDiagnosticError(getApplication(), "startNewGame", t)
                false
            }
            if (!loadedOk) {
                _uiState.update { it.copy(screenState = GameScreenState.TITLE, mountGameplayViewport = false) }
                audioEngine.startMenuMusic(inGame = false)
                return@launch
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
            while (!_uiState.value.isGlFirstFrameReady && (System.currentTimeMillis() - startWaitMs) < 5500L) {
                delay(24)
            }
            _uiState.update {
                it.copy(
                    loadingProgress = 1.0f,
                    loadingPhaseLabel = "Manor gates unbarred"
                )
            }
            delay(110)
            audioEngine.setGameplayRandomNoisesActive(true)
            engine.triggerWakeUpAudioAfterLoading()
            syncHudNow()
            _uiState.update {
                it.copy(
                    screenState = GameScreenState.PLAYING,
                    isWakingUp = true,
                    wakeEyelidOpen = 0f,
                    currentDay = engine.currentDay
                )
            }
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
                loadingProgress = 0.25f,
                loadingPhaseLabel = "Restoring Day ${snap.currentDay}...",
                loadingTip = "",
                mountGameplayViewport = false,
                isGlFirstFrameReady = false,
                showSettingsDialog = false,
                showHowToPlayDialog = false,
                showEscapeChecklist = false,
                showModMenu = false,
                balconyCutsceneCaption = null
            )
        }

        viewModelScope.launch {
            delay(110)
            val restoredOk = try {
                withContext(Dispatchers.Default) {
                    engine.restoreFromRunSnapshot(snap)
                }
                true
            } catch (t: Throwable) {
                CrashReportHelper.recordDiagnosticError(getApplication(), "continueSavedRun", t)
                false
            }
            if (!restoredOk) {
                _uiState.update { it.copy(screenState = GameScreenState.TITLE, mountGameplayViewport = false) }
                audioEngine.startMenuMusic(inGame = false)
                return@launch
            }
            _uiState.update {
                it.copy(
                    mountGameplayViewport = true,
                    loadingProgress = 0.85f,
                    loadingPhaseLabel = loadingPhases.last()
                )
            }
            val startWaitMs = System.currentTimeMillis()
            while (!_uiState.value.isGlFirstFrameReady && (System.currentTimeMillis() - startWaitMs) < 5500L) {
                delay(24)
            }
            _uiState.update {
                it.copy(
                    loadingProgress = 1.0f,
                    loadingPhaseLabel = "Day ${snap.currentDay} ready"
                )
            }
            delay(100)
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

    private fun persistCurrentRunAsync() {
        val cur = _uiState.value.screenState
        if (cur != GameScreenState.PLAYING && cur != GameScreenState.PAUSED) return
        if (engine.isCollapsing || engine.isBalconyCutscene) return
        if (!isAutosaving.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.Default) {
            try {
                if (engine.isCollapsing || engine.isBalconyCutscene) return@launch
                val snap = engine.exportRunSnapshot()
                val summary = withContext(Dispatchers.IO) {
                    saveStore.save(snap)
                    saveStore.summaryLabel()
                }
                _uiState.update { it.copy(hasSavedRun = summary != null, savedRunSummary = summary) }
            } finally {
                isAutosaving.set(false)
            }
        }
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
        engine.flyVerticalInput = 0f
        persistCurrentRun()
        audioEngine.pauseAllMusic()
        _uiState.update { it.copy(screenState = GameScreenState.PAUSED) }
    }

    fun returnToTitle() {
        audioEngine.playUiClick()
        engine.moveInputX = 0f
        engine.moveInputY = 0f
        engine.flyVerticalInput = 0f
        persistCurrentRun()
        audioEngine.setHuntMusicActive(false)
        audioEngine.setGameplayRandomNoisesActive(false)
        audioEngine.startMenuMusic(inGame = false)
        _uiState.update {
            it.copy(
                screenState = GameScreenState.TITLE,
                mountGameplayViewport = false,
                isGlFirstFrameReady = false,
                showModMenu = false
            )
        }
    }

    fun onAppBackgrounded() {
        engine.moveInputX = 0f
        engine.moveInputY = 0f
        engine.flyVerticalInput = 0f
        persistCurrentRun()
        audioEngine.pauseAllMusic(immediate = true)
    }

    fun onAppForegrounded() {
        when (_uiState.value.screenState) {
            GameScreenState.STARTUP_LOADING -> audioEngine.resumeStartupAhtmgVoice()
            GameScreenState.TITLE -> audioEngine.resumeGameplayAudio(inGame = false, isHunting = false)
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
                _uiState.update {
                    it.copy(
                        screenState = GameScreenState.PLAYING,
                        currentDay = engine.currentDay,
                        isWakingUp = true,
                        wakeEyelidOpen = 0f,
                        knockoutFlashAlpha = 0f,
                        isChasedByHaseeb = false,
                        isAdrenalineSprinting = false,
                        interactPrompt = null,
                        canInteract = false,
                        isTrappedInBearTrap = false
                    )
                }
                syncHudNow()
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
            persistCurrentRunAsync()
        }

        hudSyncAccumulator += dt
        val curPrompt = engine.currentTarget?.prompt
        val curToast = engine.toastMessage
        if (hudSyncAccumulator >= 0.095f || curPrompt != lastSyncedPrompt || curToast != lastSyncedToast) {
            hudSyncAccumulator = 0f
            lastSyncedPrompt = curPrompt
            lastSyncedToast = curToast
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

    fun openModMenuFromSecret() {
        audioEngine.playUnlock()
        val wasPaused = _uiState.value.screenState == GameScreenState.PAUSED
        if (wasPaused) {
            audioEngine.resumeGameplayAudio(inGame = true, isHunting = engine.isChasedByHaseeb)
        }
        _uiState.update {
            it.copy(
                screenState = if (wasPaused) GameScreenState.PLAYING else it.screenState,
                modMenuUnlocked = true,
                showSettingsDialog = false,
                showModMenu = true,
                showDebugCoords = true
            )
        }
        syncHudNow()
    }

    fun setModMenuOpen(open: Boolean) {
        audioEngine.playUiClick()
        if (open && _uiState.value.screenState == GameScreenState.PAUSED) {
            audioEngine.resumeGameplayAudio(inGame = true, isHunting = engine.isChasedByHaseeb)
        }
        _uiState.update {
            it.copy(
                screenState = if (open && it.screenState == GameScreenState.PAUSED) GameScreenState.PLAYING else it.screenState,
                showModMenu = open
            )
        }
        syncHudNow()
    }

    fun toggleModNoClip() {
        audioEngine.playUiClick()
        engine.setModNoClip(!engine.modNoClip)
        syncHudNow()
    }

    fun toggleModFly() {
        audioEngine.playUiClick()
        engine.setModFly(!engine.modFly)
        syncHudNow()
    }

    fun toggleModGhostMode() {
        audioEngine.playUiClick()
        engine.setModGhostMode(!engine.modGhostMode)
        syncHudNow()
    }

    fun toggleModFreezeHaseeb() {
        audioEngine.playUiClick()
        engine.setModFreezeHaseeb(!engine.modFreezeHaseeb)
        syncHudNow()
    }

    fun toggleModSpeedBoost() {
        audioEngine.playUiClick()
        engine.setModSpeedBoost(!engine.modSpeedBoost)
        syncHudNow()
    }

    fun toggleModFullbright() {
        audioEngine.playUiClick()
        engine.setModFullbright(!engine.modFullbright)
        syncHudNow()
    }

    fun toggleDebugCoords() {
        audioEngine.playUiClick()
        _uiState.update { it.copy(showDebugCoords = !it.showDebugCoords) }
    }

    fun setFlyVerticalInput(value: Float) {
        engine.flyVerticalInput = value.coerceIn(-1f, 1f)
    }

    fun modSpawnItem(type: ItemType, equipInHand: Boolean) {
        engine.modSpawnItem(type, equipInHand)
        syncHudNow()
    }

    fun modTeleportTo(pos: Vec3, yawDeg: Float) {
        engine.modTeleportTo(pos, yawDeg)
        syncHudNow()
    }

    fun modStunHaseeb() {
        engine.modStunHaseeb(12f)
        syncHudNow()
    }

    fun modUnlockAllEscapes() {
        engine.modUnlockAllEscapes()
        syncHudNow()
    }

    fun modOpenAllDoors() {
        engine.modOpenAllDoors()
        syncHudNow()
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

        val curNoiseQuantized = ((engine.noiseLevel * 33f).toInt().coerceIn(0, 33)) / 33f
        val curToast = engine.toastMessage
        val curPrompt = if (engine.isTrappedInBearTrap) "PRY BEAR TRAP OPEN!" else target?.prompt
        lastSyncedPrompt = target?.prompt
        lastSyncedToast = curToast

        _uiState.update { cur ->
            val includeCoords = cur.showDebugCoords || cur.showModMenu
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
                noiseLevel = curNoiseQuantized,
                currentRoomName = room,
                currentFloorName = floor,
                interactPrompt = curPrompt,
                canInteract = engine.isTrappedInBearTrap || (target?.actionable == true),
                toastMessage = curToast,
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
                modNoClip = engine.modNoClip,
                modFly = engine.modFly,
                modGhostMode = engine.modGhostMode,
                modFreezeHaseeb = engine.modFreezeHaseeb,
                modSpeedBoost = engine.modSpeedBoost,
                modFullbright = engine.modFullbright,
                playerPosX = if (includeCoords) engine.playerPos.x else cur.playerPosX,
                playerPosY = if (includeCoords) engine.playerPos.y else cur.playerPosY,
                playerPosZ = if (includeCoords) engine.playerPos.z else cur.playerPosZ,
                playerYawDeg = if (includeCoords) engine.yawDeg else cur.playerYawDeg,
                playerPitchDeg = if (includeCoords) engine.pitchDeg else cur.playerPitchDeg,
                haseebPosX = if (includeCoords) hSnap.position.x else cur.haseebPosX,
                haseebPosY = if (includeCoords) hSnap.position.y else cur.haseebPosY,
                haseebPosZ = if (includeCoords) hSnap.position.z else cur.haseebPosZ,
                haseebAiStateLabel = if (includeCoords) (if (hSnap.isActive) hSnap.aiState.name else "INACTIVE") else cur.haseebAiStateLabel
            )
            if (next == cur) cur else next
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioEngine.release()
    }
}
