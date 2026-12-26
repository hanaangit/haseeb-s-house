package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import com.example.ui.theme.BarlowCondensedFontFamily
import com.example.ui.theme.RoadRageFontFamily
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val LoaderHorrorRed = Color(0xFFD80E12)
private val LoaderHorrorRedDark = Color(0xFF4F0406)
private val LoaderHorrorWhite = Color(0xFFF0F2F0)
private val LoaderHorrorMuted = Color(0xFF9EA8A6)
private val LoaderTealVoid = Color(0xFF030A0B)
private val LoaderTealDeep = Color(0xFF0A2223)
private val LoaderTealMist = Color(0xFF134040)

@Composable
fun LoadingManorScreen(
    phaseLabel: String,
    isStartup: Boolean = false,
    startupLettersCount: Int = 5,
    startupShowEnjoy: Boolean = true
) {
    val infinite = rememberInfiniteTransition(label = "manor_loader")
    val keySwingState = infinite.animateFloat(
        initialValue = -11f,
        targetValue = 11f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "key_swing"
    )
    val glowPulseState = infinite.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glow_pulse"
    )
    val cornerSpinnerRotationState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(950, easing = LinearEasing), RepeatMode.Restart),
        label = "corner_spinner_rotation"
    )
    val dustPhaseState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "loader_dust_drift"
    )
    val ahtmgWaveState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "ahtmg_wave_phase"
    )
    val ahtmgFlickerState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4300, easing = LinearEasing), RepeatMode.Restart),
        label = "ahtmg_flicker_phase"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(LoaderTealVoid)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        // Cached cold-teal haunted backdrop: zero per-frame brush allocations, zero recompositions
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val radialMistBrush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to LoaderTealMist,
                            0.42f to LoaderTealDeep.copy(alpha = 0.65f),
                            0.85f to Color.Transparent
                        ),
                        center = Offset(w * 0.50f, h * 0.24f),
                        radius = size.maxDimension * 0.72f
                    )
                    val sideVignetteBrush = Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.00f to LoaderTealVoid.copy(alpha = 0.88f),
                            0.28f to LoaderTealVoid.copy(alpha = 0.30f),
                            0.50f to Color.Transparent,
                            0.72f to LoaderTealVoid.copy(alpha = 0.30f),
                            1.00f to LoaderTealVoid.copy(alpha = 0.88f)
                        )
                    )
                    val verticalVignetteBrush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to LoaderTealVoid.copy(alpha = 0.42f),
                            0.25f to Color.Transparent,
                            0.72f to Color.Transparent,
                            1.00f to LoaderTealVoid.copy(alpha = 0.78f)
                        )
                    )
                    val moteTeal = Color(0xFFA8D4D0)
                    onDrawBehind {
                        val pulse = glowPulseState.value
                        val dust = dustPhaseState.value
                        drawRect(brush = radialMistBrush, alpha = 0.42f * pulse)
                        drawRect(brush = sideVignetteBrush)
                        drawRect(brush = verticalVignetteBrush)
                        for (i in 0..13) {
                            val seed = i * 1.73f
                            val px = ((i * 0.079f + 0.03f + sin(dust * 6.283f + seed) * 0.025f) % 1f) * w
                            val py = ((i * 0.141f + dust * (0.055f + (i % 4) * 0.015f)) % 1f) * h
                            val alpha = (0.09f + (i % 3) * 0.045f) * pulse
                            val isCrimsonSpeck = i % 5 == 0
                            drawCircle(
                                color = if (isCrimsonSpeck) LoaderHorrorRed else moteTeal,
                                alpha = if (isCrimsonSpeck) alpha * 0.72f else alpha,
                                radius = 1.4f + (i % 3) * 0.9f,
                                center = Offset(px, py)
                            )
                        }
                    }
                }
        )

        if (isStartup) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 32.dp)
                    .testTag("startup_ahtmg_splash")
            ) {
                Text(
                    text = "CREATED BY",
                    style = TextStyle(
                        fontFamily = BarlowCondensedFontFamily,
                        fontStyle = FontStyle.Normal,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        letterSpacing = 4.2.sp,
                        color = LoaderHorrorMuted.copy(alpha = 0.90f),
                        shadow = Shadow(Color.Black, Offset(0f, 1f), 8f)
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                val letters = listOf("A", "H", "T", "M", "G")
                val shockwaveProgress = remember { Animatable(0f) }
                LaunchedEffect(startupShowEnjoy) {
                    if (startupShowEnjoy) {
                        shockwaveProgress.snapTo(0f)
                        shockwaveProgress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
                    }
                }
                BoxWithConstraints(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                ) {
                    val isNarrow = maxWidth < 430.dp
                    val letterSizeSp = when {
                        maxWidth < 360.dp -> 82.sp
                        isNarrow -> 98.sp
                        maxWidth < 680.dp -> 118.sp
                        else -> 132.sp
                    }
                    val letterSpacingDp = when {
                        maxWidth < 360.dp -> 10.dp
                        isNarrow -> 14.dp
                        else -> 22.dp
                    }
                    val haloRadius = (letterSizeSp.value * 2.1f).dp
                    val visibleFactor = (startupLettersCount / 5f).coerceIn(0f, 1f)

                    // Cached pulsing blood-red aura + impact shockwave ring behind AHTMG (GPU draw only)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithCache {
                                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                                val baseHaloPx = haloRadius.toPx()
                                val auraBrush = Brush.radialGradient(
                                    colorStops = arrayOf(
                                        0.00f to LoaderHorrorRed.copy(alpha = 0.28f),
                                        0.52f to LoaderHorrorRedDark.copy(alpha = 0.18f),
                                        1.00f to Color.Transparent
                                    ),
                                    center = center,
                                    radius = baseHaloPx
                                )
                                val maxRingPx = size.maxDimension * 0.44f
                                val baseRingPx = size.maxDimension * 0.12f
                                val strokeMaxPx = 4.5.dp.toPx()
                                onDrawBehind {
                                    if (visibleFactor > 0f) {
                                        val pulse = 0.90f + 0.12f * sin(ahtmgWaveState.value)
                                        drawCircle(
                                            brush = auraBrush,
                                            radius = baseHaloPx * pulse,
                                            center = center,
                                            alpha = visibleFactor * glowPulseState.value
                                        )
                                    }
                                    val sw = shockwaveProgress.value
                                    if (sw > 0.001f && sw < 0.999f) {
                                        drawCircle(
                                            color = LoaderHorrorRed,
                                            radius = baseRingPx + sw * (maxRingPx - baseRingPx),
                                            center = center,
                                            alpha = (1f - sw) * 0.46f,
                                            style = Stroke(width = (1f - sw) * strokeMaxPx)
                                        )
                                    }
                                }
                            }
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(letterSpacingDp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        letters.forEachIndexed { index, ch ->
                            val isRevealed = index < startupLettersCount
                            val slamScale = remember { Animatable(2.05f) }
                            val slamOffsetY = remember { Animatable(-30f) }
                            val slamTilt = remember { Animatable(if (index % 2 == 0) -14f else 14f) }
                            val impactFlash = remember { Animatable(0f) }

                            LaunchedEffect(isRevealed) {
                                if (isRevealed) {
                                    slamScale.snapTo(2.05f)
                                    slamOffsetY.snapTo(-30f)
                                    slamTilt.snapTo(if (index % 2 == 0) -14f else 14f)
                                    impactFlash.snapTo(1f)
                                    launch {
                                        slamScale.animateTo(
                                            targetValue = 1.0f,
                                            animationSpec = spring(dampingRatio = 0.52f, stiffness = 420f)
                                        )
                                    }
                                    launch {
                                        slamOffsetY.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.56f, stiffness = 380f)
                                        )
                                    }
                                    launch {
                                        slamTilt.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(dampingRatio = 0.54f, stiffness = 360f)
                                        )
                                    }
                                    impactFlash.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
                                } else {
                                    slamScale.snapTo(2.05f)
                                    slamOffsetY.snapTo(-30f)
                                    slamTilt.snapTo(if (index % 2 == 0) -14f else 14f)
                                    impactFlash.snapTo(0f)
                                }
                            }

                            AnimatedVisibility(
                                visible = isRevealed,
                                enter = fadeIn(tween(75)),
                                exit = fadeOut(tween(120))
                            ) {
                                val phaseOffset = index * 1.18f
                                val letterStyle = remember(letterSizeSp) {
                                    TextStyle(
                                        fontFamily = RoadRageFontFamily,
                                        fontStyle = FontStyle.Normal,
                                        fontWeight = FontWeight.Normal,
                                        fontSize = letterSizeSp,
                                        lineHeight = letterSizeSp * 0.96f,
                                        letterSpacing = 1.5.sp,
                                        color = LoaderHorrorRed,
                                        shadow = Shadow(
                                            color = LoaderHorrorRedDark,
                                            offset = Offset(3f, 4f),
                                            blurRadius = 10f
                                        )
                                    )
                                }

                                Box(contentAlignment = Alignment.Center) {
                                    // Lightweight cached impact glow burst (GPU alpha only, zero text shadow rebuilds)
                                    Box(
                                        modifier = Modifier
                                            .size((letterSizeSp.value * 0.92f).dp)
                                            .graphicsLayer {
                                                val flash = impactFlash.value
                                                alpha = flash * 0.72f
                                                val s = 0.75f + (1f - flash) * 0.85f
                                                scaleX = s
                                                scaleY = s
                                            }
                                            .drawWithCache {
                                                val burst = Brush.radialGradient(
                                                    colors = listOf(
                                                        Color(0xFFFFB4B0),
                                                        LoaderHorrorRed.copy(alpha = 0.55f),
                                                        Color.Transparent
                                                    )
                                                )
                                                onDrawBehind {
                                                    drawCircle(burst)
                                                }
                                            }
                                    )

                                    // Static glyph texture cached once in HWUI; all motion stays strictly on GPU layer
                                    Text(
                                        text = ch,
                                        style = letterStyle,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .graphicsLayer {
                                                val wave = ahtmgWaveState.value
                                                val flicker = ahtmgFlickerState.value
                                                val pulse = glowPulseState.value
                                                val floatY = sin(wave + phaseOffset) * 9.5f
                                                val breatheScale = 1.0f + sin(wave * 1.5f + phaseOffset) * 0.055f
                                                val idleTilt = sin(wave * 0.85f + phaseOffset * 1.3f) * 3.6f
                                                val twitchRaw = sin(flicker * 5f + index * 2.1f) *
                                                    sin(flicker * 13f + index * 3.7f)
                                                val twitchX = if (twitchRaw > 0.72f) {
                                                    (twitchRaw - 0.72f) * 14f * (if (index % 2 == 0) 1f else -1f)
                                                } else 0f
                                                val flickerDim = if (twitchRaw > 0.82f) 0.58f else 1.0f

                                                scaleX = slamScale.value * breatheScale
                                                scaleY = slamScale.value * breatheScale
                                                translationX = twitchX
                                                translationY = slamOffsetY.value + floatY
                                                rotationZ = slamTilt.value + idleTilt
                                                alpha = (0.98f * pulse * flickerDim).coerceIn(0.45f, 1f)
                                            }
                                            .testTag("startup_letter_${ch.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = startupShowEnjoy,
                        enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 3 },
                        exit = fadeOut(tween(150))
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(148.dp)
                                    .height(1.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            0.00f to Color.Transparent,
                                            0.50f to LoaderHorrorRed.copy(alpha = 0.72f),
                                            1.00f to Color.Transparent
                                        )
                                    )
                            )
                            Text(
                                text = "GOOD LUCK.",
                                style = TextStyle(
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontStyle = FontStyle.Normal,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    letterSpacing = 4.5.sp,
                                    color = LoaderHorrorWhite.copy(alpha = 0.92f),
                                    shadow = Shadow(Color.Black, Offset(1f, 2f), 12f)
                                ),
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
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 32.dp, vertical = 20.dp)
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
            ) {
                // Hanging stark key silhouette swinging softly above the title
                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .width(64.dp)
                        .height(66.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(
                                Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    1.00f to LoaderHorrorMuted.copy(alpha = 0.55f)
                                )
                            )
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .size(52.dp)
                            .graphicsLayer {
                                rotationZ = keySwingState.value
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.08f)
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithCache {
                                    val keyGlow = Brush.radialGradient(
                                        colors = listOf(
                                            LoaderHorrorRed.copy(alpha = 0.28f),
                                            Color.Transparent
                                        )
                                    )
                                    onDrawBehind {
                                        drawCircle(brush = keyGlow, alpha = glowPulseState.value)
                                    }
                                }
                        )
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = "Unlocking manor",
                            tint = LoaderHorrorWhite.copy(alpha = 0.88f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "HOUSE OF",
                    style = remember {
                        TextStyle(
                            fontFamily = RoadRageFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontWeight = FontWeight.Normal,
                            fontSize = 26.sp,
                            lineHeight = 26.sp,
                            letterSpacing = 1.6.sp,
                            color = LoaderHorrorRed,
                            shadow = Shadow(
                                color = Color.Black,
                                offset = Offset(2f, 3f),
                                blurRadius = 10f
                            )
                        )
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer { alpha = 0.94f * glowPulseState.value }
                )
                Text(
                    text = "HASEEB",
                    style = remember {
                        TextStyle(
                            fontFamily = RoadRageFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontWeight = FontWeight.Normal,
                            fontSize = 64.sp,
                            lineHeight = 58.sp,
                            letterSpacing = 2.sp,
                            color = LoaderHorrorRed,
                            shadow = Shadow(
                                color = LoaderHorrorRedDark,
                                offset = Offset(2f, 4f),
                                blurRadius = 12f
                            )
                        )
                    },
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer { alpha = 0.98f * glowPulseState.value }
                )

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier
                        .width(180.dp)
                        .height(1.dp)
                        .background(
                            Brush.horizontalGradient(
                                0.00f to Color.Transparent,
                                0.50f to LoaderHorrorRed.copy(alpha = 0.72f),
                                1.00f to Color.Transparent
                            )
                        )
                )

                Spacer(modifier = Modifier.height(14.dp))

                AnimatedContent(
                    targetState = phaseLabel.uppercase(),
                    transitionSpec = {
                        (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 4 }) togetherWith
                            (fadeOut(tween(120)) + slideOutVertically(tween(120)) { -it / 4 })
                    },
                    label = "loading_phase_label"
                ) { labelText ->
                    Text(
                        text = labelText,
                        style = TextStyle(
                            fontFamily = BarlowCondensedFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            letterSpacing = 2.4.sp,
                            color = LoaderHorrorWhite.copy(alpha = 0.88f),
                            shadow = Shadow(Color.Black, Offset(0f, 1f), 10f)
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Minimal blood-red & slate rotating corner spinner (no bar or percentage)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(end = 24.dp, bottom = 22.dp)
                .size(26.dp)
                .graphicsLayer { rotationZ = cornerSpinnerRotationState.value }
                .testTag("loading_corner_spinner")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 2.2.dp.toPx()
                drawCircle(
                    color = LoaderTealMist.copy(alpha = 0.58f),
                    style = Stroke(width = strokePx)
                )
                drawArc(
                    color = LoaderHorrorRed.copy(alpha = 0.96f),
                    startAngle = -90f,
                    sweepAngle = 115f,
                    useCenter = false,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                drawArc(
                    color = LoaderHorrorWhite.copy(alpha = 0.72f),
                    startAngle = 90f,
                    sweepAngle = 60f,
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
            .background(LoaderTealVoid.copy(alpha = 0.84f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp)
    ) {
        RustedIronPanel(
            borderColor = com.example.ui.theme.HorrorTealBorderBright,
            showRivets = false,
            cornerRadius = 5.dp,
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
                        text = "SETTINGS",
                        style = TextStyle(
                            fontFamily = BarlowCondensedFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontWeight = FontWeight.Bold,
                            fontSize = 26.sp,
                            letterSpacing = 2.6.sp,
                            color = LoaderHorrorRed
                        )
                    )
                    TactileIconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close settings", tint = LoaderHorrorWhite)
                    }
                }

                ParchmentDivider()

                // Target Refresh Rate (60 / 90 FPS)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Speed, contentDescription = null, tint = LoaderHorrorRed, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "FRAME RATE",
                                style = TextStyle(
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontStyle = FontStyle.Normal,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    letterSpacing = 1.6.sp,
                                    color = LoaderHorrorWhite
                                )
                            )
                        }
                        Text(
                            text = "SCREEN MAX: ${uiState.maxDisplayHz} HZ",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.5.sp,
                                letterSpacing = 1.2.sp,
                                color = if (uiState.maxDisplayHz >= 90) com.example.ui.theme.HorrorSafeGreen else LoaderHorrorMuted
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TargetFps.entries.forEach { fps ->
                            val selected = uiState.targetFps == fps
                            val supported = uiState.maxDisplayHz >= fps.hz - 5
                            val fpsShape = RoundedCornerShape(3.dp)
                            val chipBg by animateColorAsState(
                                targetValue = if (selected) LoaderHorrorRedDark.copy(alpha = 0.72f) else LoaderTealVoid.copy(alpha = 0.65f),
                                animationSpec = ManorMotion.colorTween,
                                label = "fps_bg"
                            )
                            val chipBorder by animateColorAsState(
                                targetValue = if (selected) LoaderHorrorRed else com.example.ui.theme.HorrorTealBorder.copy(alpha = if (supported) 0.90f else 0.45f),
                                animationSpec = ManorMotion.colorTween,
                                label = "fps_border"
                            )
                            Surface(
                                shape = fpsShape,
                                color = chipBg,
                                border = BorderStroke(1.dp, chipBorder),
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
                                        style = TextStyle(
                                            fontFamily = BarlowCondensedFontFamily,
                                            fontStyle = FontStyle.Normal,
                                            fontSize = 14.sp,
                                            letterSpacing = 1.6.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) LoaderHorrorWhite else if (supported) LoaderHorrorMuted else LoaderHorrorMuted.copy(alpha = 0.45f)
                                    )
                                    if (!supported) {
                                        Text(
                                            text = "NOT NATIVE",
                                            style = TextStyle(
                                                fontFamily = BarlowCondensedFontFamily,
                                                fontStyle = FontStyle.Normal,
                                                fontSize = 9.5.sp,
                                                letterSpacing = 1.sp
                                            ),
                                            color = LoaderHorrorMuted.copy(alpha = 0.50f)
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
                        Text(
                            "LOOK SPEED",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                letterSpacing = 1.6.sp,
                                color = LoaderHorrorWhite
                            )
                        )
                        Text(
                            "${(uiState.lookSensitivity * 100).roundToInt()}%",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                letterSpacing = 1.sp,
                                color = LoaderHorrorRed
                            )
                        )
                    }
                    Slider(
                        value = uiState.lookSensitivity,
                        onValueChange = onSensitivityChange,
                        valueRange = 0.4f..2.2f,
                        colors = SliderDefaults.colors(
                            thumbColor = LoaderHorrorWhite,
                            activeTrackColor = LoaderHorrorRed,
                            inactiveTrackColor = LoaderTealMist.copy(alpha = 0.55f)
                        )
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "SOUND EFFECTS",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                letterSpacing = 1.6.sp,
                                color = LoaderHorrorWhite
                            )
                        )
                        Text(
                            "${(uiState.sfxVolume * 100).roundToInt()}%",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                letterSpacing = 1.sp,
                                color = LoaderHorrorRed
                            )
                        )
                    }
                    Slider(
                        value = uiState.sfxVolume,
                        onValueChange = onSfxVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = LoaderHorrorWhite,
                            activeTrackColor = LoaderHorrorRed,
                            inactiveTrackColor = LoaderTealMist.copy(alpha = 0.55f)
                        )
                    )
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = LoaderHorrorMuted, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "MUSIC & CHASE SOUND",
                                style = TextStyle(
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontStyle = FontStyle.Normal,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp,
                                    letterSpacing = 1.6.sp,
                                    color = LoaderHorrorWhite
                                )
                            )
                        }
                        Text(
                            "${(uiState.musicVolume * 100).roundToInt()}%",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                letterSpacing = 1.sp,
                                color = LoaderHorrorRed
                            )
                        )
                    }
                    Slider(
                        value = uiState.musicVolume,
                        onValueChange = onMusicVolumeChange,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = LoaderHorrorWhite,
                            activeTrackColor = LoaderHorrorRed,
                            inactiveTrackColor = LoaderTealMist.copy(alpha = 0.55f)
                        )
                    )
                }

                val musicRowShape = RoundedCornerShape(3.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(musicRowShape)
                        .background(LoaderTealVoid.copy(alpha = 0.65f))
                        .border(
                            1.dp,
                            if (!uiState.gameplayMusicEnabled) LoaderHorrorRed.copy(alpha = 0.65f) else com.example.ui.theme.HorrorTealBorder,
                            musicRowShape
                        )
                        .tactileSpringClickable(pressedScale = 0.98f) {
                            onGameplayMusicEnabledChange(!uiState.gameplayMusicEnabled)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (uiState.gameplayMusicEnabled) Icons.Default.MusicNote else Icons.Default.MusicOff,
                            contentDescription = if (uiState.gameplayMusicEnabled) "Game music on" else "Game music off",
                            tint = if (uiState.gameplayMusicEnabled) LoaderHorrorRed else LoaderHorrorMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "GAME MUSIC",
                                    style = TextStyle(
                                        fontFamily = BarlowCondensedFontFamily,
                                        fontStyle = FontStyle.Normal,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        letterSpacing = 1.4.sp,
                                        color = LoaderHorrorWhite
                                    )
                                )
                                Surface(
                                    shape = RoundedCornerShape(2.dp),
                                    color = LoaderHorrorRedDark.copy(alpha = 0.45f),
                                    border = BorderStroke(0.75.dp, LoaderHorrorRed.copy(alpha = 0.65f))
                                ) {
                                    Text(
                                        text = "OFF RECOMMENDED",
                                        style = TextStyle(
                                            fontFamily = BarlowCondensedFontFamily,
                                            fontStyle = FontStyle.Normal,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        ),
                                        color = LoaderHorrorWhite,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (uiState.gameplayMusicEnabled) "Music plays during the game" else "Muted during game (menu music stays on)",
                                style = TextStyle(
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontStyle = FontStyle.Normal,
                                    fontSize = 12.sp,
                                    letterSpacing = 0.6.sp
                                ),
                                color = LoaderHorrorMuted
                            )
                        }
                    }
                    Switch(
                        checked = uiState.gameplayMusicEnabled,
                        onCheckedChange = onGameplayMusicEnabledChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = LoaderHorrorWhite,
                            checkedTrackColor = LoaderHorrorRed,
                            uncheckedThumbColor = LoaderHorrorMuted,
                            uncheckedTrackColor = LoaderTealDeep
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
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .tactileSpringClickable { onSecretModClick() }
                                .testTag("secret_mod_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = "Secret key",
                                tint = LoaderHorrorMuted.copy(alpha = 0.45f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    ForgedActionButton(
                        onClick = onDismiss,
                        containerColor = LoaderHorrorRedDark.copy(alpha = 0.85f),
                        borderColor = LoaderHorrorRed,
                        contentColor = LoaderHorrorWhite,
                        cornerRadius = 3.dp,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
                        modifier = Modifier.widthIn(min = 136.dp)
                    ) {
                        Text(
                            "SAVE & CLOSE",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 1.8.sp
                            )
                        )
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
            .background(LoaderTealVoid.copy(alpha = 0.84f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp)
    ) {
        RustedIronPanel(
            borderColor = com.example.ui.theme.HorrorTealBorderBright,
            showRivets = false,
            cornerRadius = 5.dp,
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
                        text = "HOW TO ESCAPE",
                        style = TextStyle(
                            fontFamily = BarlowCondensedFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontWeight = FontWeight.Bold,
                            fontSize = 26.sp,
                            letterSpacing = 2.6.sp,
                            color = LoaderHorrorRed
                        )
                    )
                    TactileIconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close guide", tint = LoaderHorrorWhite)
                    }
                }

                ParchmentDivider()

                GuideRow(
                    Icons.Default.Key,
                    "TWO WAYS OUT",
                    "Front Door: Padlock Key, Crowbar, Basement Fuse & Pliers. Backyard Gate: Heavy Wrench & Gate Key."
                )
                GuideRow(
                    Icons.Default.DoorFront,
                    "THROW & STUN",
                    "Throw held items (Throw / F) to distract Haseeb. Use Pepper Spray or Taser (Use / Space) to stun him."
                )
                GuideRow(
                    Icons.Default.NightShelter,
                    "TRAPS & HIDING",
                    "Watch out for bear traps. Do not hide under beds or inside closets while Haseeb can see you."
                )
                GuideRow(
                    Icons.Default.FlashlightOn,
                    "CONTROLS",
                    "Touch: Left Move / Right Look. Keyboard: WASD, E Use, F Throw, Space Tool, C Crouch, T Light."
                )

                Spacer(modifier = Modifier.height(2.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    ForgedActionButton(
                        onClick = onDismiss,
                        containerColor = LoaderHorrorRedDark.copy(alpha = 0.85f),
                        borderColor = LoaderHorrorRed,
                        contentColor = LoaderHorrorWhite,
                        cornerRadius = 3.dp,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
                        modifier = Modifier.widthIn(min = 128.dp)
                    ) {
                        Text(
                            "GOT IT",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 1.8.sp
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideRow(icon: ImageVector, title: String, desc: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = LoaderHorrorRed, modifier = Modifier.padding(top = 2.dp).size(20.dp))
        Column {
            Text(
                title,
                style = TextStyle(
                    fontFamily = BarlowCondensedFontFamily,
                    fontStyle = FontStyle.Normal,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    letterSpacing = 1.4.sp,
                    color = LoaderHorrorWhite
                )
            )
            Text(
                desc,
                style = TextStyle(
                    fontFamily = BarlowCondensedFontFamily,
                    fontStyle = FontStyle.Normal,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    letterSpacing = 0.4.sp,
                    color = LoaderHorrorMuted
                )
            )
        }
    }
}
