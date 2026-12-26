package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ManorShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(3.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(6.dp),
    extraLarge = RoundedCornerShape(8.dp)
)

private val ManorColorScheme = darkColorScheme(
    primary = HorrorBlood,
    onPrimary = HorrorTextWhite,
    primaryContainer = HorrorBloodDark,
    onPrimaryContainer = HorrorTextWhite,
    secondary = HorrorTealBorderBright,
    onSecondary = HorrorTextWhite,
    secondaryContainer = HorrorPanelElevated,
    onSecondaryContainer = HorrorTextWhite,
    tertiary = HorrorSafeGreen,
    onTertiary = HorrorVoid,
    background = HorrorVoid,
    onBackground = HorrorTextWhite,
    surface = HorrorPanelDark,
    onSurface = HorrorTextWhite,
    surfaceVariant = HorrorPanelSurface,
    onSurfaceVariant = HorrorTextMuted,
    outline = HorrorTealBorder,
    error = HorrorBlood,
    onError = HorrorTextWhite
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
