package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.model.CrosshairPromptState
import com.example.game.model.GameScreenState
import com.example.game.model.HudUiState
import com.example.game.model.ItemType
import com.example.game.model.PlayerMode
import com.example.game.model.TargetFps
import com.example.game.model.TvPlaybackState
import com.example.game.model.Vec3
import com.example.game.render.HouseGLSurfaceView
import com.example.game.world.HouseEngine
import kotlinx.coroutines.flow.StateFlow
import com.example.ui.theme.AgedParchment
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberLantern
import com.example.ui.theme.AshGray
import com.example.ui.theme.BloodRust
import com.example.ui.theme.BoneParchment
import com.example.ui.theme.EscapeEmerald
import com.example.ui.theme.ManorCharcoal
import com.example.ui.theme.ManorSurface
import com.example.ui.theme.ManorVoid
import com.example.ui.theme.OxidizedIronBorder
import com.example.ui.theme.PatinaGreenDark
import com.example.ui.theme.RivetBronze
import com.example.ui.theme.RustedSteelTrack
import com.example.ui.theme.WarningCrimson
import com.example.ui.theme.WaxSealCrimson
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun GameHudScreen(
    uiState: HudUiState,
    engine: HouseEngine,
    crosshairState: StateFlow<CrosshairPromptState>? = null,
    onRenderFrame: (Float) -> Unit,
    onFirstFrameRendered: () -> Unit = {},
    onMoveInput: (Float, Float) -> Unit,
    onLookDelta: (Float, Float) -> Unit,
    onInteract: () -> Unit,
    onWellCrankDelta: (Float) -> Unit = {},
    onCloseWellCrank: () -> Unit = {},
    onToggleCrouch: () -> Unit,
    onToggleFlashlight: () -> Unit,
    onThrowItem: () -> Unit = {},
    onUseTool: () -> Unit = {},
    onToggleChecklist: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onExitToTitle: () -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onTargetFpsChange: (TargetFps) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onSfxVolumeChange: (Float) -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onGameplayMusicEnabledChange: (Boolean) -> Unit = {},
    onSecretModClick: () -> Unit = {},
    onOpenModMenu: () -> Unit = {},
    onCloseModMenu: () -> Unit = {},
    onToggleModNoClip: () -> Unit = {},
    onToggleModFly: () -> Unit = {},
    onToggleModGhostMode: () -> Unit = {},
    onToggleModFreezeHaseeb: () -> Unit = {},
    onToggleModSpeedBoost: () -> Unit = {},
    onToggleModFullbright: () -> Unit = {},
    onToggleDebugCoords: () -> Unit = {},
    onFlyVerticalInput: (Float) -> Unit = {},
    onModSpawnItem: (ItemType, Boolean) -> Unit = { _, _ -> },
    onModTeleportTo: (Vec3, Float) -> Unit = { _, _ -> },
    onModStunHaseeb: () -> Unit = {},
    onModUnlockAllEscapes: () -> Unit = {},
    onModOpenAllDoors: () -> Unit = {},
    onModTriggerHaseebTrap: () -> Unit = {},
    onModTriggerBalconyThrow: () -> Unit = {},
    onModCallHaseebToPlayer: () -> Unit = {},
    onModTriggerPepperBlind: () -> Unit = {},
    onModTriggerTaserRagdoll: () -> Unit = {},
    onModTriggerAudioEvent: (String) -> Unit = {},
    onModSkipToDay5: () -> Unit = {},
    onTvVideoFinished: () -> Unit = {}
) {
    val isTvBlocking = uiState.tvPlaybackState == TvPlaybackState.STATIC_NOISE ||
        uiState.tvPlaybackState == TvPlaybackState.FADING_TO_VIDEO ||
        uiState.tvPlaybackState == TvPlaybackState.PLAYING_VIDEO ||
        uiState.tvPlaybackState == TvPlaybackState.FADING_FROM_VIDEO ||
        uiState.tvPlaybackState == TvPlaybackState.BLASTING

    BackHandler {
        when {
            isTvBlocking -> Unit
            uiState.showModMenu -> onCloseModMenu()
            uiState.showSettingsDialog -> onCloseSettings()
            uiState.showEscapeChecklist -> onToggleChecklist()
            uiState.showWellCrankOverlay -> onCloseWellCrank()
            uiState.screenState == GameScreenState.PLAYING -> onPause()
            uiState.screenState == GameScreenState.PAUSED -> onResume()
            uiState.screenState == GameScreenState.ESCAPED || uiState.screenState == GameScreenState.GAME_OVER -> onExitToTitle()
        }
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val glView = remember {
        HouseGLSurfaceView(context, engine, onRenderFrame, onFirstFrameRendered)
    }

    LaunchedEffect(uiState.targetFps, glView) {
        glView.applyTargetFps(uiState.targetFps)
    }

    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView.onPause()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Live 3D OpenGL ES Viewport
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Chase vignette (subtle very dark blood-red outer border) & knockout blackout
        AnimatedVisibility(
            visible = uiState.isChasedByHaseeb && uiState.screenState == GameScreenState.PLAYING,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(300))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            0.0f to Color.Transparent,
                            0.58f to Color.Transparent,
                            0.82f to Color(0xFF280305).copy(alpha = 0.10f),
                            1.0f to Color(0xFF320406).copy(alpha = 0.25f)
                        )
                    )
            )
        }
        if (uiState.knockoutFlashAlpha > 0.01f) {
            val darkMix = if (uiState.screenState == GameScreenState.CAUGHT_COLLAPSE) {
                ((uiState.knockoutFlashAlpha - 0.56f) / 0.42f).coerceIn(0f, 1f)
            } else 0f
            val hitTint = Color(
                red = (0.34f * (1f - darkMix)),
                green = (0.03f * (1f - darkMix)),
                blue = (0.04f * (1f - darkMix)),
                alpha = uiState.knockoutFlashAlpha.coerceIn(0f, 1f)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(hitTint)
            )
        }
        if (uiState.balconyFadeToBlackAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = uiState.balconyFadeToBlackAlpha.coerceIn(0f, 1f)))
            )
        }
        if (uiState.stunFlashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF3CC4FF).copy(alpha = uiState.stunFlashAlpha * 0.42f))
            )
        }

        // 2b. Wake-Up Eyelid Blink Overlay (instant enter prevents post-death bed flash)
        AnimatedVisibility(
            visible = uiState.isWakingUp || uiState.wakeEyelidOpen < 0.99f,
            enter = EnterTransition.None,
            exit = fadeOut(tween(260))
        ) {
            WakeUpEyelidOverlay(
                openFraction = uiState.wakeEyelidOpen,
                day = uiState.currentDay,
                isPractice = !uiState.difficulty.haseebPresent
            )
        }

        // 3. Hiding keyhole/slat shadow vignette (zero hint badge)
        AnimatedVisibility(
            visible = uiState.playerMode == PlayerMode.HIDING && uiState.screenState == GameScreenState.PLAYING,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            HidingVignetteOverlay()
        }

        // 4. Multi-touch Left Move / Right Look Gesture Layer (hidden/locked until standing out of bed or during TV playback)
        if (uiState.screenState == GameScreenState.PLAYING && !uiState.isWakingUp && !isTvBlocking) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight()
                ) {
                    if (uiState.playerMode != PlayerMode.HIDING) {
                        VirtualJoystickZone(
                            isSprinting = uiState.isAdrenalineSprinting,
                            onMoveInput = onMoveInput,
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val pointerId = down.id
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) break
                                    val delta = change.positionChange()
                                    if (delta != Offset.Zero) {
                                        onLookDelta(delta.x, delta.y)
                                        change.consume()
                                    }
                                }
                            }
                        }
                )
            }
        }

        // 5. Center Crosshair & Contextual Prompt (isolated state collection avoids full-HUD recomposition)
        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.PLAYING && !uiState.isWakingUp && uiState.playerMode != PlayerMode.HIDING,
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            CrosshairHudLayer(
                crosshairState = crosshairState,
                fallbackPrompt = uiState.interactPrompt,
                fallbackCanInteract = uiState.canInteract
            )
        }

        // 5b. Transient Scary Gameplay Text (no background/panel, "Haseeb" highlighted in red)
        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.PLAYING && !uiState.isWakingUp && !uiState.toastMessage.isNullOrBlank(),
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(320)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 68.dp, start = 24.dp, end = 24.dp)
        ) {
            val rawMsg = uiState.toastMessage.orEmpty()
            val styledMsg = remember(rawMsg) {
                buildAnnotatedString {
                    val idx = rawMsg.indexOf("Haseeb", ignoreCase = true)
                    if (idx >= 0) {
                        append(rawMsg.substring(0, idx))
                        withStyle(
                            SpanStyle(
                                color = WarningCrimson,
                                fontWeight = FontWeight.ExtraBold
                            )
                        ) {
                            append(rawMsg.substring(idx, idx + 6))
                        }
                        append(rawMsg.substring(idx + 6))
                    } else {
                        append(rawMsg)
                    }
                }
            }
            Text(
                text = styledMsg,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.96f),
                        offset = Offset(0f, 3f),
                        blurRadius = 12f
                    )
                ),
                color = BoneParchment,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("hud_toast_banner")
            )
        }

        // 6. Top Rusted Iron HUD Bar
        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.PLAYING && !uiState.isWakingUp,
            enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { -it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            TopHudBar(
                uiState = uiState,
                onToggleChecklist = onToggleChecklist,
                onOpenModMenu = onOpenModMenu,
                onPause = onPause
            )
        }

        // 6b. Live Debug Coordinates Pill (when enabled via Mod Menu)
        AnimatedVisibility(
            visible = uiState.showDebugCoords && uiState.screenState == GameScreenState.PLAYING && !uiState.isWakingUp,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 16.dp, top = 62.dp)
        ) {
            DebugCoordinatesHudPill(uiState = uiState)
        }

        // 6c. Fly Mode Up / Down Vertical Controls
        AnimatedVisibility(
            visible = uiState.modFly && uiState.screenState == GameScreenState.PLAYING && !uiState.isWakingUp,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(start = 16.dp)
        ) {
            FlyVerticalControls(onVerticalInput = onFlyVerticalInput)
        }

        // 7. Escape Checklist Parchment Popover
        AnimatedVisibility(
            visible = uiState.showEscapeChecklist && uiState.screenState == GameScreenState.PLAYING && !uiState.isWakingUp,
            enter = ManorMotion.popoverEnter,
            exit = ManorMotion.popoverExit,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 60.dp, end = 16.dp)
        ) {
            EscapeChecklistCard(uiState = uiState, onClose = onToggleChecklist)
        }

        // 8. Bottom Controls + Bear Trap Escape Bar (only once standing out of bed)
        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.PLAYING && !uiState.isWakingUp,
            enter = fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                slideInVertically(spring(dampingRatio = 0.80f, stiffness = 500f)) { it / 4 },
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                val smoothTrapProgress by animateFloatAsState(
                    targetValue = uiState.bearTrapEscapeProgress.coerceIn(0.03f, 1f),
                    animationSpec = tween(100),
                    label = "trap_progress"
                )
                AnimatedVisibility(
                    visible = uiState.isTrappedInBearTrap,
                    enter = fadeIn(tween(160)) +
                        scaleIn(initialScale = 0.90f, animationSpec = ManorMotion.modalPanelScaleSpec) +
                        slideInVertically(tween(180)) { it / 4 },
                    exit = fadeOut(tween(130)) +
                        scaleOut(targetScale = 0.94f, animationSpec = tween(130)) +
                        slideOutVertically(tween(130)) { it / 5 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 26.dp)
                ) {
                    RustedIronPanel(
                        borderColor = WarningCrimson,
                        showRivets = false,
                        cornerRadius = 12.dp
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "BEAR TRAP — PRY JAWS OPEN",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                color = BoneParchment
                            )
                            Box(
                                modifier = Modifier
                                    .width(230.dp)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(RustedSteelTrack)
                                    .border(1.dp, OxidizedIronBorder, RoundedCornerShape(6.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(smoothTrapProgress)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(AmberLantern)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = uiState.showWellCrankOverlay && !uiState.wellIsCranked && !uiState.isTrappedInBearTrap && uiState.playerMode != PlayerMode.HIDING,
                    enter = fadeIn(tween(170)) +
                        scaleIn(initialScale = 0.90f, animationSpec = ManorMotion.modalPanelScaleSpec),
                    exit = fadeOut(tween(130)) +
                        scaleOut(targetScale = 0.92f, animationSpec = tween(130)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 18.dp)
                ) {
                    WellCrankOverlay(
                        progress = uiState.wellCrankProgress,
                        onCrankDelta = onWellCrankDelta,
                        onClose = onCloseWellCrank
                    )
                }

                AnimatedVisibility(
                    visible = uiState.playerMode == PlayerMode.HIDING,
                    enter = fadeIn(tween(180)) +
                        scaleIn(initialScale = 0.90f, animationSpec = ManorMotion.modalPanelScaleSpec) +
                        slideInVertically(tween(180)) { it / 4 },
                    exit = fadeOut(tween(130)) +
                        scaleOut(targetScale = 0.92f, animationSpec = tween(130)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 22.dp)
                ) {
                    ForgedActionButton(
                        onClick = onInteract,
                        containerColor = WaxSealCrimson,
                        borderColor = RivetBronze,
                        contentColor = BoneParchment,
                        minHeight = 50.dp,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                        modifier = Modifier
                            .width(168.dp)
                            .testTag("get_out_button")
                    ) {
                        Text("GET OUT", style = MaterialTheme.typography.labelLarge, letterSpacing = 1.4.sp)
                    }
                }

                AnimatedVisibility(
                    visible = uiState.playerMode != PlayerMode.HIDING,
                    enter = fadeIn(tween(190)) +
                        scaleIn(
                            initialScale = 0.88f,
                            transformOrigin = TransformOrigin(0.5f, 0.5f),
                            animationSpec = ManorMotion.modalPanelScaleSpec
                        ),
                    exit = fadeOut(tween(140)) +
                        scaleOut(
                            targetScale = 0.88f,
                            transformOrigin = TransformOrigin(0.5f, 0.5f),
                            animationSpec = tween(140)
                        ),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(top = 74.dp, end = 48.dp)
                ) {
                    InteractActionButton(
                        crosshairState = crosshairState,
                        fallbackCanInteract = uiState.canInteract,
                        onInteract = onInteract
                    )
                }

                AnimatedVisibility(
                    visible = uiState.playerMode != PlayerMode.HIDING,
                    enter = fadeIn(tween(190)) +
                        scaleIn(
                            initialScale = 0.92f,
                            transformOrigin = TransformOrigin(0.92f, 0.92f),
                            animationSpec = ManorMotion.modalPanelScaleSpec
                        ),
                    exit = fadeOut(tween(140)) +
                        scaleOut(
                            targetScale = 0.92f,
                            transformOrigin = TransformOrigin(0.92f, 0.92f),
                            animationSpec = tween(140)
                        ),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 20.dp, bottom = 16.dp)
                ) {
                    BottomRightControls(
                        uiState = uiState,
                        onToggleCrouch = onToggleCrouch,
                        onToggleFlashlight = onToggleFlashlight,
                        onThrowItem = onThrowItem,
                        onUseTool = onUseTool
                    )
                }
            }
        }

        // 9b. Day 1 Kashmiri Plea Subtitle
        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.CAUGHT_COLLAPSE && uiState.isDay1PleaActive,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 28.dp, vertical = 30.dp)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, BoneParchment.copy(alpha = 0.28f)),
                    modifier = Modifier.testTag("day1_plea_subtitle")
                ) {
                    Text(
                        text = uiState.day1PleaSubtitle ?: "YOU: Haseeb, please forgive me",
                        style = MaterialTheme.typography.titleMedium,
                        color = BoneParchment,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // 10. Day 5 Balcony Throw Cutscene Cinema Letterbox & Bare Subtitle
        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.DAY5_BALCONY_CUTSCENE,
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(220))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.94f))
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .align(Alignment.BottomCenter)
                        .background(Color.Black.copy(alpha = 0.94f))
                        .padding(horizontal = 24.dp)
                ) {
                    val caption = uiState.balconyCutsceneCaption
                    if (!caption.isNullOrBlank()) {
                        Text(
                            text = caption,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                shadow = androidx.compose.ui.graphics.Shadow(
                                    color = Color.Black,
                                    blurRadius = 8f
                                )
                            ),
                            color = BoneParchment.copy(alpha = 0.94f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // 11. Pause / Game Over / Escaped Overlays
        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.PAUSED,
            enter = ManorMotion.scrimEnter,
            exit = ManorMotion.scrimExit
        ) {
            PauseOverlay(
                uiState = uiState,
                isSettingsOpen = uiState.showSettingsDialog,
                onResume = onResume,
                onRestart = onRestart,
                onOpenSettings = onOpenSettings,
                onExitToTitle = onExitToTitle
            )
        }

        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.GAME_OVER,
            enter = ManorMotion.scrimEnter,
            exit = ManorMotion.scrimExit
        ) {
            GameOverOverlay(
                uiState = uiState,
                onTryAgain = onRestart,
                onExitToTitle = onExitToTitle
            )
        }

        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.ESCAPED,
            enter = ManorMotion.scrimEnter,
            exit = ManorMotion.scrimExit
        ) {
            EscapedVictoryOverlay(
                uiState = uiState,
                onPlayAgain = onRestart,
                onExitToTitle = onExitToTitle
            )
        }
    }

    AnimatedVisibility(
        visible = uiState.showSettingsDialog,
        enter = ManorMotion.scrimEnter,
        exit = ManorMotion.scrimExit
    ) {
        SettingsDialog(
            uiState = uiState,
            onDismiss = onCloseSettings,
            onTargetFpsChange = onTargetFpsChange,
            onSensitivityChange = onSensitivityChange,
            onSfxVolumeChange = onSfxVolumeChange,
            onMusicVolumeChange = onMusicVolumeChange,
            onGameplayMusicEnabledChange = onGameplayMusicEnabledChange,
            showSecretModButton = true,
            onSecretModClick = onSecretModClick
        )
    }

    AnimatedVisibility(
        visible = uiState.showModMenu,
        enter = ManorMotion.scrimEnter,
        exit = ManorMotion.scrimExit
    ) {
        ModMenuDialog(
            uiState = uiState,
            onDismiss = onCloseModMenu,
            onToggleNoClip = onToggleModNoClip,
            onToggleFly = onToggleModFly,
            onToggleGhostMode = onToggleModGhostMode,
            onToggleFreezeHaseeb = onToggleModFreezeHaseeb,
            onToggleSpeedBoost = onToggleModSpeedBoost,
            onToggleFullbright = onToggleModFullbright,
            onToggleDebugCoords = onToggleDebugCoords,
            onSpawnItem = onModSpawnItem,
            onTeleportTo = onModTeleportTo,
            onStunHaseeb = onModStunHaseeb,
            onUnlockAllEscapes = onModUnlockAllEscapes,
            onOpenAllDoors = onModOpenAllDoors,
            onTriggerHaseebTrap = onModTriggerHaseebTrap,
            onTriggerBalconyThrow = onModTriggerBalconyThrow,
            onCallHaseebToPlayer = onModCallHaseebToPlayer,
            onTriggerPepperBlind = onModTriggerPepperBlind,
            onTriggerTaserRagdoll = onModTriggerTaserRagdoll,
            onTriggerAudioEvent = onModTriggerAudioEvent,
            onSkipToDay5 = onModSkipToDay5
        )
    }

    // Master Bedroom VHS TV fade-to-black curtain & exact-aspect ExoPlayer video overlay
    if (uiState.tvFadeToBlackAlpha > 0.005f || uiState.tvPlaybackState == TvPlaybackState.PLAYING_VIDEO) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (uiState.tvPlaybackState == TvPlaybackState.PLAYING_VIDEO) 1f else uiState.tvFadeToBlackAlpha.coerceIn(0f, 1f)))
        )
    }
    if (uiState.tvPlaybackState == TvPlaybackState.PLAYING_VIDEO) {
        TvVideoOverlay(onFinished = onTvVideoFinished)
    }
}

