package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ChronoDarkColorScheme = darkColorScheme(
    primary = SunGold,
    onPrimary = Color(0xFF1E1303),
    primaryContainer = Color(0xFF3E2909),
    onPrimaryContainer = Color(0xFFFFDDB0),
    secondary = SkyCyan,
    onSecondary = Color(0xFF052136),
    secondaryContainer = Color(0xFF10344E),
    onSecondaryContainer = Color(0xFFCBEBFF),
    tertiary = TwilightViolet,
    onTertiary = Color(0xFF1E1233),
    background = NightVoid,
    onBackground = TextPrimary,
    surface = NightSurface,
    onSurface = TextPrimary,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = NightOutline,
    error = ErrorCoral,
    onError = Color(0xFF2B0909),
)

private val ChronoShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun ChronoWallTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = ChronoDarkColorScheme,
        typography = ChronoTypography,
        shapes = ChronoShapes,
        content = content,
    )
}
