package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ErgoLightColorScheme = lightColorScheme(
    primary = AegeanTeal,
    onPrimary = PaperWhite,
    primaryContainer = SeaGlassTint,
    onPrimaryContainer = AegeanTealDark,
    secondary = CoastalInk,
    onSecondary = PaperWhite,
    secondaryContainer = LinenTint,
    onSecondaryContainer = CoastalInk,
    tertiary = Terracotta,
    onTertiary = PaperWhite,
    tertiaryContainer = TerracottaTint,
    onTertiaryContainer = Terracotta,
    background = WarmIvory,
    onBackground = CoastalInk,
    surface = WarmIvory,
    onSurface = CoastalInk,
    surfaceVariant = LinenTint,
    onSurfaceVariant = MutedInk,
    surfaceContainerLowest = PaperWhite,
    surfaceContainerLow = WarmIvory,
    surfaceContainer = LinenTint,
    outline = StoneBorderStrong,
    outlineVariant = StoneBorder,
    error = Terracotta,
    onError = PaperWhite,
    errorContainer = TerracottaTint,
    onErrorContainer = Terracotta
)

private val ErgoDarkColorScheme = darkColorScheme(
    primary = LuminousTeal,
    onPrimary = CoastalNight,
    primaryContainer = LuminousTealContainer,
    onPrimaryContainer = IvoryText,
    secondary = IvoryText,
    onSecondary = CoastalNight,
    secondaryContainer = CoastalNightSurface,
    onSecondaryContainer = IvoryText,
    tertiary = ColorTokens.DarkTerracotta,
    onTertiary = CoastalNight,
    background = CoastalNight,
    onBackground = IvoryText,
    surface = CoastalNight,
    onSurface = IvoryText,
    surfaceVariant = CoastalNightSurface,
    onSurfaceVariant = MutedIvoryText,
    surfaceContainerLowest = CoastalNightSurface,
    surfaceContainerLow = CoastalNight,
    surfaceContainer = CoastalNightSurface,
    outline = CoastalNightBorder,
    outlineVariant = CoastalNightBorder,
    error = ColorTokens.DarkTerracotta,
    onError = CoastalNight
)

private object ColorTokens {
    val DarkTerracotta = androidx.compose.ui.graphics.Color(0xFFE08B6E)
}

val ErgoShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(14.dp)
)

@Composable
fun ErgoTheme(
    darkTheme: Boolean = false, // Editorial warm-ivory light theme by default; respects system toggle if desired.
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme && isSystemInDarkTheme()) ErgoDarkColorScheme else ErgoLightColorScheme
    MaterialTheme(
        colorScheme = colors,
        typography = ErgoTypography,
        shapes = ErgoShapes,
        content = content
    )
}
