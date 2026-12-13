package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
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

@Composable
fun RustedIronPanel(
    modifier: Modifier = Modifier,
    borderColor: Color = OxidizedIronBorder,
    showRivets: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                // Oxidized dark iron base gradient
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ManorSurface.copy(alpha = 0.96f),
                            ManorCharcoal.copy(alpha = 0.96f),
                            Color(0xFF120D0C).copy(alpha = 0.97f)
                        )
                    )
                )
                // Subtle brushed horizontal wear grain & rust patches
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
                // Warm rust corrosion vignette in top-left & bottom-right corners
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(BloodRust.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(0f, 0f),
                        radius = size.maxDimension * 0.55f
                    )
                )
                // Inner beveled wrought-iron hairline
                val inset = 4.dp.toPx()
                drawRect(
                    color = borderColor.copy(alpha = 0.45f),
                    topLeft = Offset(inset, inset),
                    size = Size(
                        (size.width - inset * 2f).coerceAtLeast(0f),
                        (size.height - inset * 2f).coerceAtLeast(0f)
                    ),
                    style = Stroke(width = 1.dp.toPx())
                )
                if (showRivets && size.width > 40f && size.height > 40f) {
                    val rOffset = 8.dp.toPx()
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
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                // Aged vellum gradient from cream highlight to tea-stained sepia edges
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
                // Scorched burn vignette around perimeter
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
                // Faint horizontal manuscript ruling lines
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
                // Inner sepia ink framing line
                val inset = 5.dp.toPx()
                drawRect(
                    color = ParchmentBurnEdge.copy(alpha = 0.55f),
                    topLeft = Offset(inset, inset),
                    size = Size(
                        (size.width - inset * 2f).coerceAtLeast(0f),
                        (size.height - inset * 2f).coerceAtLeast(0f)
                    ),
                    style = Stroke(width = 1.dp.toPx())
                )
                if (showCornerTacks && size.width > 48f && size.height > 48f) {
                    val tOff = 10.dp.toPx()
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
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(4.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(1.3.dp, borderColor),
        modifier = modifier.heightIn(min = minHeight)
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
                                Color.White.copy(alpha = 0.09f),
                                Color.Transparent,
                                ManorVoid.copy(alpha = 0.28f)
                            )
                        )
                    )
                    val inset = 3.dp.toPx()
                    drawRect(
                        color = borderColor.copy(alpha = 0.35f),
                        topLeft = Offset(inset, inset),
                        size = Size(
                            (size.width - inset * 2f).coerceAtLeast(0f),
                            (size.height - inset * 2f).coerceAtLeast(0f)
                        ),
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
        shape = RoundedCornerShape(3.dp),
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