@Composable
private fun VirtualJoystickZone(
    isSprinting: Boolean,
    onMoveInput: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val baseRadiusPx = with(density) { 52.dp.toPx() }
    var center by remember { mutableStateOf<Offset?>(null) }
    var knobOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val pointerId = down.id
                center = down.position
                knobOffset = Offset.Zero
                onMoveInput(0f, 0f)

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                    if (!change.pressed) break
                    val origin = center ?: down.position
                    val raw = change.position - origin
                    val dist = hypot(raw.x, raw.y)
                    val clamped = if (dist > baseRadiusPx) {
                        Offset(raw.x / dist * baseRadiusPx, raw.y / dist * baseRadiusPx)
                    } else {
                        raw
                    }
                    knobOffset = clamped
                    val nx = (clamped.x / baseRadiusPx).coerceIn(-1f, 1f)
                    val ny = (-clamped.y / baseRadiusPx).coerceIn(-1f, 1f)
                    onMoveInput(nx, ny)
                    change.consume()
                }
                center = null
                knobOffset = Offset.Zero
                onMoveInput(0f, 0f)
            }
        }
    ) {
        if (center == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 28.dp, bottom = 22.dp)
                    .size(102.dp)
                    .border(
                        1.5.dp,
                        if (isSprinting) WarningCrimson.copy(alpha = 0.72f) else RivetBronze.copy(alpha = 0.36f),
                        CircleShape
                    )
                    .background(ManorVoid.copy(alpha = 0.32f), CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(
                            if (isSprinting) WarningCrimson.copy(alpha = 0.58f) else BoneParchment.copy(alpha = 0.28f),
                            CircleShape
                        )
                )
            }
        } else {
            val c = center!!
            val outerPx = baseRadiusPx.roundToInt()
            Box(
                modifier = Modifier
                    .offset { IntOffset(c.x.roundToInt() - outerPx, c.y.roundToInt() - outerPx) }
                    .size(104.dp)
                    .border(2.dp, if (isSprinting) WarningCrimson else RivetBronze.copy(alpha = 0.75f), CircleShape)
                    .background(ManorCharcoal.copy(alpha = 0.44f), CircleShape)
            )
            val knobSizePx = with(density) { 21.dp.toPx() }.roundToInt()
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (c.x + knobOffset.x).roundToInt() - knobSizePx,
                            (c.y + knobOffset.y).roundToInt() - knobSizePx
                        )
                    }
                    .size(42.dp)
                    .background(if (isSprinting) WarningCrimson else AmberGlow.copy(alpha = 0.88f), CircleShape)
            )
        }
    }
}

