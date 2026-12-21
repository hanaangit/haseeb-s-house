package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.NightShelter
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.model.HudUiState
import com.example.game.model.TargetFps
import com.example.ui.theme.AgedParchment
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberLantern
import com.example.ui.theme.AshGray
import com.example.ui.theme.BloodRust
import com.example.ui.theme.BoneParchment
import com.example.ui.theme.EscapeEmerald
import com.example.ui.theme.InkCharcoal
import com.example.ui.theme.InkSepia
import com.example.ui.theme.ManorCharcoal
import com.example.ui.theme.ManorSurface
import com.example.ui.theme.ManorVoid
import com.example.ui.theme.OxidizedIronBorder
import com.example.ui.theme.ParchmentBurnEdge
import com.example.ui.theme.RivetBronze
import com.example.ui.theme.WaxSealCrimson
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun LoadingManorScreen(
    phaseLabel: String,
    isStartup: Boolean = false,
    startupLettersCount: Int = 5,
    startupShowEnjoy: Boolean = true
) {
    val infinite = rememberInfiniteTransition(label = "manor_loader")
    val keySwing by infinite.animateFloat(
        initialValue = -16f,
        targetValue = 16f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "key_swing"
    )
    val haloScale by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "halo_scale"
    )
    val crestRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Restart),
        label = "crest_rotation"
    )
    val cornerSpinnerRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1050, easing = LinearEasing), RepeatMode.Restart),
        label = "corner_spinner_rotation"
    )
    val particlePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Restart),
        label = "particles"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(ManorVoid)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        // Rusted iron radial forge backdrop with drifting candlelit embers & manor ring
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF2B1813),
                        Color(0xFF160E0C),
                        ManorVoid
                    ),
                    radius = size.maxDimension * 0.68f
                )
            )
            drawCircle(
                color = RivetBronze.copy(alpha = 0.12f),
                radius = size.minDimension * 0.36f,
                style = Stroke(width = 1.3.dp.toPx())
            )
            drawCircle(
                color = WaxSealCrimson.copy(alpha = 0.14f),
                radius = size.minDimension * 0.44f,
                style = Stroke(width = 1.dp.toPx())
            )
            val emberCount = 26
            for (i in 0 until emberCount) {
                val baseX = ((i * 73) % 100) / 100f
                val drift = sin((particlePhase * 2f * PI + i).toDouble()).toFloat() * 0.024f
                val yFrac = 1f - ((particlePhase + i * 0.13f) % 1f)
                val xPx = (baseX + drift) * size.width
                val yPx = yFrac * size.height
                val alpha = (sin(yFrac * PI).toFloat() * 0.50f).coerceIn(0.04f, 0.50f)
                val radius = 1.6f + (i % 4) * 1.2f
                drawCircle(
                    color = if (i % 3 == 0) BloodRust.copy(alpha = alpha) else AmberGlow.copy(alpha = alpha),
                    radius = radius,
                    center = Offset(xPx, yPx)
                )
            }
        }

        if (isStartup) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
                    .testTag("startup_ahtmg_splash")
            ) {
                Text(
                    text = "created by",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 3.sp
                    ),
                    color = AgedParchment.copy(alpha = 0.88f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                val letters = listOf("A", "H", "T", "M", "G")
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        letters.forEachIndexed { index, ch ->
                            AnimatedVisibility(
                                visible = index < startupLettersCount,
                                enter = fadeIn(tween(95)) + scaleIn(
                                    initialScale = 0.72f,
                                    animationSpec = tween(120, easing = FastOutSlowInEasing)
                                ),
                                exit = fadeOut(tween(120))
                            ) {
                                Text(
                                    text = ch,
                                    style = MaterialTheme.typography.displayLarge.copy(
                                        fontSize = 52.sp,
                                        lineHeight = 56.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = BoneParchment,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.testTag("startup_letter_${ch.lowercase()}")
                                )
                            }
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = startupShowEnjoy,
                        enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 3 },
                        exit = fadeOut(tween(150))
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.width(116.dp),
                                thickness = 1.dp,
                                color = RivetBronze.copy(alpha = 0.65f)
                            )
                            Text(
                                text = "good luck.",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 21.sp,
                                    letterSpacing = 3.sp
                                ),
                                color = AmberGlow,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("startup_enjoy_text")
                            )
                        }
                    }
                }
            }
        } else {
            RustedIronPanel(
                borderColor = OxidizedIronBorder,
                showRivets = true,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 28.dp, vertical = 18.dp)
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 24.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(76.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .rotate(crestRotation)
                                .border(1.2.dp, RivetBronze.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        )
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .scale(haloScale)
                                .clip(CircleShape)
                                .background(WaxSealCrimson.copy(alpha = 0.28f))
                                .border(1.5.dp, AmberLantern.copy(alpha = 0.65f), CircleShape)
                        )
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = "Unlocking manor",
                            tint = AmberGlow,
                            modifier = Modifier
                                .size(34.dp)
                                .rotate(keySwing)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "HOUSE OF HASEEB",
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 27.sp),
                            color = BoneParchment,
                            textAlign = TextAlign.Center
                        )
                        AnimatedContent(
                            targetState = phaseLabel,
                            transitionSpec = {
                                (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 4 }) togetherWith
                                    (fadeOut(tween(120)) + slideOutVertically(tween(120)) { -it / 4 })
                            },
                            label = "loading_phase_label"
                        ) { labelText ->
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = AgedParchment,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // Small rotating loading icon in the bottom-right corner (no bar or percentage)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(end = 22.dp, bottom = 20.dp)
                .size(28.dp)
                .rotate(cornerSpinnerRotation)
                .testTag("loading_corner_spinner")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 2.4.dp.toPx()
                drawCircle(
                    color = OxidizedIronBorder.copy(alpha = 0.42f),
                    style = Stroke(width = strokePx)
                )
                drawArc(
                    color = AmberGlow,
                    startAngle = -90f,
                    sweepAngle = 115f,
                    useCenter = false,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                drawArc(
                    color = WaxSealCrimson.copy(alpha = 0.90f),
                    startAngle = 90f,
                    sweepAngle = 70f,
                    useCenter = false,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
    }
}

@Composable
fun AnimatedVisibilityScope.SettingsDialog(
    uiState: HudUiState,
    onDismiss: () -> Unit,
    onTargetFpsChange: (TargetFps) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onSfxVolumeChange: (Float) -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onGameplayMusicEnabledChange: (Boolean) -> Unit = {},
    showSecretModButton: Boolean = false,
    onSecretModClick: () -> Unit = {}
) {
    BackHandler { onDismiss() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(ManorVoid.copy(alpha = 0.80f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp)
    ) {
        RustedIronPanel(
            borderColor = RivetBronze,
            showRivets = true,
            modifier = Modifier
                .animateEnterExit(
                    enter = ManorMotion.dialogCardEnter,
                    exit = ManorMotion.dialogCardExit
                )
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "GAME SETTINGS",
                        style = MaterialTheme.typography.headlineMedium,
                        color = BoneParchment
                    )
                    TactileIconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close settings", tint = AmberGlow)
                    }
                }

                // Target Refresh Rate (60 / 90 FPS)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Speed, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Frame Rate Cap", style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp), color = BoneParchment)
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
                            val fpsShape = RoundedCornerShape(10.dp)
                            val chipBg by animateColorAsState(
                                targetValue = if (selected) WaxSealCrimson else ManorVoid.copy(alpha = 0.72f),
                                animationSpec = ManorMotion.colorTween,
                                label = "fps_bg"
                            )
                            val chipBorder by animateColorAsState(
                                targetValue = if (selected) RivetBronze else OxidizedIronBorder.copy(alpha = if (supported) 0.75f else 0.35f),
                                animationSpec = ManorMotion.colorTween,
                                label = "fps_border"
                            )
                            Surface(
                                shape = fpsShape,
                                color = chipBg,
                                border = BorderStroke(1.2.dp, chipBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(fpsShape)
                                    .tactileSpringClickable { onTargetFpsChange(fps) }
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
                                        color = if (selected) BoneParchment else if (supported) AshGray else AshGray.copy(alpha = 0.45f)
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
                        Text("Look Sensitivity", style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp), color = BoneParchment)
                        Text("${(uiState.lookSensitivity * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = AmberGlow)
                    }
                    Slider(
                        value = uiState.lookSensitivity,
                        onValueChange = onSensitivityChange,
                        valueRange = 0.4f..2.2f,
                        colors = SliderDefaults.colors(
                            thumbColor = AmberGlow,
                            activeTrackColor = WaxSealCrimson,
                            inactiveTrackColor = ManorSurface
                        )
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("SFX Volume", style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp), color = BoneParchment)
                        Text("${(uiState.sfxVolume * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = AmberGlow)
                    }
                    Slider(
                        value = uiState.sfxVolume,
                        onValueChange = onSfxVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = AmberGlow,
                            activeTrackColor = WaxSealCrimson,
                            inactiveTrackColor = ManorSurface
                        )
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = AgedParchment, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Music & Chase Audio", style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp), color = BoneParchment)
                        }
                        Text("${(uiState.musicVolume * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = AmberGlow)
                    }
                    Slider(
                        value = uiState.musicVolume,
                        onValueChange = onMusicVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = AmberGlow,
                            activeTrackColor = WaxSealCrimson,
                            inactiveTrackColor = ManorSurface
                        )
                    )
                }

                val musicRowShape = RoundedCornerShape(12.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(musicRowShape)
                        .background(ManorVoid.copy(alpha = 0.56f))
                        .border(
                            1.dp,
                            if (!uiState.gameplayMusicEnabled) RivetBronze else OxidizedIronBorder.copy(alpha = 0.55f),
                            musicRowShape
                        )
                        .tactileSpringClickable(pressedScale = 0.98f) {
                            onGameplayMusicEnabledChange(!uiState.gameplayMusicEnabled)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (uiState.gameplayMusicEnabled) Icons.Default.MusicNote else Icons.Default.MusicOff,
                            contentDescription = if (uiState.gameplayMusicEnabled) "In-game music enabled" else "In-game music muted",
                            tint = if (uiState.gameplayMusicEnabled) AmberGlow else AgedParchment,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "In-Game Music",
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp),
                                    color = BoneParchment
                                )
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = AmberGlow.copy(alpha = 0.16f),
                                    border = BorderStroke(0.75.dp, AmberGlow.copy(alpha = 0.65f))
                                ) {
                                    Text(
                                        text = "OFF RECOMMENDED",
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
                                text = if (uiState.gameplayMusicEnabled) "Background music plays in-game" else "Gameplay muted (lobby music stays on)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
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
                        modifier = Modifier.testTag("settings_gameplay_music_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (showSecretModButton) Arrangement.SpaceBetween else Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showSecretModButton) {
                        val secretShape = RoundedCornerShape(10.dp)
                        Surface(
                            shape = secretShape,
                            color = ManorVoid.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, OxidizedIronBorder.copy(alpha = 0.30f)),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(secretShape)
                                .tactileSpringClickable { onSecretModClick() }
                                .testTag("secret_mod_menu_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = "Manor archive secret seal",
                                    tint = AgedParchment.copy(alpha = 0.50f),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "MANOR ARCHIVE • v1.0",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = AgedParchment.copy(alpha = 0.52f)
                                )
                            }
                        }
                    }

                    ForgedActionButton(
                        onClick = onDismiss,
                        containerColor = WaxSealCrimson,
                        borderColor = RivetBronze,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
                        modifier = Modifier.widthIn(min = 130.dp)
                    ) {
                        Text("SAVE & CLOSE", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun AnimatedVisibilityScope.HowToEscapeDialog(onDismiss: () -> Unit) {
    BackHandler { onDismiss() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(ManorVoid.copy(alpha = 0.80f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp)
    ) {
        WornParchmentPanel(
            showCornerTacks = true,
            modifier = Modifier
                .animateEnterExit(
                    enter = ManorMotion.dialogCardEnter,
                    exit = ManorMotion.dialogCardExit
                )
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SURVIVOR'S LEDGER",
                        style = MaterialTheme.typography.headlineMedium,
                        color = InkCharcoal
                    )
                    TactileIconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close guide", tint = WaxSealCrimson)
                    }
                }

                ParchmentDivider()

                GuideRow(
                    Icons.Default.Key,
                    "Two Escape Routes",
                    "Front Door: Front Door Padlock Key, Crowbar, Basement Fuse & Cutting Pliers. Backyard Gate: Heavy Wrench & Backyard Gate Key."
                )
                GuideRow(
                    Icons.Default.DoorFront,
                    "Throw & Defend",
                    "Throw held items (Throw / F) to draw Haseeb elsewhere. Use Pepper Spray or Shock Taser (Use / Space) to stun him."
                )
                GuideRow(
                    Icons.Default.NightShelter,
                    "Traps & Hiding",
                    "Bear traps snap shut on contact. Do not slip under beds or inside wardrobes while Haseeb has line of sight."
                )
                GuideRow(
                    Icons.Default.FlashlightOn,
                    "Controls",
                    "Touch: Left Move / Right Look. Keyboard: WASD, E Interact, F Throw, Space Use Tool, C Crouch, T Torch."
                )

                Spacer(modifier = Modifier.height(2.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    ForgedActionButton(
                        onClick = onDismiss,
                        containerColor = WaxSealCrimson,
                        borderColor = ParchmentBurnEdge,
                        contentColor = BoneParchment,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
                        modifier = Modifier.widthIn(min = 128.dp)
                    ) {
                        Text("UNDERSTOOD", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideRow(icon: ImageVector, title: String, desc: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = WaxSealCrimson, modifier = Modifier.padding(top = 2.dp).size(20.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.5.sp), color = InkCharcoal)
            Text(desc, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp), color = InkSepia)
        }
    }
}
