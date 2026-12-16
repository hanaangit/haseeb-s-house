package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ManorShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

private val ManorColorScheme = darkColorScheme(
    primary = AmberLantern,
    onPrimary = ManorVoid,
    primaryContainer = BloodRust,
    onPrimaryContainer = BoneParchment,
    secondary = BloodRustBright,
    onSecondary = BoneParchment,
    secondaryContainer = ManorSurfaceElevated,
    onSecondaryContainer = AmberGlow,
    tertiary = EscapeEmerald,
    onTertiary = ManorVoid,
    background = ManorVoid,
    onBackground = BoneParchment,
    surface = ManorCharcoal,
    onSurface = BoneParchment,
    surfaceVariant = ManorSurface,
    onSurfaceVariant = AshGray,
    outline = MutedSlate,
    error = WarningCrimson,
    onError = BoneParchment
)

@Composable
fun HaseebHouseTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ManorColorScheme,
        typography = Typography,
        shapes = ManorShapes,
        content = content
    )
}