@Composable
private fun CrosshairHudLayer(
    crosshairState: StateFlow<CrosshairPromptState>?,
    fallbackPrompt: String?,
    fallbackCanInteract: Boolean,
    modifier: Modifier = Modifier
) {
    val state = if (crosshairState != null) {
        crosshairState.collectAsStateWithLifecycle().value
    } else {
        CrosshairPromptState(prompt = fallbackPrompt, canInteract = fallbackCanInteract)
    }
    CrosshairOverlay(
        prompt = state.prompt,
        canInteract = state.canInteract,
        modifier = modifier
    )
}

@Composable
private fun CrosshairOverlay(
    prompt: String?,
    canInteract: Boolean,
    modifier: Modifier = Modifier
) {
    val hasPrompt = !prompt.isNullOrEmpty()
    var lastNonEmptyPrompt by remember { mutableStateOf("") }
    if (hasPrompt) {
        lastNonEmptyPrompt = prompt!!
    }
    val dotScale by animateFloatAsState(
        targetValue = if (canInteract) 1.32f else 1f,
        animationSpec = tween(durationMillis = 65),
        label = "crosshair_dot_scale"
    )
    val promptAlpha by animateFloatAsState(
        targetValue = if (hasPrompt) 1f else 0f,
        animationSpec = tween(durationMillis = if (hasPrompt) 55 else 75),
        label = "crosshair_prompt_alpha"
    )
    val dotColor = if (canInteract) AmberGlow else BoneParchment.copy(alpha = 0.74f)
    val ringColor = ManorVoid.copy(alpha = 0.80f)
    val borderColor = if (canInteract) RivetBronze else OxidizedIronBorder.copy(alpha = 0.65f)
    val promptColor = if (canInteract) AmberGlow else BoneParchment
    val formattedPrompt = remember(lastNonEmptyPrompt, promptColor) {
        val parenIdx = lastNonEmptyPrompt.indexOf(" (")
        if (parenIdx > 0 && lastNonEmptyPrompt.endsWith(")")) {
            buildAnnotatedString {
                withStyle(SpanStyle(color = promptColor)) {
                    append(lastNonEmptyPrompt.substring(0, parenIdx))
                }
                withStyle(SpanStyle(color = AshGray)) {
                    append(lastNonEmptyPrompt.substring(parenIdx))
                }
            }
        } else {
            buildAnnotatedString {
                withStyle(SpanStyle(color = promptColor)) {
                    append(lastNonEmptyPrompt)
                }
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(10.dp)
                .graphicsLayer {
                    scaleX = dotScale
                    scaleY = dotScale
                }
                .drawBehind {
                    val r = size.minDimension * 0.42f
                    drawCircle(color = dotColor, radius = r)
                    drawCircle(color = ringColor, radius = r, style = Stroke(width = 1.5.dp.toPx()))
                }
        )
        if (lastNonEmptyPrompt.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ManorCharcoal.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = 26.dp)
                    .graphicsLayer {
                        alpha = promptAlpha
                        val s = 0.94f + 0.06f * promptAlpha
                        scaleX = s
                        scaleY = s
                    }
            ) {
                Text(
                    text = formattedPrompt,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun WellCrankOverlay(
    progress: Float,
    onCrankDelta: (Float) -> Unit,
    onClose: () -> Unit
) {
    var wheelAngleDeg by remember { mutableStateOf(0f) }

    val clampedProgress = progress.coerceIn(0f, 1f)
    val pct = (clampedProgress * 100f).toInt()

    RustedIronPanel(
        borderColor = RivetBronze,
        showRivets = true,
        cornerRadius = 14.dp
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Text(
                text = "WELL  •  $pct%",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp, letterSpacing = 1.2.sp),
                color = BoneParchment
            )
            Text(
                text = "Rotate wheel to raise bucket",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
                color = AshGray
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(124.dp)
                    .testTag("well_crank_wheel")
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val cx = size.width * 0.5f
                            val cy = size.height * 0.5f
                            var prevAngle = atan2(down.position.y - cy, down.position.x - cx)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val dx = change.position.x - cx
                                val dy = change.position.y - cy
                                if (hypot(dx, dy) > 12f) {
                                    val curAngle = atan2(dy, dx)
                                    var dA = curAngle - prevAngle
                                    while (dA > PI.toFloat()) dA -= (2f * PI.toFloat())
                                    while (dA < -PI.toFloat()) dA += (2f * PI.toFloat())
                                    prevAngle = curAngle
                                    val turnDelta = abs(dA) / (2f * PI.toFloat() * 8.0f)
                                    if (turnDelta > 0.0005f) {
                                        wheelAngleDeg += Math.toDegrees(dA.toDouble()).toFloat()
                                        onCrankDelta(turnDelta)
                                    }
                                }
                                change.consume()
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 7.dp.toPx()
                    val pad = strokeW * 0.65f
                    val arcSize = Size(size.width - pad * 2f, size.height - pad * 2f)
                    val topLeft = Offset(pad, pad)
                    drawArc(
                        color = RustedSteelTrack,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW)
                    )
                    drawArc(
                        color = AmberLantern,
                        startAngle = -90f,
                        sweepAngle = clampedProgress * 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    val r = size.minDimension * 0.34f
                    rotate(degrees = wheelAngleDeg) {
                        drawCircle(color = ManorSurface, radius = r)
                        drawCircle(color = RivetBronze, radius = r, style = Stroke(width = 3.dp.toPx()))
                        for (s in 0 until 4) {
                            rotate(degrees = s * 90f) {
                                drawLine(
                                    color = AgedParchment.copy(alpha = 0.8f),
                                    start = Offset(center.x, center.y - r + 2.dp.toPx()),
                                    end = Offset(center.x, center.y + r - 2.dp.toPx()),
                                    strokeWidth = 3.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                        drawCircle(
                            color = AmberGlow,
                            radius = 6.dp.toPx(),
                            center = Offset(center.x, center.y - r * 0.72f)
                        )
                    }
                    drawCircle(color = RivetBronze, radius = 6.dp.toPx())
                }
            }
            ForgedActionButton(
                onClick = onClose,
                containerColor = ManorCharcoal,
                borderColor = OxidizedIronBorder,
                contentColor = BoneParchment,
                minHeight = 48.dp,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
                modifier = Modifier.testTag("well_crank_close_button")
            ) {
                Text("CLOSE", style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp))
            }
        }
    }
}

@Composable
private fun TopHudBar(
    uiState: HudUiState,
    onToggleChecklist: () -> Unit,
    onOpenModMenu: () -> Unit,
    onPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mins = uiState.elapsedSeconds / 60
    val secs = uiState.elapsedSeconds % 60
    val timeText = "%02d:%02d".format(mins, secs)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = ManorCharcoal.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, OxidizedIronBorder)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
            ) {
                if (!uiState.difficulty.haseebPresent) {
                    Text(
                        text = "PRACTICE",
                        style = MaterialTheme.typography.labelSmall,
                        color = EscapeEmerald,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = "DAY ${uiState.currentDay}/${uiState.maxDays}",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarningCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(text = timeText, style = MaterialTheme.typography.labelSmall, color = AmberGlow)
                Text(
                    text = "${uiState.currentRoomName} • ${uiState.currentFloorName}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = AgedParchment
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ManorCharcoal.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, OxidizedIronBorder)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    val noiseFill by animateFloatAsState(
                        targetValue = uiState.noiseLevel.coerceIn(0.04f, 1f),
                        animationSpec = tween(55),
                        label = "noise_fill"
                    )
                    val noiseIconTint by animateColorAsState(
                        targetValue = if (uiState.noiseLevel > 0.55f) WarningCrimson else AmberLantern,
                        animationSpec = ManorMotion.colorTween,
                        label = "noise_icon_tint"
                    )
                    val noiseBarTint by animateColorAsState(
                        targetValue = if (uiState.noiseLevel > 0.6f) WarningCrimson else AmberGlow,
                        animationSpec = ManorMotion.colorTween,
                        label = "noise_bar_tint"
                    )
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = "Noise level",
                        tint = noiseIconTint,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(RustedSteelTrack)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(noiseFill)
                                .clip(RoundedCornerShape(4.dp))
                                .background(noiseBarTint)
                        )
                    }
                }
            }

            val anyRouteReady = uiState.frontLocks.allUnlocked || uiState.backyardLocks.allUnlocked
            val checklistShape = RoundedCornerShape(12.dp)
            val checklistBorder by animateColorAsState(
                targetValue = if (anyRouteReady) EscapeEmerald else RivetBronze,
                animationSpec = ManorMotion.colorTween,
                label = "checklist_border"
            )
            val checklistTint by animateColorAsState(
                targetValue = if (anyRouteReady) EscapeEmerald else AmberGlow,
                animationSpec = ManorMotion.colorTween,
                label = "checklist_tint"
            )
            Surface(
                shape = checklistShape,
                color = ManorCharcoal.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, checklistBorder),
                modifier = Modifier
                    .clip(checklistShape)
                    .tactileSpringClickable { onToggleChecklist() }
                    .testTag("escape_checklist_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Escape locks checklist",
                        tint = checklistTint,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "F:${uiState.frontLocks.unlockedCount}/4 • G:${uiState.backyardLocks.unlockedCount}/2",
                        style = MaterialTheme.typography.labelSmall,
                        color = BoneParchment
                    )
                }
            }

            if (uiState.modMenuUnlocked) {
                val modInteraction = remember { MutableInteractionSource() }
                val modScale = rememberTactileScale(modInteraction, pressedScale = 0.90f)
                Surface(
                    shape = CircleShape,
                    color = ManorCharcoal.copy(alpha = 0.90f),
                    border = BorderStroke(1.2.dp, AmberGlow.copy(alpha = 0.72f)),
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer {
                            scaleX = modScale
                            scaleY = modScale
                        }
                ) {
                    IconButton(
                        onClick = onOpenModMenu,
                        interactionSource = modInteraction,
                        modifier = Modifier.testTag("hud_mod_menu_button")
                    ) {
                        Icon(Icons.Default.Build, contentDescription = "Open mod menu", tint = AmberGlow)
                    }
                }
            }

            val pauseInteraction = remember { MutableInteractionSource() }
            val pauseScale = rememberTactileScale(pauseInteraction, pressedScale = 0.90f)
            Surface(
                shape = CircleShape,
                color = ManorCharcoal.copy(alpha = 0.90f),
                border = BorderStroke(1.2.dp, OxidizedIronBorder),
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        scaleX = pauseScale
                        scaleY = pauseScale
                    }
            ) {
                IconButton(
                    onClick = onPause,
                    interactionSource = pauseInteraction,
                    modifier = Modifier.testTag("pause_button")
                ) {
                    Icon(Icons.Default.Pause, contentDescription = "Pause game", tint = BoneParchment)
                }
            }
        }
    }
}

