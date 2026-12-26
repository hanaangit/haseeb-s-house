package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.model.HudUiState
import com.example.game.model.ItemType
import com.example.game.model.Vec3
import androidx.compose.ui.text.TextStyle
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
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.WarningCrimson
import com.example.ui.theme.AgedParchment
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.AmberLantern
import com.example.ui.theme.AshGray
import com.example.ui.theme.BoneParchment
import com.example.ui.theme.EscapeEmerald
import com.example.ui.theme.ManorCharcoal
import com.example.ui.theme.ManorSurface
import com.example.ui.theme.ManorVoid
import com.example.ui.theme.OxidizedIronBorder
import com.example.ui.theme.PatinaGreenDark
import com.example.ui.theme.RivetBronze
import com.example.ui.theme.WaxSealCrimson
import java.util.Locale
import kotlin.math.roundToInt

data class ModTeleportPreset(
    val id: String,
    val label: String,
    val pos: Vec3,
    val yawDeg: Float
)

private val MOD_TELEPORT_PRESETS = listOf(
    ModTeleportPreset("master_bed", "Master Bedroom", Vec3(-8.25f, 3.0f, 2.30f), 180f),
    ModTeleportPreset("foyer", "Main Hall", Vec3(0.0f, 0.0f, 4.50f), 0f),
    ModTeleportPreset("front_door", "Front Door", Vec3(0.0f, 0.0f, 8.10f), 180f),
    ModTeleportPreset("study_safe", "Study / Safe", Vec3(8.50f, 0.0f, -1.50f), 270f),
    ModTeleportPreset("kitchen", "Kitchen", Vec3(7.20f, 0.0f, 4.80f), 180f),
    ModTeleportPreset("basement", "Basement Breaker", Vec3(-1.80f, -3.0f, 0.60f), 0f),
    ModTeleportPreset("attic", "Attic Workshop", Vec3(8.00f, 3.0f, -4.50f), 180f),
    ModTeleportPreset("well", "Backyard Well", Vec3(5.20f, 0.0f, -12.60f), 0f),
    ModTeleportPreset("gate", "Backyard Gate", Vec3(0.0f, 0.0f, -16.80f), 180f)
)

private fun fmtCoord(value: Float): String = String.format(Locale.US, "%.2f", value)

