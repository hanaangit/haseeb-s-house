package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.game.model.DifficultyLevel
import com.example.game.model.HudUiState
import com.example.game.model.TargetFps
import com.example.game.render.MenuHaseebGLSurfaceView
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import com.example.ui.theme.BarlowCondensedFontFamily
import com.example.ui.theme.GhastlyPanicFontFamily
import kotlin.math.sin

private val HorrorRed = Color(0xFFD80E12)
private val HorrorRedDark = Color(0xFF4F0406)
private val HorrorWhite = Color(0xFFF0F2F0)
private val HorrorMuted = Color(0xFF9EA8A6)
private val HorrorTealVoid = Color(0xFF030A0B)
private val HorrorTealMist = Color(0xFF134040)
private val HorrorEmerald = Color(0xFF5BC27A)

@Composable
fun TitleScreen(
    uiState: HudUiState,
    isStartupLoading: Boolean = false,
    onMenuGlFirstFrameRendered: () -> Unit = {},
    onStartGame: () -> Unit,
    onContinueRun: () -> Unit = {},
    onWatchIntroAgain: () -> Unit = {},
    onDifficultySelected: (DifficultyLevel) -> Unit,
    onDarkModeChanged: (Boolean) -> Unit,
    onTargetFpsChange: (TargetFps) -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onOpenHowToPlay: () -> Unit,
    onCloseHowToPlay: () -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onSfxVolumeChange: (Float) -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onGameplayMusicEnabledChange: (Boolean) -> Unit = {}
) {
    if (!isStartupLoading) {
        if (uiState.showSettingsDialog) {
            BackHandler { onCloseSettings() }
        } else if (uiState.showHowToPlayDialog) {
            BackHandler { onCloseHowToPlay() }
        }
    }

    var glBackdropReady by remember { mutableStateOf(false) }

    val ambient = rememberInfiniteTransition(label = "horror_menu_ambient")
    val glowAlphaState = ambient.animateFloat(
        initialValue = 0.80f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow_alpha"
    )
    val dustDriftState = ambient.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dust_drift"
    )

    val anyModalOpen = !isStartupLoading && (uiState.showSettingsDialog || uiState.showHowToPlayDialog)
    val menuRecedeScale by animateFloatAsState(
        targetValue = if (anyModalOpen) 0.96f else 1.0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f),
        label = "menu_recede_scale"
    )
    val menuRecedeAlpha by animateFloatAsState(
        targetValue = if (anyModalOpen) 0.72f else 1.0f,
        animationSpec = tween(165, easing = FastOutSlowInEasing),
        label = "menu_recede_alpha"
    )

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val menuGlView = remember(context) {
        MenuHaseebGLSurfaceView(context) {
            glBackdropReady = true
            onMenuGlFirstFrameRendered()
        }
    }

    DisposableEffect(lifecycleOwner, menuGlView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> menuGlView.onResume()
                Lifecycle.Event.ON_PAUSE -> menuGlView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            menuGlView.onPause()
        }
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        // Live 3D cold-teal haunted hallway + animated Haseeb centered
        AndroidView(
            factory = { menuGlView },
            modifier = Modifier.fillMaxSize()
        )

        // Seamless dark-teal veil lifted once Frame 1 renders
        AnimatedVisibility(
            visible = !glBackdropReady && !isStartupLoading,
            exit = fadeOut(tween(240, easing = FastOutSlowInEasing))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF0E2A2A), Color(0xFF071516), HorrorTealVoid)
                        )
                    )
            )
        }

        // Cached overhead cold-teal haze + drifting atmospheric dust motes (zero recompositions)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val hazeBrush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to HorrorTealMist.copy(alpha = 0.28f),
                            0.55f to Color.Transparent,
                            1.00f to HorrorTealVoid.copy(alpha = 0.65f)
                        ),
                        center = Offset(w * 0.50f, h * 0.12f),
                        radius = size.maxDimension * 0.68f
                    )
                    val sideBrush = Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.00f to HorrorTealVoid.copy(alpha = 0.90f),
                            0.30f to HorrorTealVoid.copy(alpha = 0.48f),
                            0.50f to Color.Transparent,
                            0.70f to HorrorTealVoid.copy(alpha = 0.46f),
                            1.00f to HorrorTealVoid.copy(alpha = 0.90f)
                        )
                    )
                    val moteColor = Color(0xFFA8D4D0)
                    onDrawBehind {
                        val glow = glowAlphaState.value
                        val dust = dustDriftState.value
                        drawRect(brush = hazeBrush, alpha = glow)
                        drawRect(brush = sideBrush)
                        for (i in 0..15) {
                            val seed = i * 1.73f
                            val px = ((i * 0.068f + 0.04f + sin(dust * 6.283f + seed) * 0.02f) % 1f) * w
                            val py = ((i * 0.137f + dust * (0.06f + (i % 4) * 0.015f)) % 1f) * h
                            val alpha = (0.08f + (i % 3) * 0.045f) * glow
                            drawCircle(
                                color = moteColor,
                                alpha = alpha,
                                radius = (1.2f + (i % 3) * 0.9f),
                                center = Offset(px, py)
                            )
                        }
                    }
                }
        )

        // Interactive center tap zone over Haseeb NPC for scare lunge & neck-snap reaction
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(175.dp)
                .fillMaxHeight(0.84f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { menuGlView.triggerHeadTwitch() }
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = menuRecedeScale
                    scaleY = menuRecedeScale
                    alpha = menuRecedeAlpha
                }
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 14.dp)
        ) {
            val isCompactWidth = maxWidth < 560.dp
            val leftWidth = if (isCompactWidth) maxWidth * 0.44f else (maxWidth * 0.35f).coerceIn(255.dp, 360.dp)
            val rightWidth = if (isCompactWidth) maxWidth * 0.40f else (maxWidth * 0.28f).coerceIn(210.dp, 285.dp)

            // Left Column: Blood-Red Condensed Horror Title + Stark Upright White Menu Stack
            AnimatedVisibility(
                visible = !isStartupLoading,
                enter = fadeIn(tween(300, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = 460f)) { -it / 8 },
                exit = fadeOut(tween(150)) + slideOutHorizontally(tween(150)) { -it / 10 },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(leftWidth)
                    .fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = "HOUSE OF",
                        style = TextStyle(
                            fontFamily = GhastlyPanicFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontWeight = FontWeight.Normal,
                            fontSize = if (isCompactWidth) 34.sp else 42.sp,
                            lineHeight = if (isCompactWidth) 34.sp else 42.sp,
                            letterSpacing = 1.8.sp,
                            color = HorrorRed,
                            shadow = Shadow(
                                color = Color.Black,
                                offset = Offset(2f, 3f),
                                blurRadius = 10f
                            )
                        ),
                        maxLines = 1,
                        modifier = Modifier.graphicsLayer { alpha = 0.94f * glowAlphaState.value }
                    )
                    Text(
                        text = "HASEEB",
                        style = TextStyle(
                            fontFamily = GhastlyPanicFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontWeight = FontWeight.Normal,
                            fontSize = if (isCompactWidth) 70.sp else 88.sp,
                            lineHeight = if (isCompactWidth) 66.sp else 82.sp,
                            letterSpacing = 2.4.sp,
                            color = HorrorRed,
                            shadow = Shadow(
                                color = HorrorRedDark,
                                offset = Offset(2f, 4f),
                                blurRadius = 14f
                            )
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.graphicsLayer { alpha = 0.98f * glowAlphaState.value }
                    )

                    Spacer(modifier = Modifier.height(if (isCompactWidth) 18.dp else 24.dp))

                    // Stark upright white horror menu stack with very slight corner rounding
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 2.dp)
                    ) {
                        AnimatedVisibility(
                            visible = uiState.hasSavedRun,
                            enter = fadeIn(tween(180)) + expandVertically(spring(dampingRatio = 0.80f, stiffness = 520f)),
                            exit = fadeOut(tween(130)) + shrinkVertically(tween(150))
                        ) {
                            RawHorrorMenuItem(
                                label = "CONTINUE",
                                subtitle = uiState.savedRunSummary?.takeIf { it.isNotBlank() },
                                baseColor = HorrorEmerald,
                                isPrimary = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("continue_run_button"),
                                onClick = onContinueRun
                            )
                        }

                        RawHorrorMenuItem(
                            label = if (uiState.hasSavedRun) "NEW NIGHT" else "PLAY",
                            subtitle = null,
                            baseColor = HorrorWhite,
                            isPrimary = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("enter_house_button"),
                            onClick = onStartGame
                        )

                        RawHorrorMenuItem(
                            label = "HOW TO ESCAPE",
                            subtitle = null,
                            baseColor = HorrorWhite.copy(alpha = 0.88f),
                            isPrimary = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("how_to_escape_button"),
                            onClick = onOpenHowToPlay
                        )

                        RawHorrorMenuItem(
                            label = "OPTIONS",
                            subtitle = null,
                            baseColor = HorrorWhite.copy(alpha = 0.88f),
                            isPrimary = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_button"),
                            onClick = onOpenSettings
                        )
                    }
                }
            }

            // Right Column: Upright Condensed Difficulty & Game Rules (zero italics, zero app switches)
            AnimatedVisibility(
                visible = !isStartupLoading,
                enter = fadeIn(tween(320, delayMillis = 45, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = 460f)) { it / 8 },
                exit = fadeOut(tween(150)) + slideOutHorizontally(tween(150)) { it / 10 },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(rightWidth)
                    .fillMaxHeight()
            ) {
                Column(
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "DIFFICULTY",
                        style = TextStyle(
                            fontFamily = BarlowCondensedFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            letterSpacing = 2.6.sp,
                            color = HorrorRed.copy(alpha = 0.92f),
                            shadow = Shadow(Color.Black, Offset(0f, 1f), 8f)
                        ),
                        textAlign = TextAlign.End
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    val diffRows = DifficultyLevel.entries.chunked(2)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        diffRows.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                pair.forEach { level ->
                                    RawDifficultyCell(
                                        level = level,
                                        selected = uiState.difficulty == level,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("difficulty_${level.name.lowercase()}"),
                                        onClick = { onDifficultySelected(level) }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = uiState.difficulty.subtitle.uppercase(),
                        style = TextStyle(
                            fontFamily = BarlowCondensedFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontWeight = FontWeight.Normal,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            letterSpacing = 0.8.sp,
                            color = if (!uiState.difficulty.haseebPresent) {
                                HorrorEmerald.copy(alpha = 0.90f)
                            } else {
                                HorrorMuted.copy(alpha = 0.86f)
                            },
                            shadow = Shadow(Color.Black, Offset(0f, 1f), 8f)
                        ),
                        textAlign = TextAlign.End
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    0.00f to Color.Transparent,
                                    1.00f to HorrorWhite.copy(alpha = 0.22f)
                                )
                            )
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    RawToggleRow(
                        title = "DARK MODE",
                        stateLabel = if (uiState.darkMode) "ON" else "OFF",
                        caption = "TORCH RECOMMENDED",
                        isOn = uiState.darkMode,
                        badgeTag = "dark_mode_recommended_badge",
                        switchTag = "dark_mode_switch",
                        onClick = { onDarkModeChanged(!uiState.darkMode) }
                    )

                    RawToggleRow(
                        title = "GAME MUSIC",
                        stateLabel = if (uiState.gameplayMusicEnabled) "ON" else "MUTED",
                        caption = if (uiState.gameplayMusicEnabled) "SCORE ACTIVE" else "OFF RECOMMENDED",
                        isOn = uiState.gameplayMusicEnabled,
                        badgeTag = "music_off_recommended_badge",
                        switchTag = "gameplay_music_switch",
                        onClick = { onGameplayMusicEnabledChange(!uiState.gameplayMusicEnabled) }
                    )

                    AnimatedVisibility(
                        visible = uiState.hasWatchedIntro,
                        enter = fadeIn(tween(180)) + expandVertically(),
                        exit = fadeOut(tween(130)) + shrinkVertically()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .height(1.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            0.00f to Color.Transparent,
                                            1.00f to HorrorWhite.copy(alpha = 0.22f)
                                        )
                                    )
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            RawHorrorMenuItem(
                                label = "REPLAY INTRO",
                                subtitle = null,
                                baseColor = HorrorWhite.copy(alpha = 0.80f),
                                isPrimary = false,
                                isSmall = true,
                                alignEnd = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("watch_intro_button"),
                                onClick = onWatchIntroAgain
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isStartupLoading,
            enter = fadeIn(tween(130)),
            exit = fadeOut(tween(260, easing = FastOutSlowInEasing))
        ) {
            LoadingManorScreen(
                phaseLabel = uiState.loadingPhaseLabel,
                isStartup = true,
                startupLettersCount = uiState.startupLettersCount,
                startupShowEnjoy = uiState.startupShowEnjoy
            )
        }
    }

    AnimatedVisibility(
        visible = !isStartupLoading && uiState.showSettingsDialog,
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
            onGameplayMusicEnabledChange = onGameplayMusicEnabledChange
        )
    }

    AnimatedVisibility(
        visible = !isStartupLoading && uiState.showHowToPlayDialog,
        enter = ManorMotion.scrimEnter,
        exit = ManorMotion.scrimExit
    ) {
        HowToEscapeDialog(onDismiss = onCloseHowToPlay)
    }
}