@Composable
private fun BottomRightControls(
    uiState: HudUiState,
    onToggleCrouch: () -> Unit,
    onToggleFlashlight: () -> Unit,
    onThrowItem: () -> Unit,
    onUseTool: () -> Unit,
    modifier: Modifier = Modifier
) {
    val held = uiState.heldItem
    var lastHeld by remember { mutableStateOf(held) }
    if (held != null) lastHeld = held
    var lastDefenseTool by remember { mutableStateOf(held?.takeIf { it.isDefenseTool }) }
    if (held != null && held.isDefenseTool) lastDefenseTool = held
    val haptics = LocalHapticFeedback.current

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        AnimatedVisibility(
            visible = held != null,
            enter = fadeIn(tween(170)) +
                slideInHorizontally(spring(dampingRatio = 0.78f, stiffness = 560f)) { it / 3 } +
                scaleIn(initialScale = 0.90f, animationSpec = ManorMotion.modalPanelScaleSpec),
            exit = fadeOut(tween(130)) +
                slideOutHorizontally(tween(130)) { it / 3 } +
                scaleOut(targetScale = 0.92f, animationSpec = tween(130))
        ) {
            val activeHeld = held ?: lastHeld
            if (activeHeld != null) {
                val statusText = when (activeHeld) {
                    ItemType.PEPPER_SPRAY -> if (uiState.heldItemCharges <= 0) {
                        "${activeHeld.displayName} (Empty)"
                    } else {
                        activeHeld.displayName
                    }
                    ItemType.SHOCK_TASER -> if (uiState.taserCooldownSec > 0.05f) {
                        "${activeHeld.displayName} (${ceil(uiState.taserCooldownSec).toInt()}s)"
                    } else {
                        activeHeld.displayName
                    }
                    else -> activeHeld.displayName
                }
                val throwInteraction = remember { MutableInteractionSource() }
                val throwScale = rememberTactileScale(throwInteraction, pressedScale = 0.88f)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ManorCharcoal.copy(alpha = 0.92f),
                    border = BorderStroke(1.2.dp, RivetBronze)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        Icon(Icons.Default.Inventory2, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp),
                            color = BoneParchment
                        )
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onThrowItem()
                            },
                            interactionSource = throwInteraction,
                            shape = CircleShape,
                            color = WaxSealCrimson,
                            border = BorderStroke(1.2.dp, RivetBronze),
                            modifier = Modifier
                                .size(48.dp)
                                .graphicsLayer {
                                    scaleX = throwScale
                                    scaleY = throwScale
                                }
                                .testTag("throw_button")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    Icons.Default.NorthEast,
                                    contentDescription = "Throw held item",
                                    tint = AmberGlow,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = held != null && held.isDefenseTool,
                enter = fadeIn(tween(170)) + scaleIn(initialScale = 0.72f, animationSpec = ManorMotion.modalPanelScaleSpec),
                exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.78f, animationSpec = tween(130))
            ) {
                val defenseTool = held?.takeIf { it.isDefenseTool } ?: lastDefenseTool
                val ready = defenseTool != ItemType.SHOCK_TASER || uiState.taserCooldownSec <= 0.05f
                val toolBg by animateColorAsState(
                    targetValue = if (ready) PatinaGreenDark else ManorCharcoal.copy(alpha = 0.84f),
                    animationSpec = ManorMotion.colorTween,
                    label = "tool_bg"
                )
                val toolBorder by animateColorAsState(
                    targetValue = if (ready) EscapeEmerald else OxidizedIronBorder,
                    animationSpec = ManorMotion.colorTween,
                    label = "tool_border"
                )
                val toolTint by animateColorAsState(
                    targetValue = if (ready) AmberGlow else AshGray,
                    animationSpec = ManorMotion.colorTween,
                    label = "tool_tint"
                )
                val toolInteraction = remember { MutableInteractionSource() }
                val toolScale = rememberTactileScale(toolInteraction, pressedScale = 0.88f)
                Surface(
                    shape = CircleShape,
                    color = toolBg,
                    border = BorderStroke(1.5.dp, toolBorder),
                    modifier = Modifier
                        .size(50.dp)
                        .graphicsLayer {
                            scaleX = toolScale
                            scaleY = toolScale
                        }
                ) {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUseTool()
                        },
                        interactionSource = toolInteraction,
                        modifier = Modifier.fillMaxSize().testTag("use_tool_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = "Use ${defenseTool?.displayName ?: "tool"}",
                            tint = toolTint
                        )
                    }
                }
            }

            if (uiState.darkMode) {
                val torchInteraction = remember { MutableInteractionSource() }
                val torchScale = rememberTactileScale(torchInteraction, pressedScale = 0.88f)
                val torchBg by animateColorAsState(
                    targetValue = if (uiState.isFlashlightOn) ManorSurface else ManorCharcoal.copy(alpha = 0.84f),
                    animationSpec = ManorMotion.colorTween,
                    label = "torch_bg"
                )
                val torchBorder by animateColorAsState(
                    targetValue = if (uiState.isFlashlightOn) AmberGlow else OxidizedIronBorder,
                    animationSpec = ManorMotion.colorTween,
                    label = "torch_border"
                )
                val torchTint by animateColorAsState(
                    targetValue = if (uiState.isFlashlightOn) AmberGlow else AshGray,
                    animationSpec = ManorMotion.colorTween,
                    label = "torch_tint"
                )
                Surface(
                    shape = CircleShape,
                    color = torchBg,
                    border = BorderStroke(1.5.dp, torchBorder),
                    modifier = Modifier
                        .size(50.dp)
                        .graphicsLayer {
                            scaleX = torchScale
                            scaleY = torchScale
                        }
                ) {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleFlashlight()
                        },
                        interactionSource = torchInteraction,
                        modifier = Modifier.testTag("flashlight_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.isFlashlightOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                            contentDescription = "Toggle flashlight",
                            tint = torchTint
                        )
                    }
                }
            }

            val crouching = uiState.playerMode == PlayerMode.CROUCHING
            val crouchInteraction = remember { MutableInteractionSource() }
            val crouchScale = rememberTactileScale(crouchInteraction, pressedScale = 0.88f)
            val crouchBg by animateColorAsState(
                targetValue = if (crouching) WaxSealCrimson else ManorCharcoal.copy(alpha = 0.84f),
                animationSpec = ManorMotion.colorTween,
                label = "crouch_bg"
            )
            val crouchBorder by animateColorAsState(
                targetValue = if (crouching) RivetBronze else OxidizedIronBorder,
                animationSpec = ManorMotion.colorTween,
                label = "crouch_border"
            )
            Surface(
                shape = CircleShape,
                color = crouchBg,
                border = BorderStroke(1.5.dp, crouchBorder),
                modifier = Modifier
                    .size(50.dp)
                    .graphicsLayer {
                        scaleX = crouchScale
                        scaleY = crouchScale
                    }
            ) {
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleCrouch()
                    },
                    interactionSource = crouchInteraction,
                    modifier = Modifier.testTag("crouch_button")
                ) {
                    Icon(
                        imageVector = if (crouching) Icons.Default.AccessibilityNew else Icons.AutoMirrored.Filled.DirectionsRun,
                        contentDescription = if (crouching) "Stand up" else "Crouch",
                        tint = BoneParchment
                    )
                }
            }
        }
    }
}

