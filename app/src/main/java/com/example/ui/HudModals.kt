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
import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.model.HudUiState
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
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(ManorVoid.copy(alpha = 0.90f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp)
    ) {
        RustedIronPanel(
            borderColor = WarningCrimson,
            showRivets = true,
            modifier = Modifier
                .animateEnterExit(
                    enter = ManorMotion.dialogCardEnter,
                    exit = ManorMotion.dialogCardExit
                )
                .widthIn(max = 460.dp)
                .fillMaxWidth()
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp)
            ) {
                Text("GAME OVER", style = MaterialTheme.typography.displaySmall, color = WarningCrimson)
                Text(
                    text = "Haseeb caught you on Day ${uiState.maxDays} and threw you off the balcony.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AgedParchment,
                    textAlign = TextAlign.Center
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ForgedActionButton(
                        onClick = onTryAgain,
                        containerColor = WaxSealCrimson,
                        borderColor = RivetBronze,
                        minHeight = 48.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("TRY AGAIN", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    ForgedActionButton(
                        onClick = onExitToTitle,
                        containerColor = ManorSurface,
                        borderColor = OxidizedIronBorder,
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
