package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.South
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberLantern
import com.example.ui.theme.AshGray
import com.example.ui.theme.BloodRust
import com.example.ui.theme.BoneParchment
import com.example.ui.theme.EscapeEmerald
import com.example.ui.theme.ManorCharcoal
import com.example.ui.theme.ManorSurface
import com.example.ui.theme.ManorVoid
import com.example.ui.theme.WarningCrimson
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun GameHudScreen(
    uiState: HudUiState,
    engine: HouseEngine,
    onRenderFrame: (Float) -> Unit,
    onMoveInput: (Float, Float) -> Unit,
    onLookDelta: (Float, Float) -> Unit,
    onInteract: () -> Unit,
    onToggleCrouch: () -> Unit,
    onToggleFlashlight: () -> Unit,
    onDropItem: () -> Unit,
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
    onMusicVolumeChange: (Float) -> Unit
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
        HouseGLSurfaceView(context, engine, onRenderFrame)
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

        // 2. Subtle red chase pulse vignette & Knockout Collapse flash
        if (uiState.isChasedByHaseeb && uiState.screenState == GameScreenState.PLAYING) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, WarningCrimson.copy(alpha = 0.11f))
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

        // 2b. Wake-Up / Spawn Eyelid Blink Overlay
        if (uiState.isWakingUp || uiState.wakeEyelidOpen < 0.99f) {
            WakeUpEyelidOverlay(
                openFraction = uiState.wakeEyelidOpen,
                day = uiState.currentDay,
                isPractice = !uiState.difficulty.haseebPresent
            )
        }

        // 3. Hiding vignette
        if (uiState.playerMode == PlayerMode.HIDING && uiState.screenState == GameScreenState.PLAYING) {
            HidingVignetteOverlay()
        }

        // 4. Multi-touch Left Move / Right Look Gesture Layer
        if (uiState.screenState == GameScreenState.PLAYING) {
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
        if (uiState.screenState == GameScreenState.PLAYING && uiState.playerMode != PlayerMode.HIDING) {
            CrosshairOverlay(
                prompt = uiState.interactPrompt,
                canInteract = uiState.canInteract,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // 6. Top HUD Bar
        if (uiState.screenState == GameScreenState.PLAYING) {
            TopHudBar(
                uiState = uiState,
                onToggleChecklist = onToggleChecklist,
                onPause = onPause,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // 7. Haseeb Chase / Alert Banner + Toast Banner
        if (uiState.screenState == GameScreenState.PLAYING) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(top = 60.dp, start = 24.dp, end = 24.dp)
            ) {
                AnimatedVisibility(
                    visible = uiState.haseebAlertBanner != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (uiState.isChasedByHaseeb) BloodRust.copy(alpha = 0.92f) else ManorCharcoal.copy(alpha = 0.88f),
                        modifier = Modifier.border(
                            1.dp,
                            if (uiState.isChasedByHaseeb) WarningCrimson else AmberLantern,
                            RoundedCornerShape(50)
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = BoneParchment,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = uiState.haseebAlertBanner.orEmpty(),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                color = BoneParchment
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = uiState.toastMessage != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ManorCharcoal.copy(alpha = 0.88f),
                        modifier = Modifier.border(1.dp, AmberLantern.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = uiState.toastMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            color = BoneParchment,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // 8. Escape Checklist Popover
        AnimatedVisibility(
            visible = uiState.showEscapeChecklist && uiState.screenState == GameScreenState.PLAYING,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 60.dp, end = 16.dp)
        ) {
            EscapeChecklistCard(uiState = uiState, onClose = onToggleChecklist)
        }

        // 9. Bottom Controls + Bear Trap Escape Bar
        if (uiState.screenState == GameScreenState.PLAYING) {
            if (uiState.isTrappedInBearTrap) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = BloodRust.copy(alpha = 0.92f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 26.dp)
                        .border(1.5.dp, WarningCrimson, RoundedCornerShape(14.dp))
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "TRAPPED IN BEAR TRAP — TAP HAND TO PRY FREE!",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                            color = BoneParchment
                        )
                        LinearProgressIndicator(
                            progress = { uiState.bearTrapEscapeProgress.coerceIn(0f, 1f) },
                            color = AmberGlow,
                            trackColor = ManorVoid,
                            modifier = Modifier
                                .width(240.dp)
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }

            if (uiState.playerMode == PlayerMode.HIDING) {
                Button(
                    onClick = onInteract,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BloodRust, contentColor = BoneParchment),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 22.dp)
                        .height(52.dp)
                        .testTag("get_out_button")
                ) {
                    Text("GET OUT", style = MaterialTheme.typography.labelLarge, letterSpacing = 1.2.sp)
                }
            } else {
                BottomRightControls(
                    uiState = uiState,
                    onInteract = onInteract,
                    onToggleCrouch = onToggleCrouch,
                    onToggleFlashlight = onToggleFlashlight,
                    onDropItem = onDropItem,
                    onThrowItem = onThrowItem,
                    onUseTool = onUseTool,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 20.dp, bottom = 16.dp)
                )
            }
        }

        // 10. Caught & Knocked Unconscious Collapse Banner
        if (uiState.screenState == GameScreenState.CAUGHT_COLLAPSE) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ManorVoid.copy(alpha = 0.78f),
                    modifier = Modifier.border(1.5.dp, WarningCrimson, RoundedCornerShape(14.dp))
                ) {
                    val caughtMsg = when {
                        uiState.currentDay >= uiState.maxDays -> "DAY 5 OVER — HASEEB GRABS YOU..."
                        uiState.wasPulledFromHiding -> "HASEEB PULLED YOU OUT & KNOCKED UNCONSCIOUS — DAY ${uiState.currentDay + 1} NEXT"
                        else -> "HASEEB KNOCKED YOU UNCONSCIOUS — DAY ${uiState.currentDay + 1} NEXT"
                    }
                    Text(
                        text = caughtMsg,
                        style = MaterialTheme.typography.headlineMedium,
                        color = WarningCrimson,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp)
                    )
                }
            }
        }

        // 10b. Day 5 Balcony Throw Cutscene Letterbox & Caption
        if (uiState.screenState == GameScreenState.DAY5_BALCONY_CUTSCENE) {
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
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ManorVoid.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp, start = 24.dp, end = 24.dp)
                        .border(1.dp, WarningCrimson.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                ) {
                    Text(
                        text = uiState.balconyCutsceneCaption ?: "HASEEB THROWS YOU FROM THE BALCONY!",
                        style = MaterialTheme.typography.titleMedium,
                        color = BoneParchment,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // 11. Pause Overlay
        if (uiState.screenState == GameScreenState.PAUSED) {
            PauseOverlay(
                uiState = uiState,
                onResume = onResume,
                onRestart = onRestart,
                onOpenSettings = onOpenSettings,
                onExitToTitle = onExitToTitle
            )
        }

        // 12. Game Over Overlay
        if (uiState.screenState == GameScreenState.GAME_OVER) {
            GameOverOverlay(
                uiState = uiState,
                onTryAgain = onRestart,
                onExitToTitle = onExitToTitle
            )
        }

        // 13. Escaped Victory Overlay
        if (uiState.screenState == GameScreenState.ESCAPED) {
            EscapedVictoryOverlay(
                uiState = uiState,
                onPlayAgain = onRestart,
                onExitToTitle = onExitToTitle
            )
        }
    }

    if (uiState.showSettingsDialog) {
        SettingsDialog(
            uiState = uiState,
            onDismiss = onCloseSettings,
            onTargetFpsChange = onTargetFpsChange,
            onSensitivityChange = onSensitivityChange,
            onSfxVolumeChange = onSfxVolumeChange,
            onMusicVolumeChange = onMusicVolumeChange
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
        if (isSprinting) {
            Surface(
                shape = RoundedCornerShape(50),
                color = BloodRust.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 26.dp, bottom = 136.dp)
            ) {
                Text(
                    text = "ADRENALINE SPRINT",
                    style = MaterialTheme.typography.labelSmall,
                    color = BoneParchment,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        if (center == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 28.dp, bottom = 22.dp)
                    .size(102.dp)
                    .border(
                        1.5.dp,
                        if (isSprinting) WarningCrimson.copy(alpha = 0.65f) else BoneParchment.copy(alpha = 0.25f),
                        CircleShape
                    )
                    .background(ManorVoid.copy(alpha = 0.25f), CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(
                            if (isSprinting) WarningCrimson.copy(alpha = 0.55f) else BoneParchment.copy(alpha = 0.30f),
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
                    .border(2.dp, if (isSprinting) WarningCrimson else AmberLantern.copy(alpha = 0.6f), CircleShape)
                    .background(ManorCharcoal.copy(alpha = 0.38f), CircleShape)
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
                .size(if (canInteract) 12.dp else 7.dp)
                .clip(CircleShape)
                .background(if (canInteract) AmberGlow else BoneParchment.copy(alpha = 0.72f))
                .border(1.5.dp, ManorVoid.copy(alpha = 0.75f), CircleShape)
        )
        if (prompt != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = ManorVoid.copy(alpha = 0.84f),
                modifier = Modifier.border(
                    1.dp,
                    if (canInteract) AmberLantern.copy(alpha = 0.65f) else AshGray.copy(alpha = 0.35f),
                    RoundedCornerShape(8.dp)
                )
            ) {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                    color = if (canInteract) AmberGlow else BoneParchment,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
            shape = RoundedCornerShape(10.dp),
            color = ManorCharcoal.copy(alpha = 0.78f),
            modifier = Modifier.border(1.dp, BoneParchment.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                if (!uiState.difficulty.haseebPresent) {
                    Text(
                        text = "PRACTICE • HASEEB AWAY",
                        style = MaterialTheme.typography.labelSmall,
                        color = EscapeEmerald,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = "DAY ${uiState.currentDay}/${uiState.maxDays} • ${uiState.difficulty.label.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarningCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(text = timeText, style = MaterialTheme.typography.labelSmall, color = BoneParchment)
                Text(
                    text = "${uiState.currentRoomName} • ${uiState.currentFloorName}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                    color = AshGray
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ManorCharcoal.copy(alpha = 0.78f),
                modifier = Modifier.border(1.dp, BoneParchment.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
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
                            .clip(RoundedCornerShape(3.dp))
                            .background(ManorSurface)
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
                shape = RoundedCornerShape(10.dp),
                color = ManorCharcoal.copy(alpha = 0.82f),
                modifier = Modifier
                    .border(
                        1.dp,
                        if (anyRouteReady) EscapeEmerald else AmberLantern.copy(alpha = 0.4f),
                        RoundedCornerShape(10.dp)
                    )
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
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "F:${uiState.frontLocks.unlockedCount}/4 • G:${uiState.backyardLocks.unlockedCount}/2",
                        style = MaterialTheme.typography.labelSmall,
                        color = BoneParchment
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = ManorCharcoal.copy(alpha = 0.82f),
                modifier = Modifier
                    .size(48.dp)
                    .border(1.dp, BoneParchment.copy(alpha = 0.16f), CircleShape)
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
    onDropItem: () -> Unit,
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
                ItemType.PEPPER_SPRAY -> "${held.displayName} (${uiState.heldItemCharges} left)"
                ItemType.SHOCK_TASER -> if (uiState.taserCooldownSec > 0.05f) {
                    "${held.displayName} (${ceil(uiState.taserCooldownSec).toInt()}s)"
                } else {
                    "${held.displayName} (Ready)"
                }
                else -> held.displayName
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ManorCharcoal.copy(alpha = 0.88f),
                modifier = Modifier.border(1.dp, AmberLantern.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                ) {
                    Icon(Icons.Default.Inventory2, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                        color = BoneParchment
                    )
                    IconButton(
                        onClick = onThrowItem,
                        modifier = Modifier.size(48.dp).testTag("throw_button")
                    ) {
                        Icon(Icons.Default.NorthEast, contentDescription = "Throw held item", tint = AmberGlow, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onDropItem,
                        modifier = Modifier.size(48.dp).testTag("drop_item_button")
                    ) {
                        Icon(Icons.Default.South, contentDescription = "Drop item", tint = WarningCrimson, modifier = Modifier.size(18.dp))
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
                    color = if (ready) EscapeEmerald.copy(alpha = 0.85f) else ManorCharcoal.copy(alpha = 0.8f),
                    modifier = Modifier
                        .size(50.dp)
                        .border(
                            1.5.dp,
                            if (ready) BoneParchment else AshGray.copy(alpha = 0.45f),
                            CircleShape
                        )
                ) {
                    IconButton(onClick = onUseTool, modifier = Modifier.fillMaxSize().testTag("use_tool_button")) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = "Use ${held.displayName}",
                            tint = if (ready) ManorVoid else AshGray
                        )
                    }
                }
            }

            if (uiState.darkMode) {
                Surface(
                    shape = CircleShape,
                    color = if (uiState.isFlashlightOn) AmberLantern.copy(alpha = 0.25f) else ManorCharcoal.copy(alpha = 0.8f),
                    modifier = Modifier
                        .size(50.dp)
                        .border(1.5.dp, if (uiState.isFlashlightOn) AmberGlow else BoneParchment.copy(alpha = 0.22f), CircleShape)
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
                color = if (crouching) BloodRust.copy(alpha = 0.72f) else ManorCharcoal.copy(alpha = 0.8f),
                modifier = Modifier
                    .size(50.dp)
                    .border(1.5.dp, if (crouching) BoneParchment else BoneParchment.copy(alpha = 0.22f), CircleShape)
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
                color = if (uiState.canInteract) AmberLantern else ManorSurface.copy(alpha = 0.84f),
                modifier = Modifier
                    .size(66.dp)
                    .border(2.dp, if (uiState.canInteract) BoneParchment else BoneParchment.copy(alpha = 0.25f), CircleShape)
            ) {
                IconButton(onClick = onInteract, modifier = Modifier.fillMaxSize().testTag("interact_button")) {
                    Icon(
                        imageVector = Icons.Default.PanTool,
                        contentDescription = "Interact",
                        tint = if (uiState.canInteract) ManorVoid else BoneParchment.copy(alpha = 0.75f),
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
    val lidFraction = ((1f - openFraction.coerceIn(0f, 1f)) * 0.52f).coerceIn(0f, 0.52f)
    Box(modifier = Modifier.fillMaxSize()) {
        if (lidFraction > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(lidFraction)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black, Color.Black.copy(alpha = 0.94f), Color.Transparent)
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
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.94f), Color.Black)
                        )
                    )
            )
        }
        val captionAlpha = ((1f - openFraction) * 1.4f).coerceIn(0f, 1f)
        if (captionAlpha > 0.08f) {
            Text(
                text = if (isPractice) "PRACTICE — EXPLORE FREELY" else "DAY $day",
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
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, ManorVoid.copy(alpha = 0.92f)),
                    radius = size.maxDimension * 0.55f
                )
            )
            drawRect(
                color = ManorVoid.copy(alpha = 0.86f),
                topLeft = Offset.Zero,
                size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.14f)
            )
            drawRect(
                color = ManorVoid.copy(alpha = 0.86f),
                topLeft = Offset(0f, size.height * 0.86f),
                size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.14f)
            )
        }
        Surface(
            shape = RoundedCornerShape(50),
            color = ManorCharcoal.copy(alpha = 0.82f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 58.dp)
                .border(1.dp, EscapeEmerald.copy(alpha = 0.6f), RoundedCornerShape(50))
        ) {
            Text(
                text = "HIDDEN — STAY QUIET",
                style = MaterialTheme.typography.labelSmall,
                color = EscapeEmerald,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun EscapeChecklistCard(
    uiState: HudUiState,
    onClose: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ManorCharcoal.copy(alpha = 0.95f),
        modifier = Modifier
            .width(282.dp)
            .border(1.dp, AmberLantern.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier
                .padding(14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("FRONT DOOR SEALS (${uiState.frontLocks.unlockedCount}/4)", style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp), color = AmberGlow)
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = AshGray, modifier = Modifier.size(18.dp))
                }
            }
            ChecklistRow("Brass Padlock (Padlock Key)", uiState.frontLocks.padlockUnlocked)
            ChecklistRow("Wooden Plank (Crowbar)", uiState.frontLocks.plankRemoved)
            ChecklistRow("Security Wire (Cutting Pliers)", uiState.frontLocks.alarmWireCut)
            ChecklistRow("Power Lock (Basement Fuse)", uiState.frontLocks.powerRestored)

            Spacer(modifier = Modifier.height(4.dp))
            Text("BACKYARD GATE (${uiState.backyardLocks.unlockedCount}/2)", style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp), color = EscapeEmerald)
            ChecklistRow("Steel Bolt Latch (Heavy Wrench)", uiState.backyardLocks.wrenchUnbolted)
            ChecklistRow("Gate Padlock (Gate Key)", uiState.backyardLocks.gateKeyUnlocked)
        }
    }
}

@Composable
private fun ChecklistRow(label: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            imageVector = if (done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (done) EscapeEmerald else AshGray,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
            color = if (done) EscapeEmerald else BoneParchment
        )
    }
}

@Composable
private fun PauseOverlay(
    uiState: HudUiState,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onOpenSettings: () -> Unit,
    onExitToTitle: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(ManorVoid.copy(alpha = 0.84f))
            .padding(20.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ManorCharcoal,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .border(1.dp, AmberLantern.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(20.dp)
            ) {
                Text("PAUSED", style = MaterialTheme.typography.displaySmall, color = BoneParchment)
                Text(
                    text = "Day ${uiState.currentDay}/${uiState.maxDays} • ${uiState.currentRoomName} • ${uiState.frontLocks.unlockedCount}/4 Seals",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AshGray
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onResume,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BloodRust),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("resume_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("RESUME", color = BoneParchment)
                    }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = AmberGlow)
                        Spacer(Modifier.width(4.dp))
                        Text("SETTINGS", color = BoneParchment)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRestart,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = AmberGlow)
                        Spacer(Modifier.width(4.dp))
                        Text("RESTART", color = BoneParchment)
                    }
                    OutlinedButton(
                        onClick = onExitToTitle,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("MAIN MENU", color = AshGray)
                    }
                }
            }
        }
    }
}