@Composable
private fun InteractActionButton(
    crosshairState: StateFlow<CrosshairPromptState>?,
    fallbackCanInteract: Boolean,
    onInteract: () -> Unit
) {
    val canInteract = if (crosshairState != null) {
        crosshairState.collectAsStateWithLifecycle().value.canInteract
    } else {
        fallbackCanInteract
    }
    val haptics = LocalHapticFeedback.current
    val interactInteraction = remember { MutableInteractionSource() }
    val interactPressed by interactInteraction.collectIsPressedAsState()
    val interactScale by animateFloatAsState(
        targetValue = when {
            interactPressed -> 0.88f
            canInteract -> 1.08f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 80),
        label = "interact_scale"
    )
    // Granny-style borderless hand button: no background, no outline, 80% opacity, subtle shadow for visibility
    val handTint = if (canInteract) AmberGlow else BoneParchment
    IconButton(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onInteract()
        },
        interactionSource = interactInteraction,
        modifier = Modifier
            .size(82.dp)
            .graphicsLayer {
                alpha = 0.80f
                scaleX = interactScale
                scaleY = interactScale
            }
            .testTag("interact_button")
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            // Soft dark offset shadow so the translucent hand stays crisp against bright walls & dark rooms
            Icon(
                imageVector = Icons.Default.PanTool,
                contentDescription = null,
                tint = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .size(62.dp)
                    .offset(x = 2.dp, y = 2.dp)
            )
            Icon(
                imageVector = Icons.Default.PanTool,
                contentDescription = "Interact",
                tint = handTint,
                modifier = Modifier.size(62.dp)
            )
        }
    }
}

