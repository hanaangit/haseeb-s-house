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
import androidx.compose.ui.text.font.FontStyle
import com.example.ui.theme.BarlowCondensedFontFamily
import com.example.ui.theme.HorrorBlood
import com.example.ui.theme.HorrorBloodDark
import com.example.ui.theme.HorrorPanelDark
import com.example.ui.theme.HorrorPanelSurface
import com.example.ui.theme.HorrorSafeGreen
import com.example.ui.theme.HorrorSafeGreenDark
import com.example.ui.theme.HorrorTealBorder
import com.example.ui.theme.HorrorTealBorderBright
import com.example.ui.theme.HorrorTextMuted
import com.example.ui.theme.HorrorTextWhite
import com.example.ui.theme.HorrorVoid
import com.example.ui.theme.NosiferFontFamily
import com.example.ui.theme.RoadRageFontFamily

@Composable
fun EscapeChecklistCard(
    uiState: HudUiState,
    onClose: () -> Unit
) {
    RustedIronPanel(
        borderColor = HorrorTealBorderBright,
        showRivets = false,
        cornerRadius = 5.dp,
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
                    text = "FRONT DOOR LOCKS (${uiState.frontLocks.unlockedCount}/4)",
                    style = TextStyle(
                        fontFamily = BarlowCondensedFontFamily,
                        fontStyle = FontStyle.Normal,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        letterSpacing = 1.6.sp,
                        color = HorrorBlood
                    )
                )
                TactileIconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = HorrorTextWhite, modifier = Modifier.size(18.dp))
                }
            }
            ParchmentDivider()
            ChecklistRow("Padlock (Front Door Key)", uiState.frontLocks.padlockUnlocked)
            ChecklistRow("Wooden Board (Crowbar)", uiState.frontLocks.plankRemoved)
            ChecklistRow("Red Wire (Cutting Pliers)", uiState.frontLocks.alarmWireCut)
            ChecklistRow("Power Lock (Basement Fuse)", uiState.frontLocks.powerRestored)

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "BACKYARD GATE (${uiState.backyardLocks.unlockedCount}/2)",
                style = TextStyle(
                    fontFamily = BarlowCondensedFontFamily,
                    fontStyle = FontStyle.Normal,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    letterSpacing = 1.6.sp,
                    color = HorrorSafeGreen
                )
            )
            ParchmentDivider()
            ChecklistRow("Steel Bolt (Heavy Wrench)", uiState.backyardLocks.wrenchUnbolted)
            ChecklistRow("Gate Padlock (Gate Key)", uiState.backyardLocks.gateKeyUnlocked)
        }
    }
}