@Composable
private fun RawHorrorMenuItem(
    label: String,
    subtitle: String?,
    baseColor: Color,
    isPrimary: Boolean,
    isSmall: Boolean = false,
    alignEnd: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val itemShape = RoundedCornerShape(3.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shiftX by animateFloatAsState(
        targetValue = if (pressed) (if (alignEnd) -8f else 8f) else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 620f),
        label = "raw_menu_shift"
    )
    val textColor by animateColorAsState(
        targetValue = if (pressed) HorrorRed else baseColor,
        animationSpec = tween(90),
        label = "raw_menu_color"
    )
    val bgColor by animateColorAsState(
        targetValue = if (pressed) HorrorRedDark.copy(alpha = 0.30f) else Color.Transparent,
        animationSpec = tween(90),
        label = "raw_menu_bg"
    )

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(itemShape)
            .background(bgColor, shape = itemShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = HorrorRed.copy(alpha = 0.35f)),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Column(
            horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
            modifier = Modifier.graphicsLayer { translationX = shiftX }
        ) {
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = BarlowCondensedFontFamily,
                    fontStyle = FontStyle.Normal,
                    fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = when {
                        isPrimary -> 27.sp
                        isSmall -> 16.sp
                        else -> 22.sp
                    },
                    lineHeight = when {
                        isPrimary -> 29.sp
                        isSmall -> 18.sp
                        else -> 24.sp
                    },
                    letterSpacing = 1.8.sp,
                    color = textColor,
                    shadow = Shadow(
                        color = if (pressed) HorrorRedDark else Color.Black,
                        offset = Offset(1f, 2f),
                        blurRadius = if (pressed) 14f else 10f
                    )
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (alignEnd) TextAlign.End else TextAlign.Start
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle.uppercase(),
                    style = TextStyle(
                        fontFamily = BarlowCondensedFontFamily,
                        fontStyle = FontStyle.Normal,
                        fontWeight = FontWeight.Normal,
                        fontSize = 11.5.sp,
                        letterSpacing = 1.0.sp,
                        color = HorrorMuted,
                        shadow = Shadow(Color.Black, Offset(0f, 1f), 6f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (alignEnd) TextAlign.End else TextAlign.Start
                )
            }
        }
    }
}

