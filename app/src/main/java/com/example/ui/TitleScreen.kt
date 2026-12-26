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
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.rotate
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
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberLantern
import com.example.ui.theme.AshGray
import com.example.ui.theme.BloodRust
import com.example.ui.theme.BloodRustBright
import com.example.ui.theme.BoneParchment
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.CormorantGaramondFontFamily
import com.example.ui.theme.EscapeEmerald
import com.example.ui.theme.ManorVoid
import com.example.ui.theme.MutedSlate

private val TitleCrimson = Color(0xFFB3191F)
private val TitleCrimsonDeep = Color(0xFF5A060A)
private val TitleBone = Color(0xFFEDE3D4)
private val TitleEmber = Color(0xFFC9985A)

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

    val pulse = rememberInfiniteTransition(label = "lantern_pulse")
    val glowAlpha by pulse.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow_alpha"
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
        // Live 3D Manor Hallway + Haseeb NPC standing in the center (preserved exactly as requested)
        AndroidView(
            factory = { menuGlView },
            modifier = Modifier.fillMaxSize()
        )

        // Seamless oxidized-iron veil lifted once the 3D scene has rendered Frame 1
        AnimatedVisibility(
            visible = !glBackdropReady && !isStartupLoading,
            exit = fadeOut(tween(240, easing = FastOutSlowInEasing))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF241813), Color(0xFF140E0C), ManorVoid)
                        )
                    )
            )
        }

        // Atmospheric side-edge vignette keeping center Haseeb visible while framing left/right menu
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.00f to ManorVoid.copy(alpha = 0.90f),
                            0.32f to ManorVoid.copy(alpha = 0.50f),
                            0.50f to Color.Transparent,
                            0.68f to ManorVoid.copy(alpha = 0.48f),
                            1.00f to ManorVoid.copy(alpha = 0.90f)
                        )
                    )
                )
        )

        // Interactive center tap zone over Haseeb NPC for head-twitch reaction
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(170.dp)
                .fillMaxHeight(0.82f)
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
            val leftWidth = if (isCompactWidth) maxWidth * 0.44f else (maxWidth * 0.34f).coerceIn(250.dp, 345.dp)
            val rightWidth = if (isCompactWidth) maxWidth * 0.42f else (maxWidth * 0.30f).coerceIn(220.dp, 295.dp)

            // Left Column: Monumental Horror Title + Borderless Game Menu Stack
            AnimatedVisibility(
                visible = !isStartupLoading,
                enter = fadeIn(tween(340, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 460f)) { -it / 8 },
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
                    // Subtle chapter eyebrow (no stamp/pill badge)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(1.dp)
                                .background(TitleCrimson.copy(alpha = 0.80f * glowAlpha))
                        )
                        Text(
                            text = "CHAPTER I  ·  FIVE NIGHTS",
                            style = TextStyle(
                                fontFamily = CinzelFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = if (isCompactWidth) 8.5.sp else 9.5.sp,
                                letterSpacing = 2.8.sp,
                                color = TitleEmber.copy(alpha = 0.82f),
                                shadow = Shadow(Color.Black, Offset(0f, 1f), 8f)
                            ),
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "HOUSE OF",
                        style = TextStyle(
                            fontFamily = CinzelFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = if (isCompactWidth) 12.sp else 14.sp,
                            letterSpacing = 6.sp,
                            color = AmberLantern.copy(alpha = 0.88f * glowAlpha),
                            shadow = Shadow(Color.Black, Offset(0f, 2f), 14f)
                        ),
                        maxLines = 1
                    )
                    Text(
                        text = "HASEEB",
                        style = TextStyle(
                            fontFamily = CinzelFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isCompactWidth) 38.sp else 52.sp,
                            lineHeight = if (isCompactWidth) 40.sp else 54.sp,
                            letterSpacing = if (isCompactWidth) 4.sp else 6.sp,
                            color = TitleBone,
                            shadow = Shadow(
                                color = TitleCrimsonDeep.copy(alpha = 0.88f * glowAlpha),
                                offset = Offset(0f, 3f),
                                blurRadius = 26f
                            )
                        ),
                        maxLines = 1
                    )

                    // Tapered crimson blade hairline rule (matches game-over cinematic motif)
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp, bottom = 8.dp)
                            .fillMaxWidth(0.86f)
                            .height(1.5.dp)
                            .background(
                                Brush.horizontalGradient(
                                    0.00f to TitleCrimson.copy(alpha = 0.95f * glowAlpha),
                                    0.50f to BloodRust.copy(alpha = 0.65f),
                                    1.00f to Color.Transparent
                                )
                            )
                    )

                    Text(
                        text = "Break the four front seals or unlock the iron backyard gate.",
                        style = TextStyle(
                            fontFamily = CormorantGaramondFontFamily,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Normal,
                            fontSize = if (isCompactWidth) 13.sp else 14.5.sp,
                            lineHeight = 18.sp,
                            color = BoneParchment.copy(alpha = 0.62f),
                            shadow = Shadow(Color.Black, Offset(0f, 1f), 10f)
                        )
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Pure survival-horror game menu stack
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AnimatedVisibility(
                            visible = uiState.hasSavedRun,
                            enter = fadeIn(tween(180)) + expandVertically(spring(dampingRatio = 0.80f, stiffness = 520f)),
                            exit = fadeOut(tween(130)) + shrinkVertically(tween(150))
                        ) {
                            HorrorMenuAction(
                                label = "CONTINUE",
                                subtitle = uiState.savedRunSummary?.takeIf { it.isNotBlank() },
                                accentColor = EscapeEmerald,
                                glowAlpha = glowAlpha,
                                isPrimary = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("continue_run_button"),
                                onClick = onContinueRun
                            )
                        }

                        HorrorMenuAction(
                            label = if (uiState.hasSavedRun) "NEW NIGHT" else "PLAY",
                            subtitle = null,
                            accentColor = if (uiState.hasSavedRun) TitleCrimson else BloodRustBright,
                            glowAlpha = glowAlpha,
                            isPrimary = !uiState.hasSavedRun,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("enter_house_button"),
                            onClick = onStartGame
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        HorrorMenuAction(
                            label = "HOW TO ESCAPE",
                            subtitle = null,
                            accentColor = TitleEmber,
                            glowAlpha = glowAlpha,
                            isPrimary = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("how_to_escape_button"),
                            onClick = onOpenHowToPlay
                        )

                        HorrorMenuAction(
                            label = "SETTINGS",
                            subtitle = null,
                            accentColor = TitleEmber,
                            glowAlpha = glowAlpha,
                            isPrimary = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_button"),
                            onClick = onOpenSettings
                        )

                        AnimatedVisibility(
                            visible = uiState.hasWatchedIntro,
                            enter = fadeIn(tween(180)) + expandVertically(),
                            exit = fadeOut(tween(130)) + shrinkVertically()
                        ) {
                            HorrorMenuAction(
                                label = "REPLAY INTRO",
                                subtitle = null,
                                accentColor = AshGray,
                                glowAlpha = glowAlpha,
                                isPrimary = false,
                                isSubtle = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("watch_intro_button"),
                                onClick = onWatchIntroAgain
                            )
                        }
                    }
                }
            }

            // Right Column: Diegetic Horror Difficulty & Atmosphere Rules (no app cards/switches!)
            AnimatedVisibility(
                visible = !isStartupLoading,
                enter = fadeIn(tween(360, delayMillis = 45, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(spring(dampingRatio = 0.85f, stiffness = 460f)) { it / 8 },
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
                    // DIFFICULTY header
                    Text(
                        text = "DIFFICULTY",
                        style = TextStyle(
                            fontFamily = CinzelFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 3.6.sp,
                            color = TitleEmber.copy(alpha = 0.86f),
                            shadow = Shadow(Color.Black, Offset(0f, 1f), 8f)
                        ),
                        textAlign = TextAlign.End
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 5.dp, bottom = 10.dp)
                            .fillMaxWidth(0.88f)
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    0.00f to Color.Transparent,
                                    0.50f to TitleEmber.copy(alpha = 0.45f),
                                    1.00f to TitleCrimson.copy(alpha = 0.85f)
                                )
                            )
                    )

                    // Sharp 2x2 etched game selector grid (spacious labels, guaranteed 48dp touch targets)
                    val diffRows = DifficultyLevel.entries.chunked(2)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        diffRows.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                pair.forEach { level ->
                                    HorrorDifficultyCell(
                                        level = level,
                                        selected = uiState.difficulty == level,
                                        glowAlpha = glowAlpha,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("difficulty_${level.name.lowercase()}"),
                                        onClick = { onDifficultySelected(level) }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(7.dp))

                    Text(
                        text = uiState.difficulty.subtitle,
                        style = TextStyle(
                            fontFamily = CormorantGaramondFontFamily,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Normal,
                            fontSize = if (isCompactWidth) 12.sp else 13.sp,
                            lineHeight = 16.sp,
                            color = if (!uiState.difficulty.haseebPresent) {
                                EscapeEmerald.copy(alpha = 0.88f)
                            } else {
                                BoneParchment.copy(alpha = 0.68f)
                            },
                            shadow = Shadow(Color.Black, Offset(0f, 1f), 8f)
                        ),
                        textAlign = TextAlign.End
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // ATMOSPHERE rules header
                    Text(
                        text = "ATMOSPHERE",
                        style = TextStyle(
                            fontFamily = CinzelFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 3.6.sp,
                            color = TitleEmber.copy(alpha = 0.86f),
                            shadow = Shadow(Color.Black, Offset(0f, 1f), 8f)
                        ),
                        textAlign = TextAlign.End
                    )
                    Box(
                        modifier = Modifier
                            .padding(top = 5.dp, bottom = 6.dp)
                            .fillMaxWidth(0.88f)
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    0.00f to Color.Transparent,
                                    0.50f to TitleEmber.copy(alpha = 0.45f),
                                    1.00f to TitleCrimson.copy(alpha = 0.85f)
                                )
                            )
                    )

                    // Diegetic toggle: Dark Mode
                    HorrorToggleRow(
                        title = "DARK MODE",
                        stateLabel = if (uiState.darkMode) "TORCH" else "LIT",
                        caption = "Best played with flashlight",
                        isHighlighted = uiState.darkMode,
                        highlightColor = AmberGlow,
                        badgeTag = "dark_mode_recommended_badge",
                        switchTag = "dark_mode_switch",
                        onClick = { onDarkModeChanged(!uiState.darkMode) }
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.75.dp)
                            .background(
                                Brush.horizontalGradient(
                                    0.00f to Color.Transparent,
                                    0.65f to BoneParchment.copy(alpha = 0.14f),
                                    1.00f to BoneParchment.copy(alpha = 0.24f)
                                )
                            )
                    )

                    // Diegetic toggle: In-Game Music
                    HorrorToggleRow(
                        title = "IN-GAME MUSIC",
                        stateLabel = if (uiState.gameplayMusicEnabled) "ON" else "MUTED",
                        caption = if (uiState.gameplayMusicEnabled) "Score plays inside" else "Silence recommended",
                        isHighlighted = uiState.gameplayMusicEnabled,
                        highlightColor = AmberGlow,
                        badgeTag = "music_off_recommended_badge",
                        switchTag = "gameplay_music_switch",
                        onClick = { onGameplayMusicEnabledChange(!uiState.gameplayMusicEnabled) }
                    )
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
private fun HorrorMenuAction(
    label: String,
    subtitle: String?,
    accentColor: Color,
    glowAlpha: Float,
    isPrimary: Boolean,
    isSubtle: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shiftX by animateFloatAsState(
        targetValue = if (pressed) 8f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 620f),
        label = "menu_action_shift"
    )
    val bgBrush = when {
        isPrimary -> Brush.horizontalGradient(
            0.00f to accentColor.copy(alpha = (if (pressed) 0.44f else 0.28f) * glowAlpha),
            0.55f to accentColor.copy(alpha = if (pressed) 0.16f else 0.08f),
            1.00f to Color.Transparent
        )
        pressed -> Brush.horizontalGradient(
            0.00f to accentColor.copy(alpha = 0.18f),
            0.70f to Color.Transparent,
            1.00f to Color.Transparent
        )
        else -> Brush.horizontalGradient(
            0.00f to Color.Transparent,
            1.00f to Color.Transparent
        )
    }

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .background(bgBrush, shape = RoundedCornerShape(1.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = accentColor.copy(alpha = 0.45f)),
                role = Role.Button,
                onClick = onClick
            )
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = shiftX }
        ) {
            if (isPrimary) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(if (subtitle != null) 34.dp else 26.dp)
                        .background(accentColor.copy(alpha = 0.92f * glowAlpha))
                )
                Spacer(modifier = Modifier.width(12.dp))
            } else {
                Box(
                    modifier = Modifier
                        .size(if (pressed) 6.dp else 4.dp)
                        .rotate(45f)
                        .background(
                            if (pressed) accentColor else BoneParchment.copy(alpha = if (isSubtle) 0.28f else 0.42f)
                        )
                )
                Spacer(modifier = Modifier.width(11.dp))
            }

            Column {
                Text(
                    text = label,
                    style = TextStyle(
                        fontFamily = CinzelFontFamily,
                        fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.Medium,
                        fontSize = when {
                            isPrimary -> 17.sp
                            isSubtle -> 11.5.sp
                            else -> 13.5.sp
                        },
                        letterSpacing = when {
                            isPrimary -> 4.6.sp
                            isSubtle -> 2.8.sp
                            else -> 3.4.sp
                        },
                        color = when {
                            isPrimary -> TitleBone
                            pressed -> TitleBone
                            isSubtle -> BoneParchment.copy(alpha = 0.56f)
                            else -> BoneParchment.copy(alpha = 0.80f)
                        },
                        shadow = Shadow(
                            color = if (isPrimary) accentColor.copy(alpha = 0.55f * glowAlpha) else Color.Black,
                            offset = Offset(0f, if (isPrimary) 0f else 1f),
                            blurRadius = if (isPrimary) 16f else 10f
                        )
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = TextStyle(
                            fontFamily = CormorantGaramondFontFamily,
                            fontStyle = FontStyle.Italic,
                            fontSize = 12.sp,
                            color = BoneParchment.copy(alpha = 0.68f),
                            shadow = Shadow(Color.Black, Offset(0f, 1f), 6f)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun HorrorDifficultyCell(
    level: DifficultyLevel,
    selected: Boolean,
    glowAlpha: Float,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) BloodRust.copy(alpha = 0.36f) else ManorVoid.copy(alpha = 0.34f),
        animationSpec = tween(160),
        label = "diff_cell_bg"
    )
    val lineColor by animateColorAsState(
        targetValue = if (selected) TitleCrimson.copy(alpha = 0.95f * glowAlpha) else BoneParchment.copy(alpha = 0.18f),
        animationSpec = tween(160),
        label = "diff_cell_line"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) TitleBone else AshGray.copy(alpha = 0.72f),
        animationSpec = tween(160),
        label = "diff_cell_text"
    )

    Box(
        modifier = modifier
            .height(48.dp)
            .background(bgColor, shape = RoundedCornerShape(1.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = TitleCrimson.copy(alpha = 0.45f)),
                role = Role.RadioButton,
                onClick = onClick
            )
    ) {
        Text(
            text = level.label.uppercase(),
            style = TextStyle(
                fontFamily = CinzelFontFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 10.5.sp,
                letterSpacing = 2.0.sp,
                color = textColor,
                shadow = Shadow(
                    color = if (selected) TitleCrimsonDeep else Color.Black,
                    offset = Offset(0f, 1f),
                    blurRadius = if (selected) 10f else 6f
                )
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
                .background(lineColor)
        )
    }
}

@Composable
private fun HorrorToggleRow(
    title: String,
    stateLabel: String,
    caption: String,
    isHighlighted: Boolean,
    highlightColor: Color,
    badgeTag: String,
    switchTag: String,
    onClick: () -> Unit
) {
    val pipColor by animateColorAsState(
        targetValue = if (isHighlighted) highlightColor else MutedSlate.copy(alpha = 0.55f),
        animationSpec = tween(160),
        label = "toggle_pip_color"
    )
    val stateColor by animateColorAsState(
        targetValue = if (isHighlighted) highlightColor else BoneParchment.copy(alpha = 0.48f),
        animationSpec = tween(160),
        label = "toggle_state_color"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .testTag(switchTag)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = highlightColor.copy(alpha = 0.30f)),
                role = Role.Switch,
                onClick = onClick
            )
            .padding(vertical = 6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .rotate(45f)
                    .background(pipColor)
            )
            Text(
                text = stateLabel,
                style = TextStyle(
                    fontFamily = CinzelFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 2.0.sp,
                    color = stateColor,
                    shadow = Shadow(
                        color = if (isHighlighted) highlightColor.copy(alpha = 0.40f) else Color.Black,
                        offset = Offset(0f, 0f),
                        blurRadius = if (isHighlighted) 10f else 4f
                    )
                ),
                maxLines = 1
            )
        }

        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp)
        ) {
            Text(
                text = title,
                style = TextStyle(
                    fontFamily = CinzelFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 2.0.sp,
                    color = TitleBone.copy(alpha = 0.90f),
                    shadow = Shadow(Color.Black, Offset(0f, 1f), 8f)
                ),
                maxLines = 1,
                textAlign = TextAlign.End
            )
            Text(
                text = caption,
                style = TextStyle(
                    fontFamily = CormorantGaramondFontFamily,
                    fontStyle = FontStyle.Italic,
                    fontSize = 11.5.sp,
                    color = BoneParchment.copy(alpha = 0.56f),
                    shadow = Shadow(Color.Black, Offset(0f, 1f), 6f)
                ),
                maxLines = 1,
                textAlign = TextAlign.End,
                modifier = Modifier.testTag(badgeTag)
            )
        }
    }
}
