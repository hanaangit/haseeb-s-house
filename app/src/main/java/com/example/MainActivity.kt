package com.example

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.model.GameScreenState
import com.example.game.render.HouseGLSurfaceView
import com.example.ui.GameHudScreen
import com.example.ui.GameViewModel
import com.example.ui.IntroVideoScreen
import com.example.ui.LoadingManorScreen
import com.example.ui.TitleScreen
import com.example.ui.theme.HaseebHouseTheme
import com.example.ui.theme.ManorVoid
import kotlinx.coroutines.delay
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private val viewModel: GameViewModel by viewModels()
    private val pressedMoveKeys = mutableSetOf<Int>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(0xFF030A0B.toInt()))
        volumeControlStream = AudioManager.STREAM_MUSIC
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        hideSystemBarsForLandscapeGame()
        viewModel.updateMaxDisplayHz(HouseGLSurfaceView.detectMaxDisplayHz(this))

        setContent {
            HaseebHouseTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(uiState.targetFps) {
                    HouseGLSurfaceView.applyRefreshRateToWindow(this@MainActivity, uiState.targetFps)
                }

                val stageBucket = when (uiState.screenState) {
                    GameScreenState.STARTUP_LOADING,
                    GameScreenState.TITLE -> 0
                    GameScreenState.INTRO_VIDEO -> 1
                    else -> 2
                }

                // Smooth 300ms manor curtain prevents heavy dual-GL allocation during Title <-> Intro <-> Game switches
                var displayedBucket by remember { mutableIntStateOf(stageBucket) }
                val curtainAlpha = remember { Animatable(0f) }

                LaunchedEffect(stageBucket) {
                    if (stageBucket != displayedBucket) {
                        curtainAlpha.animateTo(1f, tween(115, easing = FastOutSlowInEasing))
                        displayedBucket = stageBucket
                        delay(16)
                    }
                    if (curtainAlpha.value > 0.005f) {
                        curtainAlpha.animateTo(0f, tween(185, easing = FastOutSlowInEasing))
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when (displayedBucket) {
                        0 -> {
                            TitleScreen(
                                uiState = uiState,
                                isStartupLoading = uiState.screenState == GameScreenState.STARTUP_LOADING,
                                onMenuGlFirstFrameRendered = viewModel::onMenuGlFirstFrameRendered,
                                onStartGame = viewModel::onEnterHouseClicked,
                                onContinueRun = viewModel::continueSavedRun,
                                onWatchIntroAgain = viewModel::onWatchIntroAgainClicked,
                                onDifficultySelected = viewModel::setDifficulty,
                                onDarkModeChanged = viewModel::setDarkMode,
                                onTargetFpsChange = viewModel::setTargetFps,
                                onOpenSettings = { viewModel.setSettingsOpen(true) },
                                onCloseSettings = { viewModel.setSettingsOpen(false) },
                                onOpenHowToPlay = { viewModel.setHowToPlayOpen(true) },
                                onCloseHowToPlay = { viewModel.setHowToPlayOpen(false) },
                                onSensitivityChange = viewModel::updateSensitivity,
                                onSfxVolumeChange = viewModel::updateSfxVolume,
                                onMusicVolumeChange = viewModel::updateMusicVolume,
                                onGameplayMusicEnabledChange = viewModel::setGameplayMusicEnabled
                            )
                        }
                        1 -> {
                            IntroVideoScreen(
                                onFinishedOrSkipped = viewModel::onIntroCompletedOrSkipped
                            )
                        }
                        else -> {
                            Box(modifier = Modifier.fillMaxSize()) {
                                val showGameplaySurface = uiState.screenState != GameScreenState.LOADING || uiState.mountGameplayViewport
                                if (showGameplaySurface) {
                                    GameHudScreen(
                                        uiState = uiState,
                                        crosshairState = viewModel.crosshairState,
                                        engine = viewModel.engine,
                                        onRenderFrame = viewModel::onRenderFrame,
                                        onFirstFrameRendered = viewModel::onGameplayGlFirstFrameRendered,
                                        onMoveInput = viewModel::setMoveInput,
                                        onLookDelta = viewModel::addLookDelta,
                                        onInteract = viewModel::onInteractClicked,
                                        onWellCrankDelta = viewModel::onWellCrankDelta,
                                        onCloseWellCrank = viewModel::onCloseWellCrank,
                                        onToggleCrouch = viewModel::onCrouchClicked,
                                        onToggleFlashlight = viewModel::onFlashlightClicked,
                                        onThrowItem = viewModel::onThrowClicked,
                                        onUseTool = viewModel::onUseToolClicked,
                                        onToggleChecklist = viewModel::toggleChecklist,
                                        onPause = viewModel::pauseGame,
                                        onResume = viewModel::resumeGame,
                                        onRestart = viewModel::startNewGame,
                                        onExitToTitle = viewModel::returnToTitle,
                                        onOpenSettings = { viewModel.setSettingsOpen(true) },
                                        onCloseSettings = { viewModel.setSettingsOpen(false) },
                                        onTargetFpsChange = viewModel::setTargetFps,
                                        onSensitivityChange = viewModel::updateSensitivity,
                                        onSfxVolumeChange = viewModel::updateSfxVolume,
                                        onMusicVolumeChange = viewModel::updateMusicVolume,
                                        onGameplayMusicEnabledChange = viewModel::setGameplayMusicEnabled,
                                        onSecretModClick = viewModel::openModMenuFromSecret,
                                        onOpenModMenu = { viewModel.setModMenuOpen(true) },
                                        onCloseModMenu = { viewModel.setModMenuOpen(false) },
                                        onToggleModNoClip = viewModel::toggleModNoClip,
                                        onToggleModFly = viewModel::toggleModFly,
                                        onToggleModGhostMode = viewModel::toggleModGhostMode,
                                        onToggleModFreezeHaseeb = viewModel::toggleModFreezeHaseeb,
                                        onToggleModSpeedBoost = viewModel::toggleModSpeedBoost,
                                        onToggleModFullbright = viewModel::toggleModFullbright,
                                        onToggleDebugCoords = viewModel::toggleDebugCoords,
                                        onFlyVerticalInput = viewModel::setFlyVerticalInput,
                                        onModSpawnItem = viewModel::modSpawnItem,
                                        onModTeleportTo = viewModel::modTeleportTo,
                                        onModStunHaseeb = viewModel::modStunHaseeb,
                                        onModUnlockAllEscapes = viewModel::modUnlockAllEscapes,
                                        onModOpenAllDoors = viewModel::modOpenAllDoors,
                                        onModTriggerHaseebTrap = viewModel::modTriggerHaseebTrap,
                                        onModTriggerBalconyThrow = viewModel::modTriggerBalconyThrow,
                                        onModCallHaseebToPlayer = viewModel::modCallHaseebToPlayer,
                                        onModTriggerPepperBlind = viewModel::modTriggerPepperSprayBlind,
                                        onModTriggerTaserRagdoll = viewModel::modTriggerTaserRagdoll,
                                        onModTriggerAudioEvent = viewModel::modTriggerAudioEvent,
                                        onModSkipToDay5 = { viewModel.modSkipToDay(5) },
                                        onTvVideoFinished = viewModel::onTvVideoFinished
                                    )
                                }

                                AnimatedVisibility(
                                    visible = uiState.screenState == GameScreenState.LOADING,
                                    enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 1.03f, animationSpec = tween(200, easing = FastOutSlowInEasing)),
                                    exit = fadeOut(tween(260, easing = FastOutSlowInEasing)) +
                                        scaleOut(targetScale = 1.05f, animationSpec = tween(260, easing = FastOutSlowInEasing))
                                ) {
                                    LoadingManorScreen(
                                        phaseLabel = uiState.loadingPhaseLabel,
                                        isStartup = false
                                    )
                                }
                            }
                        }
                    }

                    val veil = curtainAlpha.value
                    if (veil > 0.005f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFF0A2223).copy(alpha = veil),
                                            Color(0xFF030A0B).copy(alpha = veil)
                                        )
                                    )
                                )
                        )
                    }
                }
            }
        }
    }

    override fun onPause() {
        pressedMoveKeys.clear()
        viewModel.onAppBackgrounded()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        viewModel.onAppForegrounded()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            hideSystemBarsForLandscapeGame()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (newConfig.orientation != Configuration.ORIENTATION_LANDSCAPE) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        hideSystemBarsForLandscapeGame()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val isMoveKey = code in MOVE_KEY_CODES
        val screen = viewModel.uiState.value.screenState

        if (event.action == KeyEvent.ACTION_DOWN) {
            if (isMoveKey) {
                if (pressedMoveKeys.add(code)) {
                    syncKeyboardMovement()
                }
                if (screen == GameScreenState.PLAYING) return true
            }
            if (event.repeatCount == 0) {
                when (code) {
                    KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_BUTTON_A -> if (screen == GameScreenState.PLAYING) {
                        viewModel.onInteractClicked()
                        return true
                    }
                    KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_G,
                    KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_Y -> if (screen == GameScreenState.PLAYING) {
                        viewModel.onThrowClicked()
                        return true
                    }
                    KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_R1 -> if (screen == GameScreenState.PLAYING) {
                        viewModel.onUseToolClicked()
                        return true
                    }
                    KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT,
                    KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_THUMBL -> if (screen == GameScreenState.PLAYING) {
                        viewModel.onCrouchClicked()
                        return true
                    }
                    KeyEvent.KEYCODE_T, KeyEvent.KEYCODE_L -> if (screen == GameScreenState.PLAYING) {
                        viewModel.onFlashlightClicked()
                        return true
                    }
                    KeyEvent.KEYCODE_P, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_ESCAPE -> {
                        if (screen == GameScreenState.PLAYING) {
                            viewModel.pauseGame()
                            return true
                        } else if (screen == GameScreenState.PAUSED) {
                            viewModel.resumeGame()
                            return true
                        }
                    }
                }
            }
        } else if (event.action == KeyEvent.ACTION_UP && isMoveKey) {
            if (pressedMoveKeys.remove(code)) {
                syncKeyboardMovement()
            }
            if (screen == GameScreenState.PLAYING) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val screen = viewModel.uiState.value.screenState
        if (screen == GameScreenState.PLAYING &&
            (event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.isFromSource(InputDevice.SOURCE_GAMEPAD)) &&
            event.action == MotionEvent.ACTION_MOVE
        ) {
            val deadzone = 0.16f
            val lx = event.getAxisValue(MotionEvent.AXIS_X).let { if (abs(it) < deadzone) 0f else it }
            val ly = event.getAxisValue(MotionEvent.AXIS_Y).let { if (abs(it) < deadzone) 0f else it }
            if (pressedMoveKeys.isEmpty()) {
                viewModel.setMoveInput(lx.coerceIn(-1f, 1f), (-ly).coerceIn(-1f, 1f))
            }

            val rx = event.getAxisValue(MotionEvent.AXIS_Z).let { if (abs(it) < deadzone) 0f else it }
            val ry = event.getAxisValue(MotionEvent.AXIS_RZ).let { if (abs(it) < deadzone) 0f else it }
            if (rx != 0f || ry != 0f) {
                viewModel.addLookDelta(rx * 18f, ry * 14f)
            }
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    private fun syncKeyboardMovement() {
        var mx = 0f
        var my = 0f
        if (KeyEvent.KEYCODE_W in pressedMoveKeys || KeyEvent.KEYCODE_DPAD_UP in pressedMoveKeys) my += 1f
        if (KeyEvent.KEYCODE_S in pressedMoveKeys || KeyEvent.KEYCODE_DPAD_DOWN in pressedMoveKeys) my -= 1f
        if (KeyEvent.KEYCODE_D in pressedMoveKeys || KeyEvent.KEYCODE_DPAD_RIGHT in pressedMoveKeys) mx += 1f
        if (KeyEvent.KEYCODE_A in pressedMoveKeys || KeyEvent.KEYCODE_DPAD_LEFT in pressedMoveKeys) mx -= 1f
        viewModel.setMoveInput(mx, my)
    }

    private fun hideSystemBarsForLandscapeGame() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private companion object {
        val MOVE_KEY_CODES = setOf(
            KeyEvent.KEYCODE_W,
            KeyEvent.KEYCODE_S,
            KeyEvent.KEYCODE_A,
            KeyEvent.KEYCODE_D,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT
        )
    }
}
