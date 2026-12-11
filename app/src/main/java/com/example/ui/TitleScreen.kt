package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NightShelter
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.example.ui.theme.BoneParchment
import com.example.ui.theme.EscapeEmerald
import com.example.ui.theme.ManorCharcoal
import com.example.ui.theme.ManorSurface
import com.example.ui.theme.ManorVoid
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun TitleScreen(
    uiState: HudUiState,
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
    onMusicVolumeChange: (Float) -> Unit
) {
    if (uiState.showSettingsDialog) {
        BackHandler { onCloseSettings() }
    } else if (uiState.showHowToPlayDialog) {
        BackHandler { onCloseHowToPlay() }
    }

    // App Open Intro Animation
    val introAlpha = remember { Animatable(0f) }
    var showMenuControls by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        introAlpha.animateTo(1f, animationSpec = tween(750, easing = FastOutSlowInEasing))
        delay(90)
        showMenuControls = true
    }

    val pulse = rememberInfiniteTransition(label = "lantern_pulse")
    val glowAlpha by pulse.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
        label = "glow_alpha"
    )

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val menuGlView = remember(context) { MenuHaseebGLSurfaceView(context) }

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
        modifier = Modifier
            .fillMaxSize()
            .background(ManorVoid)
    ) {
        // Live Granny-style 3D Manor Hallway + Haseeb NPC standing in the center
        AndroidView(
            factory = { menuGlView },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle side-edge dark scrims keeping center Haseeb bright while side cards remain legible
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.00f to ManorVoid.copy(alpha = 0.88f),
                            0.32f to ManorVoid.copy(alpha = 0.48f),
                            0.50f to Color.Transparent,
                            0.68f to ManorVoid.copy(alpha = 0.44f),
                            1.00f to ManorVoid.copy(alpha = 0.86f)
                        )
                    )
                )
        )

        // Interactive center tap zone over Haseeb NPC for creepy head-twitch reaction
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

        // Adaptive Layout leaving center open for Haseeb on both phones and tablets
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 22.dp, vertical = 14.dp)
        ) {
            val isCompactWidth = maxWidth < 540.dp
            val leftWidth = if (isCompactWidth) maxWidth * 0.48f else (maxWidth * 0.34f).coerceIn(220.dp, 340.dp)
            val rightWidth = if (isCompactWidth) maxWidth * 0.46f else (maxWidth * 0.31f).coerceIn(210.dp, 300.dp)

            // Left Column: Crest, Title & Primary Actions
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(leftWidth)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ManorCharcoal.copy(alpha = 0.84f),
                    modifier = Modifier
                        .alpha(introAlpha.value)
                        .border(1.dp, AmberLantern.copy(alpha = 0.42f * glowAlpha), RoundedCornerShape(50))
                ) {
                    Text(
                        text = "CHAPTER 1 • SURVIVE 5 DAYS",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberGlow,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "HOUSE OF",
                    style = MaterialTheme.typography.titleMedium,
                    color = AmberLantern.copy(alpha = glowAlpha),
                    letterSpacing = 4.sp,
                    modifier = Modifier.alpha(introAlpha.value)
                )
                Text(
                    text = "HASEEB",
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = if (isCompactWidth) 34.sp else 42.sp),
                    color = BoneParchment,
                    modifier = Modifier.alpha(introAlpha.value)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Escape via the 4 Front Seals or unlock the Backyard Gate.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
                    color = AshGray,
                    modifier = Modifier.alpha(introAlpha.value)
                )

                Spacer(modifier = Modifier.height(14.dp))

                AnimatedVisibility(
                    visible = showMenuControls,
                    enter = fadeIn(tween(420)) + slideInVertically(tween(420)) { it / 3 }
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (uiState.hasSavedRun) {
                            Button(
                                onClick = onContinueRun,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EscapeEmerald,
                                    contentColor = ManorVoid
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("continue_run_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "CONTINUE RUN",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.0.sp
                                    )
                                    if (!uiState.savedRunSummary.isNullOrBlank()) {
                                        Text(
                                            text = uiState.savedRunSummary,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = ManorVoid.copy(alpha = 0.85f),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Button(
                            onClick = onStartGame,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BloodRust,
                                contentColor = BoneParchment
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("enter_house_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (uiState.hasSavedRun) "NEW RUN (ENTER HOUSE)" else "ENTER THE HOUSE",
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = if (isCompactWidth) 11.sp else 13.sp),
                                letterSpacing = 0.9.sp,
                                maxLines = 1
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onOpenHowToPlay,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("how_to_escape_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("GUIDE", style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp), color = BoneParchment, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = onOpenSettings,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_button")
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("SETTINGS", style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp), color = BoneParchment, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Right Column: Difficulty, Dark Mode & Compact Watch Intro Option
            AnimatedVisibility(
                visible = showMenuControls,
                enter = fadeIn(tween(550)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(rightWidth)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ManorCharcoal.copy(alpha = 0.86f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, BloodRust.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(9.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(
                                text = "DIFFICULTY",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberGlow,
                                letterSpacing = 1.6.sp
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                DifficultyLevel.entries.forEach { level ->
                                    val selected = uiState.difficulty == level
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) BloodRust else ManorSurface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) AmberGlow else BoneParchment.copy(alpha = 0.16f)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onDifficultySelected(level) }
                                            .testTag("difficulty_${level.name.lowercase()}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                            Text(
                                                text = level.label,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                ),
                                                color = if (selected) BoneParchment else AshGray,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ManorVoid.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = uiState.difficulty.subtitle,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 10.5.sp),
                                    color = if (!uiState.difficulty.haseebPresent) EscapeEmerald else BoneParchment,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ManorSurface.copy(alpha = 0.72f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        if (uiState.darkMode) AmberLantern.copy(alpha = 0.55f) else BoneParchment.copy(alpha = 0.12f),
                                        RoundedCornerShape(10.dp)
                                    )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.darkMode) Icons.Default.DarkMode else Icons.Default.WbSunny,
                                            contentDescription = null,
                                            tint = if (uiState.darkMode) AmberGlow else BoneParchment,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "Dark Mode (Torch)",
                                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 11.5.sp),
                                                color = BoneParchment
                                            )
                                            Text(
                                                text = if (uiState.darkMode) "Flashlight active" else "Well-lit manor",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 9.5.sp),
                                                color = AshGray
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = uiState.darkMode,
                                        onCheckedChange = onDarkModeChanged,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = ManorVoid,
                                            checkedTrackColor = AmberGlow
                                        ),
                                        modifier = Modifier.testTag("dark_mode_switch")
                                    )
                                }
                            }
                        }
                    }

                    // Small Watch Intro replay option
                    OutlinedButton(
                        onClick = onWatchIntroAgain,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AmberLantern.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = ManorCharcoal.copy(alpha = 0.78f),
                            contentColor = BoneParchment
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("watch_intro_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Movie,
                            contentDescription = "Watch story intro video",
                            tint = AmberGlow,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "WATCH INTRO",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.9.sp,
                            color = BoneParchment
                        )
                    }
                }
            }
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

    if (uiState.showHowToPlayDialog) {
        HowToEscapeDialog(onDismiss = onCloseHowToPlay)
    }
}

