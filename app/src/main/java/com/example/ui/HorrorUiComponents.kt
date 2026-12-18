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
    borderColor: Color = OxidizedIronBorder,
    showRivets: Boolean = true,
    cornerRadius: Dp = 14.dp,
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
                            ManorSurface.copy(alpha = 0.96f),
                            ManorCharcoal.copy(alpha = 0.96f),
                            Color(0xFF120D0C).copy(alpha = 0.97f)
                        )
                    )
                )
                val stripeCount = 10
                for (i in 0 until stripeCount) {
                    val y = (size.height / stripeCount) * i + 3f
                    drawLine(
                        color = if (i % 2 == 0) OxidizedIronHighlight.copy(alpha = 0.08f) else ManorVoid.copy(alpha = 0.28f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.2f
                    )
                }
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(BloodRust.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(0f, 0f),
                        radius = size.maxDimension * 0.55f
                    )
                )
                val inset = 4.dp.toPx()
                val innerRadius = (cornerRadius - 3.dp).coerceAtLeast(4.dp).toPx()
                drawRoundRect(
                    color = borderColor.copy(alpha = 0.42f),
                    topLeft = Offset(inset, inset),
                    size = Size(
                        (size.width - inset * 2f).coerceAtLeast(0f),
                        (size.height - inset * 2f).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius(innerRadius, innerRadius),
                    style = Stroke(width = 1.dp.toPx())
                )
                if (showRivets && size.width > 56f && size.height > 56f) {
                    val rOffset = 11.dp.toPx()
                    val rivetRadius = 2.4.dp.toPx()
                    val corners = listOf(
                        Offset(rOffset, rOffset),
                        Offset(size.width - rOffset, rOffset),
                        Offset(rOffset, size.height - rOffset),
                        Offset(size.width - rOffset, size.height - rOffset)
                    )
                    for (c in corners) {
                        drawCircle(ManorVoid.copy(alpha = 0.85f), radius = rivetRadius + 1f, center = c + Offset(0.8f, 0.8f))
                        drawCircle(RivetBronze.copy(alpha = 0.88f), radius = rivetRadius, center = c)
                        drawCircle(AmberGlow.copy(alpha = 0.45f), radius = rivetRadius * 0.45f, center = c - Offset(0.7f, 0.7f))
                    }
                }
            }
            .border(1.5.dp, borderColor, shape),
        content = content
    )
}

@Composable
fun WornParchmentPanel(
    modifier: Modifier = Modifier,
    showCornerTacks: Boolean = true,
    cornerRadius: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            AgedParchmentLight,
                            AgedParchment,
                            ScorchedVellum
                        ),
                        center = Offset(size.width * 0.46f, size.height * 0.42f),
                        radius = size.maxDimension * 0.78f
                    )
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ParchmentBurnEdge.copy(alpha = 0.28f),
                            Color.Transparent,
                            Color.Transparent,
                            ParchmentBurnEdge.copy(alpha = 0.34f)
                        )
                    )
                )
                val lineSpacing = 22.dp.toPx()
                var y = 26.dp.toPx()
                while (y < size.height - 16.dp.toPx()) {
                    drawLine(
                        color = InkCharcoal.copy(alpha = 0.065f),
                        start = Offset(12.dp.toPx(), y),
                        end = Offset(size.width - 12.dp.toPx(), y),
                        strokeWidth = 1f
                    )
                    y += lineSpacing
                }
                val inset = 5.dp.toPx()
                val innerRadius = (cornerRadius - 3.dp).coerceAtLeast(4.dp).toPx()
                drawRoundRect(
                    color = ParchmentBurnEdge.copy(alpha = 0.55f),
                    topLeft = Offset(inset, inset),
                    size = Size(
                        (size.width - inset * 2f).coerceAtLeast(0f),
                        (size.height - inset * 2f).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius(innerRadius, innerRadius),
                    style = Stroke(width = 1.dp.toPx())
                )
                if (showCornerTacks && size.width > 56f && size.height > 56f) {
                    val tOff = 12.dp.toPx()
                    val r = 2.6.dp.toPx()
                    listOf(
                        Offset(tOff, tOff),
                        Offset(size.width - tOff, tOff),
                        Offset(tOff, size.height - tOff),
                        Offset(size.width - tOff, size.height - tOff)
                    ).forEach { pt ->
                        drawCircle(InkCharcoal.copy(alpha = 0.55f), radius = r + 1f, center = pt + Offset(0.8f, 0.8f))
                        drawCircle(OxidizedIronBorder, radius = r, center = pt)
                    }
                }
            }
            .border(1.8.dp, ParchmentBurnEdge, shape),
        content = content
    )
}

@Composable
fun ForgedActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = WaxSealCrimson,
    borderColor: Color = RivetBronze,
    contentColor: Color = BoneParchment,
    minHeight: Dp = 48.dp,
    cornerRadius: Dp = 12.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val shape: Shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale = rememberTactileScale(interactionSource, pressedScale = 0.935f)
    val animContainer by animateColorAsState(containerColor, ManorMotion.colorTween, label = "btn_bg")
    val animBorder by animateColorAsState(borderColor, ManorMotion.colorTween, label = "btn_border")
    val animContent by animateColorAsState(contentColor, ManorMotion.colorTween, label = "btn_fg")
    val pressHighlight by animateFloatAsState(
        targetValue = if (isPressed) 0.20f else 0.11f,
        animationSpec = tween(120),
        label = "btn_sheen"
    )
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
        border = BorderStroke(1.3.dp, animBorder),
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
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = pressHighlight),
                                Color.Transparent,
                                ManorVoid.copy(alpha = 0.28f)
                            )
                        )
                    )
                    val inset = 3.dp.toPx()
                    val innerR = (cornerRadius - 2.dp).coerceAtLeast(4.dp).toPx()
                    drawRoundRect(
                        color = animBorder.copy(alpha = 0.35f),
                        topLeft = Offset(inset, inset),
                        size = Size(
                            (size.width - inset * 2f).coerceAtLeast(0f),
                            (size.height - inset * 2f).coerceAtLeast(0f)
                        ),
                        cornerRadius = CornerRadius(innerR, innerR),
                        style = Stroke(width = 0.8.dp.toPx())
                    )
                }
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun WaxSealStamp(
    text: String,
    modifier: Modifier = Modifier,
    sealColor: Color = WaxSealCrimson,
    borderColor: Color = RivetBronze,
    textColor: Color = BoneParchment
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = sealColor.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = textColor,
            letterSpacing = 1.3.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ParchmentDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = ParchmentBurnEdge.copy(alpha = 0.42f)
    )
}
