package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.model.HudUiState
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.AgedParchment
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AshGray
import com.example.ui.theme.BoneParchment
import com.example.ui.theme.EscapeEmerald
import com.example.ui.theme.InkCharcoal
import com.example.ui.theme.InkSepia
import com.example.ui.theme.ManorCharcoal
import com.example.ui.theme.ManorSurface
import com.example.ui.theme.ManorVoid
import com.example.ui.theme.OxidizedIronBorder
import com.example.ui.theme.ParchmentBurnEdge
import com.example.ui.theme.PatinaGreenDark
import com.example.ui.theme.RivetBronze
import com.example.ui.theme.WarningCrimson
import com.example.ui.theme.WaxSealCrimson

@Composable
fun EscapeChecklistCard(
    uiState: HudUiState,
    onClose: () -> Unit
) {
    WornParchmentPanel(
        showCornerTacks = true,
        modifier = Modifier.width(296.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "FRONT DOOR SEALS (${uiState.frontLocks.unlockedCount}/4)",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp),
                    color = InkCharcoal
                )
                TactileIconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = WaxSealCrimson, modifier = Modifier.size(18.dp))
                }
            }
            ParchmentDivider()
            ChecklistRow("Brass Padlock (Front Door Padlock Key)", uiState.frontLocks.padlockUnlocked)
            ChecklistRow("Wooden Plank (Crowbar)", uiState.frontLocks.plankRemoved)
            ChecklistRow("Security Wire (Cutting Pliers)", uiState.frontLocks.alarmWireCut)
            ChecklistRow("Power Lock (Basement Fuse)", uiState.frontLocks.powerRestored)

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "BACKYARD GATE (${uiState.backyardLocks.unlockedCount}/2)",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp),
                color = Color(0xFF1F5432)
            )
            ParchmentDivider()
            ChecklistRow("Steel Bolt Latch (Heavy Wrench)", uiState.backyardLocks.wrenchUnbolted)
            ChecklistRow("Gate Padlock (Backyard Gate Key)", uiState.backyardLocks.gateKeyUnlocked)
        }
    }
}

