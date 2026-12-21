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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.theme.AgedParchment
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberLantern
import com.example.ui.theme.AshGray
import com.example.ui.theme.BoneParchment
import com.example.ui.theme.EscapeEmerald
import com.example.ui.theme.InkCharcoal
import com.example.ui.theme.InkSepia
import com.example.ui.theme.ManorCharcoal
import com.example.ui.theme.ManorSurface
import com.example.ui.theme.ManorVoid
import com.example.ui.theme.OxidizedIronBorder
import com.example.ui.theme.PatinaGreenDark
import com.example.ui.theme.RivetBronze
import com.example.ui.theme.WaxSealCrimson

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
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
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
        // Live 3D Manor Hallway + Haseeb NPC standing in the center (pre-warmed behind startup loader!)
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

        // Atmospheric side-edge vignette keeping center Haseeb visible while framing left/right panels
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
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            val isCompactWidth = maxWidth < 560.dp
            val leftWidth = if (isCompactWidth) maxWidth * 0.47f else (maxWidth * 0.34f).coerceIn(240.dp, 345.dp)
            val rightWidth = if (isCompactWidth) maxWidth * 0.46f else (maxWidth * 0.31f).coerceIn(220.dp, 310.dp)

            // Left Column: Worn Title Banner + Forged Action Plates
            AnimatedVisibility(
                visible = !isStartupLoading,
                enter = fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(spring(dampingRatio = 0.82f, stiffness = 520f)) { -it / 7 },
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
                verticalArrangement = Arrangement.Center
            ) {
                WaxSealStamp(
                    text = "CHAPTER I • FIVE NIGHTS",
                    sealColor = WaxSealCrimson,
                    borderColor = RivetBronze.copy(alpha = glowAlpha)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "HOUSE OF",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                    color = AmberLantern.copy(alpha = glowAlpha),
                    letterSpacing = 4.sp
                )
                Text(
                    text = "HASEEB",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = if (isCompactWidth) 34.sp else 44.sp,
                        lineHeight = if (isCompactWidth) 36.sp else 46.sp
                    ),
                    color = BoneParchment
                )

                HorizontalDivider(
                    modifier = Modifier
                        .padding(vertical = 6.dp)
                        .fillMaxWidth(0.75f),
                    thickness = 1.dp,
                    color = OxidizedIronBorder
                )

                Text(
                    text = "Break the four front seals or unlock the iron backyard gate.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                    color = AgedParchment.copy(alpha = 0.85f)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AnimatedVisibility(
                        visible = uiState.hasSavedRun,
                        enter = fadeIn(tween(180)) + expandVertically(spring(dampingRatio = 0.80f, stiffness = 520f)),
                        exit = fadeOut(tween(130)) + shrinkVertically(tween(150))
                    ) {
                        ForgedActionButton(
                            onClick = onContinueRun,
                            containerColor = PatinaGreenDark,
                            borderColor = EscapeEmerald,
                            contentColor = BoneParchment,
                            minHeight = 52.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("continue_run_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "CONTINUE RUN",
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                                    color = BoneParchment,
                                    maxLines = 1
                                )
                                if (!uiState.savedRunSummary.isNullOrBlank()) {
                                    Text(
                                        text = uiState.savedRunSummary,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                        color = AgedParchment.copy(alpha = 0.86f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    ForgedActionButton(
                        onClick = onStartGame,
                        containerColor = WaxSealCrimson,
                        borderColor = RivetBronze,
                        contentColor = BoneParchment,
                        minHeight = 50.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("enter_house_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (uiState.hasSavedRun) "NEW NIGHT" else "ENTER THE HOUSE",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = if (isCompactWidth) 11.5.sp else 13.sp
                            ),
                            maxLines = 1
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ForgedActionButton(
                            onClick = onOpenHowToPlay,
                            containerColor = ManorSurface,
                            borderColor = OxidizedIronBorder,
                            contentColor = BoneParchment,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("how_to_escape_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("GUIDE", style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp), maxLines = 1)
                        }

                        ForgedActionButton(
                            onClick = onOpenSettings,
                            containerColor = ManorSurface,
                            borderColor = OxidizedIronBorder,
                            contentColor = BoneParchment,
                            minHeight = 48.dp,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_button")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("SETTINGS", style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp), maxLines = 1)
                        }
                    }
                }
            }
            }

            // Right Column: Rusted Iron Ledger + Torn Parchment Difficulty Note
            AnimatedVisibility(
                visible = !isStartupLoading,
                enter = fadeIn(tween(250, delayMillis = 35, easing = FastOutSlowInEasing)) +
                    slideInHorizontally(spring(dampingRatio = 0.82f, stiffness = 500f)) { it / 7 },
                exit = fadeOut(tween(150)) + slideOutHorizontally(tween(150)) { it / 10 },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(rightWidth)
            ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                RustedIronPanel(
                    borderColor = OxidizedIronBorder,
                    showRivets = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Text(
                            text = "DIFFICULTY",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AmberGlow,
                            letterSpacing = 1.6.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            DifficultyLevel.entries.forEach { level ->
                                val selected = uiState.difficulty == level
                                val diffShape = RoundedCornerShape(10.dp)
                                val chipBg by animateColorAsState(
                                    targetValue = if (selected) WaxSealCrimson else ManorVoid.copy(alpha = 0.72f),
                                    animationSpec = ManorMotion.colorTween,
                                    label = "diff_bg"
                                )
                                val chipBorder by animateColorAsState(
                                    targetValue = if (selected) RivetBronze else OxidizedIronBorder.copy(alpha = 0.65f),
                                    animationSpec = ManorMotion.colorTween,
                                    label = "diff_border"
                                )
                                val chipText by animateColorAsState(
                                    targetValue = if (selected) BoneParchment else AshGray,
                                    animationSpec = ManorMotion.colorTween,
                                    label = "diff_text"
                                )
                                Surface(
                                    shape = diffShape,
                                    color = chipBg,
                                    border = BorderStroke(1.dp, chipBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(diffShape)
                                        .tactileSpringClickable { onDifficultySelected(level) }
                                        .testTag("difficulty_${level.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        Text(
                                            text = level.label.uppercase(),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.5.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = chipText,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // Torn parchment slip explaining selected difficulty
                        WornParchmentPanel(
                            showCornerTacks = false,
                            cornerRadius = 10.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.difficulty.subtitle,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
                                color = if (!uiState.difficulty.haseebPresent) Color(0xFF1F4D2D) else InkCharcoal,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }

                        // Iron Lantern Mode toggle
                        val darkRowShape = RoundedCornerShape(12.dp)
                        val darkRowBorder by animateColorAsState(
                            targetValue = if (uiState.darkMode) RivetBronze else OxidizedIronBorder.copy(alpha = 0.55f),
                            animationSpec = ManorMotion.colorTween,
                            label = "dark_row_border"
                        )
                        val darkIconTint by animateColorAsState(
                            targetValue = if (uiState.darkMode) AmberGlow else AgedParchment,
                            animationSpec = ManorMotion.colorTween,
                            label = "dark_icon_tint"
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(darkRowShape)
                                .background(ManorVoid.copy(alpha = 0.56f))
                                .border(1.dp, darkRowBorder, darkRowShape)
                                .tactileSpringClickable(pressedScale = 0.97f) { onDarkModeChanged(!uiState.darkMode) }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (uiState.darkMode) Icons.Default.DarkMode else Icons.Default.WbSunny,
                                    contentDescription = null,
                                    tint = darkIconTint,
                                    modifier = Modifier.size(17.dp)
                                )
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = "Dark Mode (Torch)",
                                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 12.5.sp),
                                            color = BoneParchment
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = AmberGlow.copy(alpha = 0.16f),
                                            border = BorderStroke(0.75.dp, AmberGlow.copy(alpha = 0.65f)),
                                            modifier = Modifier.testTag("dark_mode_recommended_badge")
                                        ) {
                                            Text(
                                                text = "RECOMMENDED",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = AmberGlow,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (uiState.darkMode) "Flashlight beam active" else "Dim manor sconces",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.5.sp),
                                        color = AshGray
                                    )
                                }
                            }
                            Switch(
                                checked = uiState.darkMode,
                                onCheckedChange = onDarkModeChanged,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = InkCharcoal,
                                    checkedTrackColor = AmberGlow,
                                    uncheckedThumbColor = AshGray,
                                    uncheckedTrackColor = ManorCharcoal
                                ),
                                modifier = Modifier.testTag("dark_mode_switch")
                            )
                        }

                        // In-Game Background Music toggle (default OFF recommended; lobby music unaffected)
                        val musicRowShape = RoundedCornerShape(12.dp)
                        val musicRowBorder by animateColorAsState(
                            targetValue = if (!uiState.gameplayMusicEnabled) RivetBronze else OxidizedIronBorder.copy(alpha = 0.55f),
                            animationSpec = ManorMotion.colorTween,
                            label = "music_row_border"
                        )
                        val musicIconTint by animateColorAsState(
                            targetValue = if (uiState.gameplayMusicEnabled) AmberGlow else AgedParchment,
                            animationSpec = ManorMotion.colorTween,
                            label = "music_icon_tint"
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(musicRowShape)
                                .background(ManorVoid.copy(alpha = 0.56f))
                                .border(1.dp, musicRowBorder, musicRowShape)
                                .tactileSpringClickable(pressedScale = 0.97f) {
                                    onGameplayMusicEnabledChange(!uiState.gameplayMusicEnabled)
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = if (uiState.gameplayMusicEnabled) Icons.Default.MusicNote else Icons.Default.MusicOff,
                                    contentDescription = if (uiState.gameplayMusicEnabled) "In-game music enabled" else "In-game music muted",
                                    tint = musicIconTint,
                                    modifier = Modifier.size(17.dp)
                                )
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = "In-Game Music",
                                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 12.5.sp),
                                            color = BoneParchment
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = AmberGlow.copy(alpha = 0.16f),
                                            border = BorderStroke(0.75.dp, AmberGlow.copy(alpha = 0.65f)),
                                            modifier = Modifier.testTag("music_off_recommended_badge")
                                        ) {
                                            Text(
                                                text = "OFF REC.",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 8.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = AmberGlow,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (uiState.gameplayMusicEnabled) "Plays during gameplay" else "Muted in-game (lobby stays on)",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.5.sp),
                                        color = AshGray
                                    )
                                }
                            }
                            Switch(
                                checked = uiState.gameplayMusicEnabled,
                                onCheckedChange = onGameplayMusicEnabledChange,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = InkCharcoal,
                                    checkedTrackColor = AmberGlow,
                                    uncheckedThumbColor = AshGray,
                                    uncheckedTrackColor = ManorCharcoal
                                ),
                                modifier = Modifier.testTag("gameplay_music_switch")
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = uiState.hasWatchedIntro,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = ManorMotion.modalPanelScaleSpec),
                    exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.94f, animationSpec = tween(130))
                ) {
                    ForgedActionButton(
                        onClick = onWatchIntroAgain,
                        containerColor = ManorCharcoal.copy(alpha = 0.90f),
                        borderColor = OxidizedIronBorder,
                        contentColor = BoneParchment,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("watch_intro_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = "Watch story intro video",
                            tint = AmberGlow,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "REPLAY INTRO",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                            letterSpacing = 1.0.sp
                        )
                    }
                }
            }
            }
        }

        AnimatedVisibility(
            visible = isStartupLoading,
            enter = fadeIn(tween(130)),
            exit = fadeOut(tween(260, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 1.05f, animationSpec = tween(260, easing = FastOutSlowInEasing))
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