@Composable
private fun WakeUpEyelidOverlay(
    openFraction: Float,
    day: Int,
    isPractice: Boolean
) {
    val open = openFraction.coerceIn(0f, 1f)
    val closedAmt = 1f - open
    val solidBlackAlpha = (1f - ((open - 0.02f) / 0.16f).coerceIn(0f, 1f))
    val drowsyHazeAlpha = (closedAmt * 0.42f).coerceIn(0f, 0.42f)
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (solidBlackAlpha >= 0.995f) {
                drawRect(Color.Black)
                return@Canvas
            }
            if (drowsyHazeAlpha > 0.005f) {
                drawRect(Color.Black.copy(alpha = drowsyHazeAlpha))
            }
            val midY = h * 0.5f
            val cornerLift = (open * open) * h * 0.28f
            val centerOpenHalf = (open * h * 0.68f)
            val cornerTopY = (midY - cornerLift).coerceAtLeast(-h * 0.12f)
            val cornerBotY = (midY + cornerLift).coerceAtMost(h * 1.12f)
            val upperApexY = (midY - centerOpenHalf).coerceAtLeast(-h * 0.28f)
            val lowerApexY = (midY + centerOpenHalf).coerceAtMost(h * 1.28f)

            val upperPath = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, 0f)
                lineTo(w, 0f)
                lineTo(w, cornerTopY)
                cubicTo(
                    w * 0.72f, upperApexY,
                    w * 0.28f, upperApexY,
                    0f, cornerTopY
                )
                close()
            }
            val lowerPath = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, h)
                lineTo(0f, cornerBotY)
                cubicTo(
                    w * 0.28f, lowerApexY,
                    w * 0.72f, lowerApexY,
                    w, cornerBotY
                )
                lineTo(w, h)
                close()
            }
            // Outer solid eyelid + softer inner lash shadow edge
            drawPath(upperPath, Color.Black.copy(alpha = (0.86f + closedAmt * 0.14f).coerceIn(0f, 1f)))
            drawPath(lowerPath, Color.Black.copy(alpha = (0.86f + closedAmt * 0.14f).coerceIn(0f, 1f)))

            // Soft feathered periphery tunnel blur when barely awake
            val rimAlpha = (closedAmt * 0.68f).coerceIn(0f, 0.68f)
            if (rimAlpha > 0.02f) {
                drawRect(
                    brush = Brush.radialGradient(
                        0.0f to Color.Transparent,
                        (0.32f + open * 0.40f).coerceAtMost(0.85f) to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = rimAlpha)
                    )
                )
            }
            if (solidBlackAlpha > 0.005f) {
                drawRect(Color.Black.copy(alpha = solidBlackAlpha))
            }
        }
        val captionAlpha = (1f - ((open - 0.04f) / 0.36f).coerceIn(0f, 1f))
        if (captionAlpha > 0.02f) {
            val captionScale = 0.94f + captionAlpha * 0.06f
            Text(
                text = if (isPractice) "PRACTICE" else "DAY $day",
                style = MaterialTheme.typography.displayMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 6.sp
                ),
                color = BoneParchment.copy(alpha = captionAlpha),
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        scaleX = captionScale
                        scaleY = captionScale
                    }
            )
        }
    }
}

@Composable
private fun HidingVignetteOverlay() {
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, ManorVoid.copy(alpha = 0.92f)),
                radius = size.maxDimension * 0.55f
            )
        )
        drawRect(
            color = ManorVoid.copy(alpha = 0.88f),
            topLeft = Offset.Zero,
            size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.14f)
        )
        drawRect(
            color = ManorVoid.copy(alpha = 0.88f),
            topLeft = Offset(0f, size.height * 0.86f),
            size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.14f)
        )
    }
}