@Composable
private fun ChecklistRow(label: String, done: Boolean) {
    val iconTint by animateColorAsState(
        targetValue = if (done) Color(0xFF216A39) else InkSepia.copy(alpha = 0.72f),
        animationSpec = ManorMotion.colorTween,
        label = "check_icon_tint"
    )
    val labelTint by animateColorAsState(
        targetValue = if (done) Color(0xFF1A572E) else InkCharcoal,
        animationSpec = ManorMotion.colorTween,
        label = "check_label_tint"
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AnimatedContent(
            targetState = done,
            transitionSpec = {
                (fadeIn(tween(170)) + scaleIn(initialScale = 0.65f, animationSpec = ManorMotion.modalPanelScaleSpec)) togetherWith
                    (fadeOut(tween(110)) + scaleOut(targetScale = 0.70f, animationSpec = tween(110)))
            },
            label = "check_icon_swap"
        ) { isDone ->
            Icon(
                imageVector = if (isDone) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(17.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
            color = labelTint
        )
    }
}

@Composable
fun AnimatedVisibilityScope.PauseOverlay(
    uiState: HudUiState,
    isSettingsOpen: Boolean = false,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onOpenSettings: () -> Unit,
    onExitToTitle: () -> Unit
) {
    val pauseRecedeScale by animateFloatAsState(
        targetValue = if (isSettingsOpen) 0.94f else 1.0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 500f),
        label = "pause_recede_scale"
    )
    val pauseRecedeAlpha by animateFloatAsState(
        targetValue = if (isSettingsOpen) 0.28f else 1.0f,
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "pause_recede_alpha"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(ManorVoid.copy(alpha = 0.84f))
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
                .graphicsLayer {
                    scaleX = pauseRecedeScale
                    scaleY = pauseRecedeScale
                    alpha = pauseRecedeAlpha
                }
                .widthIn(max = 460.dp)
                .fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                WaxSealStamp(text = "PAUSED")
                Text(
                    text = "HOUSE OF HASEEB",
                    style = MaterialTheme.typography.displaySmall,
                    color = BoneParchment
                )
                Text(
                    text = "Day ${uiState.currentDay}/${uiState.maxDays} • ${uiState.currentRoomName} • ${uiState.frontLocks.unlockedCount}/4 Seals",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AgedParchment
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ForgedActionButton(
                        onClick = onResume,
                        containerColor = WaxSealCrimson,
                        borderColor = RivetBronze,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).testTag("resume_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("RESUME", style = MaterialTheme.typography.labelLarge)
                    }
                    ForgedActionButton(
                        onClick = onOpenSettings,
                        containerColor = ManorSurface,
                        borderColor = OxidizedIronBorder,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("SETTINGS", style = MaterialTheme.typography.labelLarge)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ForgedActionButton(
                        onClick = onRestart,
                        containerColor = ManorSurface,
                        borderColor = OxidizedIronBorder,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = AmberGlow, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("RESTART", style = MaterialTheme.typography.labelLarge)
                    }
                    ForgedActionButton(
                        onClick = onExitToTitle,
                        containerColor = ManorCharcoal,
                        borderColor = OxidizedIronBorder.copy(alpha = 0.7f),
                        contentColor = AshGray,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("MAIN MENU", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun AnimatedVisibilityScope.GameOverOverlay(
    uiState: HudUiState,
    onTryAgain: () -> Unit,
    onExitToTitle: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF040102))
    ) {
        // Deep blood-black radial vignette & organic dried blood drips from top edge
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(
                brush = Brush.radialGradient(
                    0.0f to Color(0xFF2B0407).copy(alpha = 0.62f),
                    0.46f to Color(0xFF140204).copy(alpha = 0.55f),
                    0.82f to Color(0xFF050102).copy(alpha = 0.88f),
                    1.0f to Color(0xFF020001),
                    center = Offset(w * 0.5f, h * 0.44f),
                    radius = maxOf(w, h) * 0.68f
                )
            )
            // Subtle asymmetrical crimson drips along the top edge
            val drips = floatArrayOf(0.08f, 0.14f, 0.21f, 0.34f, 0.47f, 0.62f, 0.76f, 0.84f, 0.92f)
            val lengths = floatArrayOf(0.16f, 0.28f, 0.11f, 0.21f, 0.14f, 0.25f, 0.13f, 0.31f, 0.18f)
            val widths = floatArrayOf(0.012f, 0.018f, 0.009f, 0.014f, 0.010f, 0.016f, 0.011f, 0.020f, 0.013f)
            for (i in drips.indices) {
                val cx = w * drips[i]
                val dw = w * widths[i]
                val dh = h * lengths[i]
                val dripPath = Path().apply {
                    moveTo(cx - dw * 1.4f, 0f)
                    lineTo(cx + dw * 1.4f, 0f)
                    cubicTo(cx + dw * 0.7f, dh * 0.26f, cx + dw * 0.45f, dh * 0.72f, cx + dw * 0.60f, dh * 0.90f)
                    cubicTo(cx + dw * 0.65f, dh * 1.03f, cx - dw * 0.65f, dh * 1.03f, cx - dw * 0.60f, dh * 0.90f)
                    cubicTo(cx - dw * 0.45f, dh * 0.72f, cx - dw * 0.7f, dh * 0.26f, cx - dw * 1.4f, 0f)
                    close()
                }
                drawPath(
                    path = dripPath,
                    brush = Brush.verticalGradient(
                        0f to Color(0xFF280205).copy(alpha = 0.85f),
                        0.68f to Color(0xFF4B060B).copy(alpha = 0.56f),
                        1f to Color(0xFF6B0910).copy(alpha = 0.40f),
                        startY = 0f,
                        endY = dh
                    )
                )
            }
            // Faint bottom dried-blood haze
            drawRect(
                brush = Brush.verticalGradient(
                    0.55f to Color.Transparent,
                    1.0f to Color(0xFF1D0204).copy(alpha = 0.70f),
                    startY = h * 0.45f,
                    endY = h
                )
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 28.dp, vertical = 20.dp)
                .animateEnterExit(
                    enter = fadeIn(tween(900, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.94f, animationSpec = tween(1100, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(260))
                )
        ) {
            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "YOU DIED",
                style = TextStyle(
                    fontFamily = CinzelFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 54.sp,
                    letterSpacing = 9.sp,
                    color = Color(0xFFB31218),
                    shadow = Shadow(
                        color = Color(0xFF5A0408),
                        offset = Offset(0f, 0f),
                        blurRadius = 32f
                    )
                ),
                textAlign = TextAlign.Center,
                maxLines = 1
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Tapered horizontal blood-smear hairline
            Box(
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth(0.76f)
                    .height(1.5.dp)
                    .background(
                        Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.25f to Color(0xFF6B0B10).copy(alpha = 0.65f),
                            0.5f to Color(0xFFA8141A).copy(alpha = 0.95f),
                            0.75f to Color(0xFF6B0B10).copy(alpha = 0.65f),
                            1.0f to Color.Transparent
                        )
                    )
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "THROWN FROM THE BALCONY  ·  DAY ${uiState.maxDays}",
                style = TextStyle(
                    fontFamily = CinzelFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    letterSpacing = 3.2.sp,
                    color = BoneParchment.copy(alpha = 0.62f),
                    shadow = Shadow(color = Color.Black, blurRadius = 10f)
                ),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.weight(0.95f))

            Row(
                horizontalArrangement = Arrangement.spacedBy(26.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(2.dp),
                    color = Color(0xFF1A0406).copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, Color(0xFF8C141A).copy(alpha = 0.85f)),
                    modifier = Modifier
                        .testTag("game_over_try_again_button")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = Color(0xFFB31218)),
                            role = Role.Button,
                            onClick = onTryAgain
                        )
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(50.dp)
                            .padding(horizontal = 30.dp)
                    ) {
                        Text(
                            text = "TRY AGAIN",
                            style = TextStyle(
                                fontFamily = CinzelFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                                letterSpacing = 3.5.sp,
                                color = Color(0xFFEBD6CE)
                            )
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .testTag("game_over_main_menu_button")
                        .height(50.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = BoneParchment.copy(alpha = 0.35f)),
                            role = Role.Button,
                            onClick = onExitToTitle
                        )
                        .padding(horizontal = 24.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "MAIN MENU",
                            style = TextStyle(
                                fontFamily = CinzelFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 13.sp,
                                letterSpacing = 3.2.sp,
                                color = BoneParchment.copy(alpha = 0.78f)
                            )
                        )
                        Box(
                            modifier = Modifier
                                .width(104.dp)
                                .height(1.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        0f to Color.Transparent,
                                        0.5f to BoneParchment.copy(alpha = 0.38f),
                                        1f to Color.Transparent
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AnimatedVisibilityScope.EscapedVictoryOverlay(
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
                .widthIn(max = 490.dp)
                .fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.DoorFront, contentDescription = null, tint = Color(0xFF1E5D33), modifier = Modifier.size(30.dp))
                    Text("YOU ESCAPED!", style = MaterialTheme.typography.displaySmall, color = InkCharcoal)
                }
                Text(
                    text = "You outsmarted Haseeb, unbarred the ${uiState.escapeRouteLabel}, and fled into the night.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSepia,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ManorCharcoal.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, ParchmentBurnEdge),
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
                    ForgedActionButton(
                        onClick = onPlayAgain,
                        containerColor = PatinaGreenDark,
                        borderColor = EscapeEmerald,
                        minHeight = 48.dp,
                        modifier = Modifier.weight(1f).testTag("play_again_button")
                    ) {
                        Text("PLAY AGAIN", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    ForgedActionButton(
                        onClick = onExitToTitle,
                        containerColor = ManorSurface,
                        borderColor = ParchmentBurnEdge,
                        minHeight = 48.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("MAIN MENU", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = AgedParchment)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp), color = AmberGlow)
    }
}
