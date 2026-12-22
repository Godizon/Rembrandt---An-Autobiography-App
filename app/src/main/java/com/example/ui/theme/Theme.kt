package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val RembrandtLightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = OnTerracottaContainer,
    secondary = OchreTextLight,
    onSecondary = Color.White,
    secondaryContainer = OchreContainer,
    onSecondaryContainer = OnOchreContainer,
    tertiary = SageAccent,
    onTertiary = Color.White,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = OnSageContainer,
    background = ParchmentBackground,
    onBackground = EspressoInk,
    surface = ElevatedPaper,
    onSurface = EspressoInk,
    surfaceVariant = VellumSurface,
    onSurfaceVariant = SepiaInkMuted,
    surfaceContainerLowest = ElevatedPaper,
    surfaceContainerLow = ParchmentBackground,
    surfaceContainer = VellumSurface,
    surfaceContainerHigh = ParchmentContainerHigh,
    outline = ParchmentBorderInteractive,
    outlineVariant = ParchmentHairline,
    error = CrimsonError,
    onError = Color.White,
    errorContainer = CrimsonContainer,
    onErrorContainer = OnCrimsonContainer
)

private val RembrandtDarkColorScheme = darkColorScheme(
    primary = StudioTerracotta,
    onPrimary = Color(0xFF3A1306),
    primaryContainer = StudioTerracottaContainer,
    onPrimaryContainer = Color(0xFFFFDBD0),
    secondary = StudioOchre,
    onSecondary = Color(0xFF2D1F04),
    secondaryContainer = StudioOchreContainer,
    onSecondaryContainer = Color(0xFFFFE5AF),
    tertiary = StudioSage,
    onTertiary = Color(0xFF0A2B17),
    tertiaryContainer = StudioSageContainer,
    onTertiaryContainer = Color(0xFFC5F2D4),
    background = StudioBackground,
    onBackground = WarmIvoryText,
    surface = StudioSurfaceLow,
    onSurface = WarmIvoryText,
    surfaceVariant = StudioSurface,
    onSurfaceVariant = WarmTaupeMuted,
    surfaceContainerLowest = StudioBackgroundLowest,
    surfaceContainerLow = StudioSurfaceLow,
    surfaceContainer = StudioSurface,
    surfaceContainerHigh = StudioSurfaceHigh,
    outline = StudioBorderInteractive,
    outlineVariant = StudioHairline,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

val RembrandtShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RembrandtTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) RembrandtDarkColorScheme else RembrandtLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = RembrandtTypography,
        shapes = RembrandtShapes,
        content = content
    )
}