@Composable
private fun RawDifficultyCell(
    level: DifficultyLevel,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val textColor by animateColorAsState(
        targetValue = if (selected) HorrorRed else HorrorWhite.copy(alpha = 0.62f),
        animationSpec = tween(140),
        label = "raw_diff_text"
    )
    val barColor by animateColorAsState(
        targetValue = if (selected) HorrorRed else HorrorWhite.copy(alpha = 0.14f),
        animationSpec = tween(140),
        label = "raw_diff_bar"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) HorrorRedDark.copy(alpha = 0.34f) else HorrorTealVoid.copy(alpha = 0.30f),
        animationSpec = tween(140),
        label = "raw_diff_bg"
    )

    val cellShape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(cellShape)
            .background(bgColor, shape = cellShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = HorrorRed.copy(alpha = 0.38f)),
                role = Role.RadioButton,
                onClick = onClick
            )
    ) {
        Text(
            text = level.label.uppercase(),
            style = TextStyle(
                fontFamily = BarlowCondensedFontFamily,
                fontStyle = FontStyle.Normal,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 14.sp,
                letterSpacing = 1.6.sp,
                color = textColor,
                shadow = Shadow(Color.Black, Offset(0f, 1f), 8f)
            ),
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 4.dp)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(if (selected) 2.dp else 1.dp)
                .background(barColor)
        )
    }
}

