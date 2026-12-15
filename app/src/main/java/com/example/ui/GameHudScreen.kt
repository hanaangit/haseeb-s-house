package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material.icons.filled.Favorite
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.game.model.GameScreenState
import com.example.game.model.HudUiState
import com.example.game.model.ItemType
import com.example.game.model.PlayerMode
import com.example.game.model.TargetFps
import com.example.game.render.HouseGLSurfaceView
import com.example.game.world.HouseEngine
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
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun GameHudScreen(
    uiState: HudUiState,
    engine: HouseEngine,
    onRenderFrame: (Float) -> Unit,
    onFirstFrameRendered: () -> Unit = {},
    onMoveInput: (Float, Float) -> Unit,
    onLookDelta: (Float, Float) -> Unit,
    onInteract: () -> Unit,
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
    onStormWeatherChange: (Boolean) -> Unit = {},
    onVolumetricFxChange: (Boolean) -> Unit = {},
    onDynamicBlackoutsChange: (Boolean) -> Unit = {},
    onVhsFilterChange: (Boolean) -> Unit = {}
) {
    BackHandler {
        when {
            uiState.showSettingsDialog -> onCloseSettings()
            uiState.showEscapeChecklist -> onToggleChecklist()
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
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(ManorVoid)) {
        // 1. Live 3D OpenGL ES Viewport
        AndroidView(
            factory = { glView },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Chase / Proximity Heartbeat Vignette, Lightning Rim & Flashes
        val tensionAlpha = if (uiState.screenState == GameScreenState.PLAYING) {
            maxOf(
                if (uiState.isChasedByHaseeb) 0.14f else 0f,
                uiState.tensionLevel * 0.16f + uiState.heartbeatPulse * 0.12f
            ).coerceIn(0f, 0.34f)
        } else 0f
        if (tensionAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, WarningCrimson.copy(alpha = tensionAlpha))
                        )
                    )
            )
        }
        if (uiState.lightningFlashAlpha > 0.03f && uiState.screenState == GameScreenState.PLAYING) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFFBBD6FF).copy(alpha = (uiState.lightningFlashAlpha * 0.10f).coerceIn(0f, 0.12f))
                            )
                        )
                    )
            )
        }
        if (uiState.knockoutFlashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(WarningCrimson.copy(alpha = uiState.knockoutFlashAlpha))
            )
        }
        if (uiState.stunFlashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF3CC4FF).copy(alpha = uiState.stunFlashAlpha * 0.42f))
            )
        }

        // 2a. Optional VHS Camcorder Filter Overlay
        if (uiState.vhsFilterEnabled &&
            (uiState.screenState == GameScreenState.PLAYING ||
                uiState.screenState == GameScreenState.CAUGHT_COLLAPSE ||
                uiState.screenState == GameScreenState.DAY5_BALCONY_CUTSCENE)
        ) {
            VhsCamcorderOverlay(
                day = uiState.currentDay,
                elapsedSeconds = uiState.elapsedSeconds
            )
        }

        // 2b. Wake-Up Eyelid Blink Overlay
        AnimatedVisibility(
            visible = uiState.isWakingUp || uiState.wakeEyelidOpen < 0.99f,
            enter = fadeIn(tween(140)),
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

        // 4. Multi-touch Left Move / Right Look Gesture Layer (hidden/locked until standing out of bed)
        if (uiState.screenState == GameScreenState.PLAYING && !uiState.isWakingUp) {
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

        // 5. Center Crosshair & Contextual Prompt
        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.PLAYING && !uiState.isWakingUp && uiState.playerMode != PlayerMode.HIDING,
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            CrosshairOverlay(
                prompt = uiState.interactPrompt,
                canInteract = uiState.canInteract
            )
        }

        // 6. Top Rusted Iron HUD Bar
        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.PLAYING && !uiState.isWakingUp,
            enter = fadeIn(tween(280)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            TopHudBar(
                uiState = uiState,
                onToggleChecklist = onToggleChecklist,
                onPause = onPause
            )
        }

        // 7. Escape Checklist Parchment Popover
        AnimatedVisibility(
            visible = uiState.showEscapeChecklist && uiState.screenState == GameScreenState.PLAYING && !uiState.isWakingUp,
            enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.95f, animationSpec = tween(200)),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.95f, animationSpec = tween(160)),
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
            enter = fadeIn(tween(280)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
            if (uiState.isTrappedInBearTrap) {
                RustedIronPanel(
                    borderColor = WarningCrimson,
                    showRivets = false,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 26.dp)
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
                                .clip(RoundedCornerShape(3.dp))
                                .background(RustedSteelTrack)
                                .border(1.dp, OxidizedIronBorder, RoundedCornerShape(3.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(uiState.bearTrapEscapeProgress.coerceIn(0.03f, 1f))
                                    .background(AmberLantern)
                            )
                        }
                    }
                }
            }

            if (uiState.playerMode == PlayerMode.HIDING) {
                ForgedActionButton(
                    onClick = onInteract,
                    containerColor = WaxSealCrimson,
                    borderColor = RivetBronze,
                    contentColor = BoneParchment,
                    minHeight = 50.dp,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 22.dp)
                        .width(168.dp)
                        .testTag("get_out_button")
                ) {
                    Text("GET OUT", style = MaterialTheme.typography.labelLarge, letterSpacing = 1.4.sp)
                }
            } else {
                BottomRightControls(
                    uiState = uiState,
                    onInteract = onInteract,
                    onToggleCrouch = onToggleCrouch,
                    onToggleFlashlight = onToggleFlashlight,
                    onThrowItem = onThrowItem,
                    onUseTool = onUseTool,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 20.dp, bottom = 16.dp)
                )
            }
            }
        }

        // 9. Caught Collapse Banner
        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.CAUGHT_COLLAPSE,
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(220))
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                RustedIronPanel(borderColor = WarningCrimson, showRivets = true) {
                    val caughtMsg = when {
                        uiState.currentDay >= uiState.maxDays -> "DAY 5 OVER..."
                        uiState.wasPulledFromHiding -> "FOUND IN HIDING — DAY ${uiState.currentDay + 1}"
                        else -> "KNOCKED UNCONSCIOUS — DAY ${uiState.currentDay + 1}"
                    }
                    Text(
                        text = caughtMsg,
                        style = MaterialTheme.typography.headlineMedium,
                        color = WarningCrimson,
                        modifier = Modifier.padding(horizontal = 26.dp, vertical = 16.dp)
                    )
                }
            }
        }

        // 10. Day 5 Balcony Throw Cutscene Letterbox & Caption
        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.DAY5_BALCONY_CUTSCENE,
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(220))
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.92f))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .align(Alignment.BottomCenter)
                        .background(Color.Black.copy(alpha = 0.92f))
                )
                RustedIronPanel(
                    borderColor = WarningCrimson.copy(alpha = 0.85f),
                    showRivets = false,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp, start = 24.dp, end = 24.dp)
                ) {
                    Text(
                        text = uiState.balconyCutsceneCaption ?: "HASEEB THROWS YOU FROM THE BALCONY!",
                        style = MaterialTheme.typography.titleMedium,
                        color = BoneParchment,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // 11. Pause / Game Over / Escaped Overlays
        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.PAUSED,
            enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220)),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(180))
        ) {
            PauseOverlay(
                uiState = uiState,
                onResume = onResume,
                onRestart = onRestart,
                onOpenSettings = onOpenSettings,
                onExitToTitle = onExitToTitle
            )
        }

        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.GAME_OVER,
            enter = fadeIn(tween(320)) + scaleIn(initialScale = 0.96f, animationSpec = tween(320)),
            exit = fadeOut(tween(200))
        ) {
            GameOverOverlay(
                uiState = uiState,
                onTryAgain = onRestart,
                onExitToTitle = onExitToTitle
            )
        }

        AnimatedVisibility(
            visible = uiState.screenState == GameScreenState.ESCAPED,
            enter = fadeIn(tween(320)) + scaleIn(initialScale = 0.96f, animationSpec = tween(320)),
            exit = fadeOut(tween(200))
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
        enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220)),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.96f, animationSpec = tween(180))
    ) {
        SettingsDialog(
            uiState = uiState,
            onDismiss = onCloseSettings,
            onTargetFpsChange = onTargetFpsChange,
            onSensitivityChange = onSensitivityChange,
            onSfxVolumeChange = onSfxVolumeChange,
            onMusicVolumeChange = onMusicVolumeChange,
            onStormWeatherChange = onStormWeatherChange,
            onVolumetricFxChange = onVolumetricFxChange,
            onDynamicBlackoutsChange = onDynamicBlackoutsChange,
            onVhsFilterChange = onVhsFilterChange
        )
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
private fun CrosshairOverlay(
    prompt: String?,
    canInteract: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(if (canInteract) 11.dp else 6.dp)
                .clip(CircleShape)
                .background(if (canInteract) AmberGlow else BoneParchment.copy(alpha = 0.74f))
                .border(1.5.dp, ManorVoid.copy(alpha = 0.80f), CircleShape)
        )
        if (prompt != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(3.dp),
                color = ManorCharcoal.copy(alpha = 0.90f),
                border = BorderStroke(
                    1.dp,
                    if (canInteract) RivetBronze else OxidizedIronBorder.copy(alpha = 0.65f)
                )
            ) {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp),
                    color = if (canInteract) AmberGlow else BoneParchment,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun TopHudBar(
    uiState: HudUiState,
    onToggleChecklist: () -> Unit,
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
            shape = RoundedCornerShape(4.dp),
            color = ManorCharcoal.copy(alpha = 0.86f),
            border = BorderStroke(1.dp, OxidizedIronBorder)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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
                if (uiState.isPowerBlackout) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(WarningCrimson.copy(alpha = 0.22f))
                            .border(1.dp, WarningCrimson.copy(alpha = 0.65f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                            .testTag("blackout_badge")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = "Power blacked out",
                            tint = WarningCrimson,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "LIGHTS OUT",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                            color = BoneParchment
                        )
                    }
                }
                if (uiState.tensionLevel > 0.22f) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = "Proximity heartbeat tension",
                        tint = WarningCrimson.copy(alpha = (0.55f + uiState.heartbeatPulse * 0.45f).coerceIn(0f, 1f)),
                        modifier = Modifier
                            .size(15.dp)
                            .scale(1.0f + uiState.heartbeatPulse * 0.26f)
                            .testTag("heartbeat_tension_icon")
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = ManorCharcoal.copy(alpha = 0.86f),
                border = BorderStroke(1.dp, OxidizedIronBorder)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = "Noise level",
                        tint = if (uiState.noiseLevel > 0.55f) WarningCrimson else AmberLantern,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(6.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(RustedSteelTrack)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(uiState.noiseLevel.coerceIn(0.06f, 1f))
                                .background(if (uiState.noiseLevel > 0.6f) WarningCrimson else AmberGlow)
                        )
                    }
                }
            }

            val anyRouteReady = uiState.frontLocks.allUnlocked || uiState.backyardLocks.allUnlocked
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = ManorCharcoal.copy(alpha = 0.88f),
                border = BorderStroke(
                    1.dp,
                    if (anyRouteReady) EscapeEmerald else RivetBronze
                ),
                modifier = Modifier
                    .clickable(onClick = onToggleChecklist)
                    .testTag("escape_checklist_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Escape locks checklist",
                        tint = if (anyRouteReady) EscapeEmerald else AmberGlow,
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

            Surface(
                shape = CircleShape,
                color = ManorCharcoal.copy(alpha = 0.88f),
                border = BorderStroke(1.2.dp, OxidizedIronBorder),
                modifier = Modifier.size(48.dp)
            ) {
                IconButton(onClick = onPause, modifier = Modifier.testTag("pause_button")) {
                    Icon(Icons.Default.Pause, contentDescription = "Pause game", tint = BoneParchment)
                }
            }
        }
    }
}

