package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AgedParchment
import com.example.ui.theme.AgedParchmentLight
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BloodRust
import com.example.ui.theme.BoneParchment
import com.example.ui.theme.InkCharcoal
import com.example.ui.theme.ManorCharcoal
import com.example.ui.theme.ManorSurface
import com.example.ui.theme.ManorVoid
import com.example.ui.theme.OxidizedIronBorder
import com.example.ui.theme.OxidizedIronHighlight
import com.example.ui.theme.ParchmentBurnEdge
import com.example.ui.theme.RivetBronze
import com.example.ui.theme.ScorchedVellum
import com.example.ui.theme.WaxSealCrimson

object ManorMotion {
    const val SCRIM_ENTER_MS = 165
    const val SCRIM_EXIT_MS = 140
    const val QUICK_MS = 175

    val modalPanelScaleSpec = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = 620f
    )
    val modalPanelSlideSpec = spring<IntOffset>(
        dampingRatio = 0.76f,
        stiffness = 580f
    )
    val tactilePressSpec = spring<Float>(
        dampingRatio = 0.56f,
        stiffness = 720f
    )
    val colorTween = tween<Color>(durationMillis = 170, easing = FastOutSlowInEasing)

    val scrimEnter: EnterTransition = fadeIn(tween(SCRIM_ENTER_MS, easing = FastOutSlowInEasing))
    val scrimExit: ExitTransition = fadeOut(tween(SCRIM_EXIT_MS, easing = FastOutSlowInEasing))

    val dialogCardEnter: EnterTransition =
        fadeIn(tween(150, easing = FastOutSlowInEasing)) +
            scaleIn(initialScale = 0.89f, animationSpec = modalPanelScaleSpec) +
            slideInVertically(animationSpec = modalPanelSlideSpec) { it / 16 }

    val dialogCardExit: ExitTransition =
        fadeOut(tween(130, easing = FastOutSlowInEasing)) +
            scaleOut(targetScale = 0.93f, animationSpec = tween(140, easing = FastOutSlowInEasing)) +
            slideOutVertically(animationSpec = tween(140, easing = FastOutSlowInEasing)) { it / 20 }

    val popoverEnter: EnterTransition =
        fadeIn(tween(160, easing = FastOutSlowInEasing)) +
            scaleIn(
                initialScale = 0.86f,
                transformOrigin = TransformOrigin(0.92f, 0.04f),
                animationSpec = modalPanelScaleSpec
            )

    val popoverExit: ExitTransition =
        fadeOut(tween(130, easing = FastOutSlowInEasing)) +
            scaleOut(
                targetScale = 0.90f,
                transformOrigin = TransformOrigin(0.92f, 0.04f),
                animationSpec = tween(140, easing = FastOutSlowInEasing)
            )
}

@Composable
fun rememberTactileScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.925f
): Float {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = ManorMotion.tactilePressSpec,
        label = "tactile_press_scale"
    )
    return scale
}

@Composable
fun TactileIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pressedScale: Float = 0.86f,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberTactileScale(interactionSource, pressedScale = pressedScale)
    val haptics = LocalHapticFeedback.current
    IconButton(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        content = content
    )
}

fun Modifier.tactileSpringClickable(
    pressedScale: Float = 0.935f,
    enableHaptics: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val scale = rememberTactileScale(interactionSource, pressedScale)
    val haptics = LocalHapticFeedback.current
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = ripple()
        ) {
            if (enableHaptics) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onClick()
        }
}

@Composable
fun RustedIronPanel(
    modifier: Modifier = Modifier,
    borderColor: Color = com.example.ui.theme.HorrorTealBorderBright,
    showRivets: Boolean = false,
    cornerRadius: Dp = 5.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            com.example.ui.theme.HorrorPanelSurface.copy(alpha = 0.96f),
                            com.example.ui.theme.HorrorPanelDark.copy(alpha = 0.97f),
                            com.example.ui.theme.HorrorVoid.copy(alpha = 0.98f)
                        )
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            com.example.ui.theme.HorrorTealMist.copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, 0f),
                        radius = size.maxDimension * 0.65f
                    )
                )
                // Thin crimson top accent hairline
                drawRect(
                    brush = Brush.horizontalGradient(
                        0.00f to Color.Transparent,
                        0.20f to com.example.ui.theme.HorrorBloodDim.copy(alpha = 0.65f),
                        0.50f to com.example.ui.theme.HorrorBlood.copy(alpha = 0.85f),
                        0.80f to com.example.ui.theme.HorrorBloodDim.copy(alpha = 0.65f),
                        1.00f to Color.Transparent
                    ),
                    topLeft = Offset.Zero,
                    size = Size(size.width, 1.8.dp.toPx())
                )
            }
            .border(1.dp, borderColor.copy(alpha = 0.68f), shape),
        content = content
    )
}

@Composable
fun WornParchmentPanel(
    modifier: Modifier = Modifier,
    showCornerTacks: Boolean = false,
    cornerRadius: Dp = 5.dp,
    content: @Composable BoxScope.() -> Unit
) {
    RustedIronPanel(
        modifier = modifier,
        borderColor = com.example.ui.theme.HorrorTealBorderBright,
        showRivets = false,
        cornerRadius = cornerRadius,
        content = content
    )
}

@Composable
fun ForgedActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = com.example.ui.theme.HorrorBloodDark.copy(alpha = 0.82f),
    borderColor: Color = com.example.ui.theme.HorrorBlood,
    contentColor: Color = com.example.ui.theme.HorrorTextWhite,
    minHeight: Dp = 48.dp,
    cornerRadius: Dp = 3.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale = rememberTactileScale(interactionSource, pressedScale = 0.95f)
    val animContainer by animateColorAsState(
        targetValue = if (isPressed) com.example.ui.theme.HorrorBlood.copy(alpha = 0.88f) else containerColor,
        animationSpec = ManorMotion.colorTween,
        label = "btn_bg"
    )
    val animBorder by animateColorAsState(borderColor, ManorMotion.colorTween, label = "btn_border")
    val animContent by animateColorAsState(contentColor, ManorMotion.colorTween, label = "btn_fg")
    val haptics = LocalHapticFeedback.current

    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        shape = shape,
        color = animContainer,
        contentColor = animContent,
        border = BorderStroke(1.dp, animBorder.copy(alpha = 0.85f)),
        modifier = modifier
            .heightIn(min = minHeight)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun WaxSealStamp(
    text: String,
    modifier: Modifier = Modifier,
    sealColor: Color = com.example.ui.theme.HorrorBloodDark.copy(alpha = 0.72f),
    borderColor: Color = com.example.ui.theme.HorrorBlood.copy(alpha = 0.85f),
    textColor: Color = com.example.ui.theme.HorrorTextWhite
) {
    Surface(
        shape = RoundedCornerShape(3.dp),
        color = sealColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = com.example.ui.theme.BarlowCondensedFontFamily,
                fontStyle = androidx.compose.ui.text.font.FontStyle.Normal,
                fontSize = 11.5.sp
            ),
            color = textColor,
            letterSpacing = 2.4.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun ParchmentDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = com.example.ui.theme.HorrorTealBorder.copy(alpha = 0.65f)
    )
}