@Composable
private fun RawToggleRow(
    title: String,
    stateLabel: String,
    caption: String,
    isOn: Boolean,
    badgeTag: String,
    switchTag: String,
    onClick: () -> Unit
) {
    val stateColor by animateColorAsState(
        targetValue = if (isOn) HorrorRed else HorrorMuted.copy(alpha = 0.72f),
        animationSpec = tween(140),
        label = "raw_toggle_state"
    )

    val rowShape = RoundedCornerShape(3.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(rowShape)
            .testTag(switchTag)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = HorrorRed.copy(alpha = 0.28f)),
                role = Role.Switch,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Text(
            text = stateLabel,
            style = TextStyle(
                fontFamily = BarlowCondensedFontFamily,
                fontStyle = FontStyle.Normal,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                letterSpacing = 1.6.sp,
                color = stateColor,
                shadow = Shadow(Color.Black, Offset(0f, 1f), 8f)
            ),
            maxLines = 1
        )

        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp)
        ) {
            Text(
                text = title,
                style = TextStyle(
                    fontFamily = BarlowCondensedFontFamily,
                    fontStyle = FontStyle.Normal,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    letterSpacing = 1.5.sp,
                    color = HorrorWhite.copy(alpha = 0.92f),
                    shadow = Shadow(Color.Black, Offset(0f, 1f), 8f)
                ),
                maxLines = 1,
                textAlign = TextAlign.End
            )
            Text(
                text = caption,
                style = TextStyle(
                    fontFamily = BarlowCondensedFontFamily,
                    fontStyle = FontStyle.Normal,
                    fontWeight = FontWeight.Normal,
                    fontSize = 10.5.sp,
                    letterSpacing = 1.0.sp,
                    color = HorrorMuted.copy(alpha = 0.78f),
                    shadow = Shadow(Color.Black, Offset(0f, 1f), 6f)
                ),
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.testTag(badgeTag)
            )
        }
    }
}