@Composable
private fun BottomRightControls(
    uiState: HudUiState,
    onInteract: () -> Unit,
    onToggleCrouch: () -> Unit,
    onToggleFlashlight: () -> Unit,
    onThrowItem: () -> Unit,
    onUseTool: () -> Unit,
    modifier: Modifier = Modifier
) {
    val held = uiState.heldItem
    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        if (held != null) {
            val statusText = when (held) {
                ItemType.PEPPER_SPRAY -> "${held.displayName} (${uiState.heldItemCharges})"
                ItemType.SHOCK_TASER -> if (uiState.taserCooldownSec > 0.05f) {
                    "${held.displayName} (${ceil(uiState.taserCooldownSec).toInt()}s)"
                } else {
                    "${held.displayName}"
                }
                else -> held.displayName
            }
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = ManorCharcoal.copy(alpha = 0.90f),
                border = BorderStroke(1.2.dp, RivetBronze)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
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
                        onClick = onThrowItem,
                        shape = CircleShape,
                        color = WaxSealCrimson,
                        border = BorderStroke(1.2.dp, RivetBronze),
                        modifier = Modifier
                            .size(48.dp)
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

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (held != null && held.isDefenseTool) {
                val ready = held != ItemType.SHOCK_TASER || uiState.taserCooldownSec <= 0.05f
                Surface(
                    shape = CircleShape,
                    color = if (ready) PatinaGreenDark else ManorCharcoal.copy(alpha = 0.84f),
                    border = BorderStroke(1.5.dp, if (ready) EscapeEmerald else OxidizedIronBorder),
                    modifier = Modifier.size(50.dp)
                ) {
                    IconButton(onClick = onUseTool, modifier = Modifier.fillMaxSize().testTag("use_tool_button")) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = "Use ${held.displayName}",
                            tint = if (ready) AmberGlow else AshGray
                        )
                    }
                }
            }

            if (uiState.darkMode) {
                Surface(
                    shape = CircleShape,
                    color = if (uiState.isFlashlightOn) ManorSurface else ManorCharcoal.copy(alpha = 0.84f),
                    border = BorderStroke(1.5.dp, if (uiState.isFlashlightOn) AmberGlow else OxidizedIronBorder),
                    modifier = Modifier.size(50.dp)
                ) {
                    IconButton(onClick = onToggleFlashlight, modifier = Modifier.testTag("flashlight_button")) {
                        Icon(
                            imageVector = if (uiState.isFlashlightOn) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                            contentDescription = "Toggle flashlight",
                            tint = if (uiState.isFlashlightOn) AmberGlow else AshGray
                        )
                    }
                }
            }

            val crouching = uiState.playerMode == PlayerMode.CROUCHING
            Surface(
                shape = CircleShape,
                color = if (crouching) WaxSealCrimson else ManorCharcoal.copy(alpha = 0.84f),
                border = BorderStroke(1.5.dp, if (crouching) RivetBronze else OxidizedIronBorder),
                modifier = Modifier.size(50.dp)
            ) {
                IconButton(onClick = onToggleCrouch, modifier = Modifier.testTag("crouch_button")) {
                    Icon(
                        imageVector = if (crouching) Icons.Default.AccessibilityNew else Icons.AutoMirrored.Filled.DirectionsRun,
                        contentDescription = if (crouching) "Stand up" else "Crouch",
                        tint = BoneParchment
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = if (uiState.canInteract) BloodRust else ManorSurface.copy(alpha = 0.88f),
                border = BorderStroke(2.dp, if (uiState.canInteract) AmberGlow else OxidizedIronBorder),
                modifier = Modifier.size(66.dp)
            ) {
                IconButton(onClick = onInteract, modifier = Modifier.fillMaxSize().testTag("interact_button")) {
                    Icon(
                        imageVector = Icons.Default.PanTool,
                        contentDescription = "Interact",
                        tint = if (uiState.canInteract) AmberGlow else BoneParchment.copy(alpha = 0.80f),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun WakeUpEyelidOverlay(
    openFraction: Float,
    day: Int,
    isPractice: Boolean
) {
    val closedAmt = (1f - openFraction.coerceIn(0f, 1f))
    val lidFraction = (closedAmt * 0.36f).coerceIn(0f, 0.36f)
    val lidAlpha = (0.35f + closedAmt * 0.57f).coerceIn(0f, 0.92f)
    Box(modifier = Modifier.fillMaxSize()) {
        if (lidFraction > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(lidFraction)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = lidAlpha),
                                Color.Black.copy(alpha = lidAlpha * 0.72f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(lidFraction)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = lidAlpha * 0.72f),
                                Color.Black.copy(alpha = lidAlpha)
                            )
                        )
                    )
            )
        }
        val captionAlpha = (closedAmt * 1.45f).coerceIn(0f, 1f)
        if (captionAlpha > 0.08f) {
            Text(
                text = if (isPractice) "PRACTICE" else "DAY $day",
                style = MaterialTheme.typography.displayMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp
                ),
                color = BoneParchment.copy(alpha = captionAlpha),
                modifier = Modifier.align(Alignment.Center)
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

@Composable
private fun VhsCamcorderOverlay(
    day: Int,
    elapsedSeconds: Int
) {
    val infinite = rememberInfiniteTransition(label = "vhs_fx")
    val recBlink by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "rec_blink"
    )
    val mins = elapsedSeconds / 60
    val secs = elapsedSeconds % 60
    val stamp = "%02d:%02d".format(mins, secs)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("vhs_camcorder_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle CRT scanlines
            val stepPx = 4.dp.toPx()
            var y = 0f
            while (y < size.height) {
                drawLine(
                    color = Color.Black.copy(alpha = 0.06f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
                y += stepPx
            }

            // Corner viewfinder brackets
            val pad = 18.dp.toPx()
            val arm = 22.dp.toPx()
            val stroke = 1.6.dp.toPx()
            val bracketColor = BoneParchment.copy(alpha = 0.42f)

            // Top-left
            drawLine(bracketColor, Offset(pad, pad), Offset(pad + arm, pad), stroke)
            drawLine(bracketColor, Offset(pad, pad), Offset(pad, pad + arm), stroke)
            // Top-right
            drawLine(bracketColor, Offset(size.width - pad, pad), Offset(size.width - pad - arm, pad), stroke)
            drawLine(bracketColor, Offset(size.width - pad, pad), Offset(size.width - pad, pad + arm), stroke)
            // Bottom-left
            drawLine(bracketColor, Offset(pad, size.height - pad), Offset(pad + arm, size.height - pad), stroke)
            drawLine(bracketColor, Offset(pad, size.height - pad), Offset(pad, size.height - pad - arm), stroke)
            // Bottom-right
            drawLine(bracketColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad - arm, size.height - pad), stroke)
            drawLine(bracketColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - arm), stroke)
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 54.dp, start = 18.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.Black.copy(alpha = 0.45f))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (recBlink > 0.45f) WarningCrimson else WarningCrimson.copy(alpha = 0.25f))
            )
            Text(
                text = "REC  CAM-0$day  $stamp  SP",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = BoneParchment.copy(alpha = 0.88f)
            )
        }
    }
}