@Composable
private fun ChecklistRow(label: String, done: Boolean) {
    val iconTint by animateColorAsState(
        targetValue = if (done) HorrorSafeGreen else HorrorTextMuted.copy(alpha = 0.72f),
        animationSpec = ManorMotion.colorTween,
        label = "check_icon_tint"
    )
    val labelTint by animateColorAsState(
        targetValue = if (done) HorrorSafeGreen else HorrorTextWhite.copy(alpha = 0.88f),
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
            style = TextStyle(
                fontFamily = BarlowCondensedFontFamily,
                fontStyle = FontStyle.Normal,
                fontSize = 14.sp,
                letterSpacing = 0.6.sp,
                color = labelTint
            )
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
            .background(HorrorVoid.copy(alpha = 0.86f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp)
    ) {
        RustedIronPanel(
            borderColor = HorrorTealBorderBright,
            showRivets = false,
            cornerRadius = 5.dp,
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
                    style = TextStyle(
                        fontFamily = RoadRageFontFamily,
                        fontStyle = FontStyle.Normal,
                        fontWeight = FontWeight.Normal,
                        fontSize = 32.sp,
                        letterSpacing = 1.6.sp,
                        color = HorrorBlood,
                        shadow = Shadow(HorrorBloodDark, Offset(2f, 3f), 14f)
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
                Text(
                    text = "DAY ${uiState.currentDay}/${uiState.maxDays}  •  ${uiState.currentRoomName.uppercase()}  •  ${uiState.frontLocks.unlockedCount}/4 LOCKS",
                    style = TextStyle(
                        fontFamily = BarlowCondensedFontFamily,
                        fontStyle = FontStyle.Normal,
                        fontSize = 13.sp,
                        letterSpacing = 1.4.sp,
                        color = HorrorTextMuted
                    ),
                    textAlign = TextAlign.Center
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ForgedActionButton(
                        onClick = onResume,
                        containerColor = HorrorBloodDark.copy(alpha = 0.85f),
                        borderColor = HorrorBlood,
                        contentColor = HorrorTextWhite,
                        cornerRadius = 3.dp,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f).testTag("resume_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = HorrorTextWhite, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "RESUME",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 1.6.sp
                            )
                        )
                    }
                    ForgedActionButton(
                        onClick = onOpenSettings,
                        containerColor = HorrorPanelSurface,
                        borderColor = HorrorTealBorderBright,
                        contentColor = HorrorTextWhite,
                        cornerRadius = 3.dp,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = HorrorTextMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "SETTINGS",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 1.6.sp
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ForgedActionButton(
                        onClick = onRestart,
                        containerColor = HorrorPanelSurface,
                        borderColor = HorrorTealBorderBright,
                        contentColor = HorrorTextWhite,
                        cornerRadius = 3.dp,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = HorrorTextMuted, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "RESTART",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 1.6.sp
                            )
                        )
                    }
                    ForgedActionButton(
                        onClick = onExitToTitle,
                        containerColor = HorrorPanelDark,
                        borderColor = HorrorTealBorder,
                        contentColor = HorrorTextMuted,
                        cornerRadius = 3.dp,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            "MAIN MENU",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 1.6.sp
                            )
                        )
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
                    fontFamily = NosiferFontFamily,
                    fontStyle = FontStyle.Normal,
                    fontWeight = FontWeight.Normal,
                    fontSize = 44.sp,
                    letterSpacing = 2.sp,
                    color = HorrorBlood,
                    shadow = Shadow(
                        color = HorrorBloodDark,
                        offset = Offset(0f, 3f),
                        blurRadius = 28f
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
                            0.5f to HorrorBlood.copy(alpha = 0.95f),
                            0.75f to Color(0xFF6B0B10).copy(alpha = 0.65f),
                            1.0f to Color.Transparent
                        )
                    )
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "THROWN FROM THE BALCONY  ·  DAY ${uiState.maxDays}",
                style = TextStyle(
                    fontFamily = BarlowCondensedFontFamily,
                    fontStyle = FontStyle.Normal,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    letterSpacing = 2.8.sp,
                    color = HorrorTextWhite.copy(alpha = 0.72f),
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
                    shape = RoundedCornerShape(3.dp),
                    color = HorrorBloodDark.copy(alpha = 0.80f),
                    border = BorderStroke(1.dp, HorrorBlood.copy(alpha = 0.88f)),
                    modifier = Modifier
                        .testTag("game_over_try_again_button")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(color = HorrorBlood),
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
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                letterSpacing = 2.6.sp,
                                color = HorrorTextWhite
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
                            indication = ripple(color = HorrorTextWhite.copy(alpha = 0.35f)),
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
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                                letterSpacing = 2.6.sp,
                                color = HorrorTextWhite.copy(alpha = 0.80f)
                            )
                        )
                        Box(
                            modifier = Modifier
                                .width(104.dp)
                                .height(1.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        0f to Color.Transparent,
                                        0.5f to HorrorTextWhite.copy(alpha = 0.38f),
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
            .background(HorrorVoid.copy(alpha = 0.90f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp)
    ) {
        RustedIronPanel(
            borderColor = HorrorSafeGreen.copy(alpha = 0.72f),
            showRivets = false,
            cornerRadius = 5.dp,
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.DoorFront, contentDescription = null, tint = HorrorSafeGreen, modifier = Modifier.size(28.dp))
                    Text(
                        "YOU ESCAPED!",
                        style = TextStyle(
                            fontFamily = BarlowCondensedFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontWeight = FontWeight.Bold,
                            fontSize = 30.sp,
                            letterSpacing = 2.6.sp,
                            color = HorrorSafeGreen
                        )
                    )
                }
                Text(
                    text = "You got past Haseeb, opened the ${uiState.escapeRouteLabel}, and ran into the night.",
                    style = TextStyle(
                        fontFamily = BarlowCondensedFontFamily,
                        fontStyle = FontStyle.Normal,
                        fontSize = 15.sp,
                        letterSpacing = 0.6.sp,
                        color = HorrorTextMuted
                    ),
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = HorrorVoid.copy(alpha = 0.74f),
                    border = BorderStroke(1.dp, HorrorTealBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatBadge("TIME", "%02d:%02d".format(mins, secs))
                        StatBadge("DAY", "DAY ${uiState.currentDay}")
                        StatBadge("DOORS", "${uiState.doorsOpenedCount}")
                        StatBadge("DRAWERS", "${uiState.drawersSearchedCount}")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ForgedActionButton(
                        onClick = onPlayAgain,
                        containerColor = HorrorSafeGreenDark,
                        borderColor = HorrorSafeGreen,
                        contentColor = HorrorTextWhite,
                        cornerRadius = 3.dp,
                        minHeight = 48.dp,
                        modifier = Modifier.weight(1f).testTag("play_again_button")
                    ) {
                        Text(
                            "PLAY AGAIN",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 1.6.sp
                            )
                        )
                    }
                    ForgedActionButton(
                        onClick = onExitToTitle,
                        containerColor = HorrorPanelSurface,
                        borderColor = HorrorTealBorderBright,
                        contentColor = HorrorTextWhite,
                        cornerRadius = 3.dp,
                        minHeight = 48.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            "MAIN MENU",
                            style = TextStyle(
                                fontFamily = BarlowCondensedFontFamily,
                                fontStyle = FontStyle.Normal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 1.6.sp
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            label,
            style = TextStyle(
                fontFamily = BarlowCondensedFontFamily,
                fontStyle = FontStyle.Normal,
                fontSize = 11.sp,
                letterSpacing = 1.4.sp,
                color = HorrorTextMuted
            )
        )
        Text(
            value,
            style = TextStyle(
                fontFamily = BarlowCondensedFontFamily,
                fontStyle = FontStyle.Normal,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                letterSpacing = 1.sp,
                color = HorrorTextWhite
            )
        )
    }
}