@Composable
fun AnimatedVisibilityScope.ModMenuDialog(
    uiState: HudUiState,
    onDismiss: () -> Unit,
    onToggleNoClip: () -> Unit,
    onToggleFly: () -> Unit,
    onToggleGhostMode: () -> Unit,
    onToggleFreezeHaseeb: () -> Unit,
    onToggleSpeedBoost: () -> Unit,
    onToggleFullbright: () -> Unit,
    onToggleDebugCoords: () -> Unit,
    onSpawnItem: (ItemType, Boolean) -> Unit,
    onTeleportTo: (Vec3, Float) -> Unit,
    onStunHaseeb: () -> Unit,
    onUnlockAllEscapes: () -> Unit,
    onOpenAllDoors: () -> Unit,
    onTriggerHaseebTrap: () -> Unit = {},
    onTriggerBalconyThrow: () -> Unit = {},
    onCallHaseebToPlayer: () -> Unit = {},
    onTriggerPepperBlind: () -> Unit = {},
    onTriggerTaserRagdoll: () -> Unit = {},
    onTriggerAudioEvent: (String) -> Unit = {},
    onSkipToDay5: () -> Unit = {}
) {
    BackHandler { onDismiss() }

    val clipboard = LocalClipboardManager.current
    var equipInHand by remember { mutableStateOf(true) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(HorrorVoid.copy(alpha = 0.84f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(16.dp)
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
                .widthIn(max = 680.dp)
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
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Build,
                            contentDescription = null,
                            tint = HorrorBlood,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "MOD MENU",
                                style = TextStyle(
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontStyle = FontStyle.Normal,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 24.sp,
                                    letterSpacing = 2.4.sp,
                                    color = HorrorBlood
                                )
                            )
                            Text(
                                text = statusBanner ?: "Developer Sandbox & Testing Controls",
                                style = TextStyle(
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontStyle = FontStyle.Normal,
                                    fontSize = 12.sp,
                                    letterSpacing = 0.8.sp
                                ),
                                color = if (statusBanner != null) HorrorSafeGreen else HorrorTextMuted
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val coordsShape = RoundedCornerShape(3.dp)
                        val coordsBg by animateColorAsState(
                            targetValue = if (uiState.showDebugCoords) HorrorSafeGreenDark else HorrorVoid.copy(alpha = 0.72f),
                            animationSpec = ManorMotion.colorTween,
                            label = "coords_toggle_bg"
                        )
                        val coordsBorder by animateColorAsState(
                            targetValue = if (uiState.showDebugCoords) HorrorSafeGreen else HorrorTealBorder,
                            animationSpec = ManorMotion.colorTween,
                            label = "coords_toggle_border"
                        )
                        Surface(
                            shape = coordsShape,
                            color = coordsBg,
                            border = BorderStroke(1.dp, coordsBorder),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(coordsShape)
                                .tactileSpringClickable { onToggleDebugCoords() }
                                .testTag("mod_toggle_coords")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MyLocation,
                                    contentDescription = "Toggle on-screen coordinates",
                                    tint = if (uiState.showDebugCoords) HorrorSafeGreen else HorrorTextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (uiState.showDebugCoords) "HUD COORDS: ON" else "HUD COORDS: OFF",
                                    style = TextStyle(
                                        fontFamily = BarlowCondensedFontFamily,
                                        fontStyle = FontStyle.Normal,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        letterSpacing = 1.sp
                                    ),
                                    color = HorrorTextWhite
                                )
                            }
                        }

                        TactileIconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("mod_menu_close_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close mod menu", tint = HorrorTextWhite)
                        }
                    }
                }

                // Live Coordinates Telemetry Card
                Surface(
                    shape = RoundedCornerShape(3.dp),
                    color = HorrorVoid.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, HorrorTealBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "PLAYER  X:${fmtCoord(uiState.playerPosX)}  Y:${fmtCoord(uiState.playerPosY)}  Z:${fmtCoord(uiState.playerPosZ)}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HorrorTextWhite
                            )
                            Text(
                                text = "YAW:${uiState.playerYawDeg.roundToInt()}°  PITCH:${uiState.playerPitchDeg.roundToInt()}°  •  ${uiState.currentRoomName} (${uiState.currentFloorName})",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = HorrorTextMuted
                            )
                            Text(
                                text = "HASEEB  X:${fmtCoord(uiState.haseebPosX)}  Y:${fmtCoord(uiState.haseebPosY)}  Z:${fmtCoord(uiState.haseebPosZ)}  [${uiState.haseebAiStateLabel}]",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = if (uiState.haseebAiStateLabel == "CHASING") HorrorBlood else HorrorTextMuted
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        val copyShape = RoundedCornerShape(3.dp)
                        Surface(
                            shape = copyShape,
                            color = HorrorPanelSurface,
                            contentColor = HorrorTextWhite,
                            border = BorderStroke(1.dp, HorrorTealBorderBright),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(copyShape)
                                .tactileSpringClickable {
                                    val summary = "Player(${fmtCoord(uiState.playerPosX)}, ${fmtCoord(uiState.playerPosY)}, ${fmtCoord(uiState.playerPosZ)}) " +
                                        "Yaw=${uiState.playerYawDeg.roundToInt()} Pitch=${uiState.playerPitchDeg.roundToInt()} " +
                                        "[${uiState.currentRoomName} / ${uiState.currentFloorName}] | " +
                                        "Haseeb(${fmtCoord(uiState.haseebPosX)}, ${fmtCoord(uiState.haseebPosY)}, ${fmtCoord(uiState.haseebPosZ)}) [${uiState.haseebAiStateLabel}]"
                                    clipboard.setText(AnnotatedString(summary))
                                    statusBanner = "Copied coordinates to clipboard"
                                }
                                .testTag("mod_copy_coords_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy coordinates",
                                    tint = HorrorBlood,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "COPY",
                                    style = TextStyle(
                                        fontFamily = BarlowCondensedFontFamily,
                                        fontStyle = FontStyle.Normal,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        letterSpacing = 1.2.sp
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Core Toggles Grid
                Text(
                    text = "MOD TOGGLES",
                    style = TextStyle(
                        fontFamily = BarlowCondensedFontFamily,
                        fontStyle = FontStyle.Normal,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 2.sp
                    ),
                    color = HorrorBlood
                )
                val toggleItems = listOf(
                    ModToggleSpec(
                        tag = "mod_toggle_noclip",
                        title = "No Clip",
                        subtitle = "Walk through walls & doors",
                        active = uiState.modNoClip,
                        icon = Icons.Default.LayersClear,
                        onClick = {
                            onToggleNoClip()
                            statusBanner = if (!uiState.modNoClip) "No Clip enabled" else "No Clip disabled"
                        }
                    ),
                    ModToggleSpec(
                        tag = "mod_toggle_fly",
                        title = "Fly Mode",
                        subtitle = "3D flight + Up/Down buttons",
                        active = uiState.modFly,
                        icon = Icons.Default.Flight,
                        onClick = {
                            onToggleFly()
                            statusBanner = if (!uiState.modFly) "Fly Mode enabled" else "Fly Mode disabled"
                        }
                    ),
                    ModToggleSpec(
                        tag = "mod_toggle_ghost",
                        title = "Ghost / God Mode",
                        subtitle = "Haseeb & traps ignore you",
                        active = uiState.modGhostMode,
                        icon = Icons.Default.VisibilityOff,
                        onClick = {
                            onToggleGhostMode()
                            statusBanner = if (!uiState.modGhostMode) "Ghost Mode enabled" else "Ghost Mode disabled"
                        }
                    ),
                    ModToggleSpec(
                        tag = "mod_toggle_freeze",
                        title = "Freeze Haseeb",
                        subtitle = "Pause Haseeb AI in place",
                        active = uiState.modFreezeHaseeb,
                        icon = Icons.Default.AcUnit,
                        onClick = {
                            onToggleFreezeHaseeb()
                            statusBanner = if (!uiState.modFreezeHaseeb) "Haseeb frozen" else "Haseeb unfrozen"
                        }
                    ),
                    ModToggleSpec(
                        tag = "mod_toggle_speed",
                        title = "2x Speed Boost",
                        subtitle = "Double walk & fly speed",
                        active = uiState.modSpeedBoost,
                        icon = Icons.Default.Speed,
                        onClick = {
                            onToggleSpeedBoost()
                            statusBanner = if (!uiState.modSpeedBoost) "2x Speed enabled" else "Normal speed"
                        }
                    ),
                    ModToggleSpec(
                        tag = "mod_toggle_fullbright",
                        title = "Fullbright",
                        subtitle = "Disable Dark Mode shadows",
                        active = uiState.modFullbright,
                        icon = Icons.Default.WbSunny,
                        onClick = {
                            onToggleFullbright()
                            statusBanner = if (!uiState.modFullbright) "Fullbright enabled" else "Normal lighting"
                        }
                    )
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    toggleItems.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { spec ->
                                ModToggleTile(spec = spec, modifier = Modifier.weight(1f))
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // World Quick Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ForgedActionButton(
                        onClick = {
                            onStunHaseeb()
                            statusBanner = "Haseeb stunned for 12s"
                        },
                        containerColor = HorrorPanelSurface,
                        borderColor = HorrorBlood,
                        contentColor = HorrorTextWhite,
                        cornerRadius = 3.dp,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("mod_action_stun_haseeb")
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = HorrorBlood, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("STUN HASEEB", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    ForgedActionButton(
                        onClick = {
                            onUnlockAllEscapes()
                            statusBanner = "All Front & Gate locks unlocked"
                        },
                        containerColor = HorrorSafeGreenDark,
                        borderColor = HorrorSafeGreen,
                        contentColor = HorrorTextWhite,
                        cornerRadius = 3.dp,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("mod_action_unlock_all")
                    ) {
                        Icon(Icons.Default.LockOpen, contentDescription = null, tint = HorrorSafeGreen, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("UNLOCK EXITS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    ForgedActionButton(
                        onClick = {
                            onOpenAllDoors()
                            statusBanner = "Opened all doors, cabinets & drawers"
                        },
                        containerColor = HorrorPanelSurface,
                        borderColor = HorrorTealBorderBright,
                        contentColor = HorrorTextWhite,
                        cornerRadius = 3.dp,
                        minHeight = 48.dp,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).testTag("mod_action_open_doors")
                    ) {
                        Icon(Icons.Default.DoorFront, contentDescription = null, tint = HorrorTextMuted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("OPEN ALL", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                HorizontalDivider(color = HorrorTealBorder.copy(alpha = 0.65f))

                // Trigger Live Horror & Gameplay Events
                Text(
                    text = "TRIGGER EVENTS",
                    style = TextStyle(
                        fontFamily = BarlowCondensedFontFamily,
                        fontStyle = FontStyle.Normal,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 2.sp
                    ),
                    color = HorrorBlood
                )
                val eventActions = listOf(
                    ModEventSpec(
                        tag = "mod_event_balcony_throw",
                        label = "Balcony Throw",
                        icon = Icons.Default.Warning,
                        border = HorrorBlood.copy(alpha = 0.85f),
                        tint = HorrorBlood
                    ) {
                        statusBanner = "Launching balcony throw..."
                        onTriggerBalconyThrow()
                    },
                    ModEventSpec(
                        tag = "mod_event_bear_trap",
                        label = "Put Bear Trap",
                        icon = Icons.Default.Build,
                        border = HorrorTealBorderBright,
                        tint = HorrorTextWhite
                    ) {
                        onTriggerHaseebTrap()
                        statusBanner = "Haseeb placing a bear trap"
                    },
                    ModEventSpec(
                        tag = "mod_event_call_haseeb",
                        label = "Lure Haseeb",
                        icon = Icons.Default.NotificationsActive,
                        border = HorrorTealBorderBright,
                        tint = HorrorBlood
                    ) {
                        onCallHaseebToPlayer()
                        statusBanner = "Noise played — Haseeb coming"
                    },
                    ModEventSpec(
                        tag = "mod_event_pepper_blind",
                        label = "Pepper Blind",
                        icon = Icons.Default.VisibilityOff,
                        border = HorrorTealBorder,
                        tint = HorrorTextWhite
                    ) {
                        onTriggerPepperBlind()
                        statusBanner = "Haseeb blinded for 10s"
                    },
                    ModEventSpec(
                        tag = "mod_event_taser_ragdoll",
                        label = "Taser Ragdoll",
                        icon = Icons.Default.Bolt,
                        border = HorrorTealBorder,
                        tint = HorrorSafeGreen
                    ) {
                        onTriggerTaserRagdoll()
                        statusBanner = "Haseeb tased"
                    },
                    ModEventSpec(
                        tag = "mod_event_day5",
                        label = "Jump to Day 5",
                        icon = Icons.Default.CalendarToday,
                        border = HorrorTealBorder,
                        tint = HorrorTextWhite
                    ) {
                        onSkipToDay5()
                        statusBanner = "Day set to Day 5"
                    }
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    eventActions.chunked(3).forEach { rowEvents ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowEvents.forEach { ev ->
                                val shape = RoundedCornerShape(3.dp)
                                Surface(
                                    shape = shape,
                                    color = HorrorVoid.copy(alpha = 0.72f),
                                    border = BorderStroke(1.dp, ev.border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(shape)
                                        .tactileSpringClickable { ev.onClick() }
                                        .testTag(ev.tag)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = ev.icon,
                                            contentDescription = null,
                                            tint = ev.tint,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = ev.label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = HorrorTextWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowEvents.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Spatial Horror Audio Event Triggers
                Text(
                    text = "AUDIO EVENTS",
                    style = TextStyle(
                        fontFamily = BarlowCondensedFontFamily,
                        fontStyle = FontStyle.Normal,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 1.6.sp
                    ),
                    color = HorrorTextMuted
                )
                val audioEvents = listOf(
                    "random" to "Random",
                    "scary_laugh" to "Scary Laugh",
                    "woman_scream" to "Woman Scream",
                    "horror_wind" to "Horror Wind",
                    "i_see_you" to "I See You",
                    "mom_where" to "Mom Voice",
                    "mommy_horror" to "Mommy Horror"
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    audioEvents.chunked(3).forEach { rowAudio ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowAudio.forEach { (key, label) ->
                                val shape = RoundedCornerShape(3.dp)
                                Surface(
                                    shape = shape,
                                    color = HorrorPanelSurface.copy(alpha = 0.88f),
                                    border = BorderStroke(1.dp, HorrorTealBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(shape)
                                        .tactileSpringClickable {
                                            onTriggerAudioEvent(key)
                                            statusBanner = "Played sound: $label"
                                        }
                                        .testTag("mod_audio_$key")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.GraphicEq,
                                            contentDescription = null,
                                            tint = HorrorBlood,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HorrorTextWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowAudio.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                HorizontalDivider(color = HorrorTealBorder.copy(alpha = 0.65f))

                // Quick Teleports
                Text(
                    text = "QUICK TELEPORT",
                    style = TextStyle(
                        fontFamily = BarlowCondensedFontFamily,
                        fontStyle = FontStyle.Normal,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 2.sp
                    ),
                    color = HorrorBlood
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MOD_TELEPORT_PRESETS.chunked(3).forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowPresets.forEach { preset ->
                                val shape = RoundedCornerShape(3.dp)
                                Surface(
                                    shape = shape,
                                    color = HorrorVoid.copy(alpha = 0.68f),
                                    border = BorderStroke(1.dp, HorrorTealBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(shape)
                                        .tactileSpringClickable {
                                            onTeleportTo(preset.pos, preset.yawDeg)
                                            statusBanner = "Teleported to ${preset.label}"
                                        }
                                        .testTag("mod_teleport_${preset.id}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Place,
                                            contentDescription = null,
                                            tint = HorrorBlood,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HorrorTextWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowPresets.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                HorizontalDivider(color = HorrorTealBorder.copy(alpha = 0.65f))

                // Spawn Any Item Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SPAWN ANY ITEM",
                        style = TextStyle(
                            fontFamily = BarlowCondensedFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 2.sp
                        ),
                        color = HorrorBlood
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(true to "IN HAND", false to "DROP IN FRONT").forEach { (isHand, label) ->
                            val selected = equipInHand == isHand
                            val modeShape = RoundedCornerShape(3.dp)
                            val modeBg by animateColorAsState(
                                targetValue = if (selected) HorrorBloodDark.copy(alpha = 0.85f) else HorrorVoid.copy(alpha = 0.68f),
                                animationSpec = ManorMotion.colorTween,
                                label = "spawn_mode_bg"
                            )
                            val modeBorder by animateColorAsState(
                                targetValue = if (selected) HorrorBlood else HorrorTealBorder,
                                animationSpec = ManorMotion.colorTween,
                                label = "spawn_mode_border"
                            )
                            Surface(
                                shape = modeShape,
                                color = modeBg,
                                border = BorderStroke(1.dp, modeBorder),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(modeShape)
                                    .tactileSpringClickable { equipInHand = isHand }
                                    .testTag(if (isHand) "mod_spawn_mode_hand" else "mod_spawn_mode_drop")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = TextStyle(
                                            fontFamily = BarlowCondensedFontFamily,
                                            fontStyle = FontStyle.Normal,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            letterSpacing = 1.sp
                                        ),
                                        color = if (selected) HorrorTextWhite else HorrorTextMuted
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ItemType.entries.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowItems.forEach { item ->
                                val itemShape = RoundedCornerShape(3.dp)
                                val dotColor = Color(
                                    red = item.colorRgb.first.coerceIn(0f, 1f),
                                    green = item.colorRgb.second.coerceIn(0f, 1f),
                                    blue = item.colorRgb.third.coerceIn(0f, 1f)
                                )
                                Surface(
                                    shape = itemShape,
                                    color = HorrorPanelSurface.copy(alpha = 0.90f),
                                    border = BorderStroke(1.dp, HorrorTealBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(itemShape)
                                        .tactileSpringClickable {
                                            onSpawnItem(item, equipInHand)
                                            statusBanner = if (equipInHand) {
                                                "Equipped ${item.displayName}"
                                            } else {
                                                "Spawned ${item.displayName} in front"
                                            }
                                        }
                                        .testTag("mod_spawn_item_${item.name.lowercase(Locale.US)}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                        Text(
                                            text = item.displayName,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            color = HorrorTextWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class ModToggleSpec(
    val tag: String,
    val title: String,
    val subtitle: String,
    val active: Boolean,
    val icon: ImageVector,
    val onClick: () -> Unit
)

private data class ModEventSpec(
    val tag: String,
    val label: String,
    val icon: ImageVector,
    val border: Color,
    val tint: Color,
    val onClick: () -> Unit
)

@Composable
private fun ModToggleTile(
    spec: ModToggleSpec,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(3.dp)
    val bg by animateColorAsState(
        targetValue = if (spec.active) HorrorSafeGreenDark else HorrorVoid.copy(alpha = 0.68f),
        animationSpec = ManorMotion.colorTween,
        label = "mod_tile_bg"
    )
    val border by animateColorAsState(
        targetValue = if (spec.active) HorrorSafeGreen else HorrorTealBorder,
        animationSpec = ManorMotion.colorTween,
        label = "mod_tile_border"
    )
    Surface(
        shape = shape,
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier
            .height(54.dp)
            .clip(shape)
            .tactileSpringClickable { spec.onClick() }
            .testTag(spec.tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = null,
                    tint = if (spec.active) HorrorSafeGreen else HorrorBlood,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = spec.title.uppercase(),
                        style = TextStyle(
                            fontFamily = BarlowCondensedFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 1.sp
                        ),
                        color = HorrorTextWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = spec.subtitle,
                        style = TextStyle(
                            fontFamily = BarlowCondensedFontFamily,
                            fontStyle = FontStyle.Normal,
                            fontSize = 11.sp,
                            letterSpacing = 0.4.sp
                        ),
                        color = HorrorTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (spec.active) "ON" else "OFF",
                style = TextStyle(
                    fontFamily = BarlowCondensedFontFamily,
                    fontStyle = FontStyle.Normal,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    letterSpacing = 1.sp
                ),
                color = if (spec.active) HorrorSafeGreen else HorrorTextMuted
            )
        }
    }
}

@Composable
fun DebugCoordinatesHudPill(
    uiState: HudUiState,
    modifier: Modifier = Modifier
) {
    val activeFlags = buildList {
        if (uiState.modNoClip) add("NOCLIP")
        if (uiState.modFly) add("FLY")
        if (uiState.modGhostMode) add("GHOST")
        if (uiState.modFreezeHaseeb) add("FROZEN")
        if (uiState.modSpeedBoost) add("2X")
        if (uiState.modFullbright) add("BRIGHT")
    }
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = HorrorPanelDark.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, HorrorTealBorder),
        modifier = modifier.testTag("debug_coords_hud_pill")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = "XYZ: ${fmtCoord(uiState.playerPosX)}, ${fmtCoord(uiState.playerPosY)}, ${fmtCoord(uiState.playerPosZ)}  |  YAW ${uiState.playerYawDeg.roundToInt()}°",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = HorrorTextWhite
            )
            Text(
                text = "HASEEB: ${fmtCoord(uiState.haseebPosX)}, ${fmtCoord(uiState.haseebPosY)}, ${fmtCoord(uiState.haseebPosZ)} [${uiState.haseebAiStateLabel}]" +
                    if (activeFlags.isNotEmpty()) "  •  ${activeFlags.joinToString(" ")}" else "",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp,
                color = if (uiState.haseebAiStateLabel == "CHASING") HorrorBlood else HorrorTextMuted
            )
        }
    }
}

@Composable
fun FlyVerticalControls(
    onVerticalInput: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        FlyHoldButton(
            label = "UP",
            icon = Icons.Default.KeyboardArrowUp,
            onHoldChanged = { held -> onVerticalInput(if (held) 1f else 0f) },
            modifier = Modifier.testTag("fly_up_button")
        )
        FlyHoldButton(
            label = "DN",
            icon = Icons.Default.KeyboardArrowDown,
            onHoldChanged = { held -> onVerticalInput(if (held) -1f else 0f) },
            modifier = Modifier.testTag("fly_down_button")
        )
    }
}

@Composable
private fun FlyHoldButton(
    label: String,
    icon: ImageVector,
    onHoldChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val bg by animateColorAsState(
        targetValue = if (pressed) HorrorBloodDark else HorrorPanelDark.copy(alpha = 0.88f),
        animationSpec = ManorMotion.colorTween,
        label = "fly_btn_bg"
    )
    val border by animateColorAsState(
        targetValue = if (pressed) HorrorBlood else HorrorTealBorderBright,
        animationSpec = ManorMotion.colorTween,
        label = "fly_btn_border"
    )
    Surface(
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.5.dp, border),
        modifier = modifier
            .size(52.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id
                    pressed = true
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onHoldChanged(true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) break
                        }
                    } finally {
                        pressed = false
                        onHoldChanged(false)
                    }
                }
            }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(icon, contentDescription = "Fly $label", tint = HorrorBlood, modifier = Modifier.size(20.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                color = HorrorTextWhite
            )
        }
    }
}