@Composable
fun LoadingManorScreen(
    progress: Float,
    phaseLabel: String,
    tip: String
) {
    val infinite = rememberInfiniteTransition(label = "manor_loader")
    val keySwing by infinite.animateFloat(
        initialValue = -18f,
        targetValue = 18f,
        animationSpec = infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "key_swing"
    )
    val haloScale by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "halo_scale"
    )
    val particlePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart),
        label = "particles"
    )

    val tipsCarousel = remember(tip) {
        listOf(
            tip,
            "SEARCH FURNITURE: Open sliding drawers and hinged cabinets across rooms to find hidden tools.",
            "BACKYARD SECRETS: Head through the North Hallway into the Backyard to crank the Wishing Well or open the Shed.",
            "BEAR TRAPS: Watch the floors — if snapped, tap the Hand button rapidly to pry the steel jaws apart!",
            "HIDING RULE: Never dive under a bed or inside a wardrobe while Haseeb is watching you."
        ).distinct()
    }
    var tipIndex by remember { mutableStateOf(0) }
    LaunchedEffect(tipsCarousel) {
        while (true) {
            delay(2800)
            tipIndex = (tipIndex + 1) % tipsCarousel.size
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(ManorVoid)
    ) {
        // Atmospheric drifting embers & candlelight aura
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        BloodRust.copy(alpha = 0.24f),
                        AmberLantern.copy(alpha = 0.08f),
                        ManorVoid
                    ),
                    radius = size.maxDimension * 0.65f
                )
            )
            val emberCount = 22
            for (i in 0 until emberCount) {
                val baseX = ((i * 73) % 100) / 100f
                val drift = sin((particlePhase * 2f * PI + i).toDouble()).toFloat() * 0.025f
                val yFrac = (1f - ((particlePhase + i * 0.13f) % 1f))
                val xPx = (baseX + drift) * size.width
                val yPx = yFrac * size.height
                val alpha = (sin(yFrac * PI).toFloat() * 0.55f).coerceIn(0.05f, 0.55f)
                val radius = (2.2f + (i % 4) * 1.4f)
                drawCircle(
                    color = if (i % 3 == 0) BloodRust.copy(alpha = alpha) else AmberGlow.copy(alpha = alpha),
                    radius = radius,
                    center = Offset(xPx, yPx)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 32.dp, vertical = 20.dp)
                .widthIn(max = 540.dp)
        ) {
            // Animated lantern crest
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(78.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .scale(haloScale)
                        .clip(CircleShape)
                        .background(AmberLantern.copy(alpha = 0.14f))
                        .border(1.5.dp, AmberLantern.copy(alpha = 0.50f), CircleShape)
                )
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = "Unlocking manor",
                    tint = AmberGlow,
                    modifier = Modifier
                        .size(38.dp)
                        .rotate(keySwing)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "ENTERING HASEEB'S HOUSE...",
                    style = MaterialTheme.typography.headlineMedium,
                    color = BoneParchment,
                    textAlign = TextAlign.Center
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = phaseLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = AmberLantern
                    )
                    Text(
                        text = "${(progress.coerceIn(0f, 1f) * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = BoneParchment,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = BloodRust,
                trackColor = ManorSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(RoundedCornerShape(5.dp))
            )

            // Survival Tips Carousel card (tap to cycle tip)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ManorCharcoal.copy(alpha = 0.90f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, AmberLantern.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { tipIndex = (tipIndex + 1) % tipsCarousel.size }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "SURVIVAL TIP (${tipIndex + 1}/${tipsCarousel.size})",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = AmberGlow,
                        letterSpacing = 1.4.sp
                    )
                    AnimatedContent(
                        targetState = tipsCarousel[tipIndex],
                        transitionSpec = { fadeIn(tween(320)) togetherWith fadeOut(tween(220)) },
                        label = "tip_carousel"
                    ) { currentTip ->
                        Text(
                            text = currentTip,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = BoneParchment,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsDialog(
    uiState: HudUiState,
    onDismiss: () -> Unit,
    onTargetFpsChange: (TargetFps) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onSfxVolumeChange: (Float) -> Unit,
    onMusicVolumeChange: (Float) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ManorCharcoal,
        title = {
            Text(
                text = "GAME SETTINGS",
                style = MaterialTheme.typography.headlineMedium,
                color = BoneParchment
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                // Target Refresh Rate (60 / 90 / 120 FPS)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Speed, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Frame Rate Cap", style = MaterialTheme.typography.bodyMedium, color = BoneParchment)
                        }
                        Text(
                            text = "Screen Max: ${uiState.maxDisplayHz} Hz",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.maxDisplayHz >= 90) EscapeEmerald else AshGray
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TargetFps.entries.forEach { fps ->
                            val selected = uiState.targetFps == fps
                            val supported = uiState.maxDisplayHz >= fps.hz - 5
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) BloodRust else ManorSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) AmberGlow else BoneParchment.copy(alpha = if (supported) 0.20f else 0.08f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onTargetFpsChange(fps) }
                                    .testTag("fps_${fps.hz}")
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Text(
                                        text = "${fps.hz} FPS",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) BoneParchment else if (supported) AshGray else AshGray.copy(alpha = 0.48f)
                                    )
                                    if (!supported) {
                                        Text(
                                            text = "Not Native",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                            color = AshGray.copy(alpha = 0.45f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Look Sensitivity", style = MaterialTheme.typography.bodyMedium, color = BoneParchment)
                        Text("${(uiState.lookSensitivity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = AmberGlow)
                    }
                    Slider(
                        value = uiState.lookSensitivity,
                        onValueChange = onSensitivityChange,
                        valueRange = 0.4f..2.2f,
                        colors = SliderDefaults.colors(thumbColor = AmberLantern, activeTrackColor = BloodRust)
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("SFX Volume", style = MaterialTheme.typography.bodyMedium, color = BoneParchment)
                        Text("${(uiState.sfxVolume * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = AmberGlow)
                    }
                    Slider(
                        value = uiState.sfxVolume,
                        onValueChange = onSfxVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(thumbColor = AmberLantern, activeTrackColor = BloodRust)
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = AshGray, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Music & Chase Audio", style = MaterialTheme.typography.bodyMedium, color = BoneParchment)
                        }
                        Text("${(uiState.musicVolume * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = AmberGlow)
                    }
                    Slider(
                        value = uiState.musicVolume,
                        onValueChange = onMusicVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(thumbColor = AmberLantern, activeTrackColor = BloodRust)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("DONE", color = AmberGlow, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun HowToEscapeDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ManorCharcoal,
        title = {
            Text("HOW TO ESCAPE", style = MaterialTheme.typography.headlineMedium, color = BoneParchment)
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                GuideRow(Icons.Default.Key, "Two Ways to Escape", "Route A — Front Door: Padlock Key, Crowbar, Basement Fuse & Cutting Pliers. Route B — Backyard Gate: Heavy Wrench & Gate Key.")
                GuideRow(Icons.Default.DoorFront, "Throw & Defend", "Throw held items (Throw / F) to distract Haseeb or knock over props. Use Pepper Spray or Shock Taser (Use / Space) to stun him!")
                GuideRow(Icons.Default.NightShelter, "Beware Traps & Hiding", "Bear traps snap shut and re-arm after a cooldown. Never hide while Haseeb sees you — he will walk up and pull you out!")
                GuideRow(Icons.Default.FlashlightOn, "Touch, Keyboard & Gamepad", "Touch: Left Move / Right Look. Keyboard: WASD, E Interact, F Throw, Space Use Tool, C Crouch, T Torch.")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("GOT IT", color = AmberGlow, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun GuideRow(icon: ImageVector, title: String, desc: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = AmberLantern, modifier = Modifier.size(20.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp), color = BoneParchment)
            Text(desc, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp), color = AshGray)
        }
    }
}