@Composable
private fun GameOverOverlay(
    uiState: HudUiState,
    onTryAgain: () -> Unit,
    onExitToTitle: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(ManorVoid.copy(alpha = 0.90f))
            .padding(20.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ManorCharcoal,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .border(1.5.dp, WarningCrimson.copy(alpha = 0.75f), RoundedCornerShape(20.dp))
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Text("GAME OVER", style = MaterialTheme.typography.displaySmall, color = WarningCrimson)
                Text(
                    text = "Haseeb caught you on Day ${uiState.maxDays} and threw you off the balcony!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AshGray,
                    textAlign = TextAlign.Center
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onTryAgain,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BloodRust),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("TRY AGAIN", color = BoneParchment, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onExitToTitle,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("MAIN MENU", color = BoneParchment)
                    }
                }
            }
        }
    }
}

@Composable
private fun EscapedVictoryOverlay(
    uiState: HudUiState,
    onPlayAgain: () -> Unit,
    onExitToTitle: () -> Unit
) {
    val mins = uiState.elapsedSeconds / 60
    val secs = uiState.elapsedSeconds % 60
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(ManorVoid.copy(alpha = 0.88f))
            .padding(20.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ManorCharcoal,
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .border(1.5.dp, EscapeEmerald.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(22.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.DoorFront, contentDescription = null, tint = EscapeEmerald, modifier = Modifier.size(34.dp))
                    Text("YOU ESCAPED!", style = MaterialTheme.typography.displaySmall, color = EscapeEmerald)
                }
                Text(
                    text = "You outsmarted Haseeb, escaped via the ${uiState.escapeRouteLabel}, and fled into the night.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AshGray,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ManorSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatBadge("TIME", "%02d:%02d".format(mins, secs))
                        StatBadge("DAY", "Day ${uiState.currentDay}")
                        StatBadge("DOORS", "${uiState.doorsOpenedCount}")
                        StatBadge("DRAWERS", "${uiState.drawersSearchedCount}")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onPlayAgain,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EscapeEmerald, contentColor = ManorVoid),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("play_again_button")
                    ) {
                        Text("PLAY AGAIN", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onExitToTitle,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("MAIN MENU", color = BoneParchment)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = AshGray)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp), color = BoneParchment)
    }
}
