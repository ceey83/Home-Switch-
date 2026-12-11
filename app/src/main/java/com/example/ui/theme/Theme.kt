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

private val DarkColorScheme = darkColorScheme(
    primary = WarmAmber,
    onPrimary = WarmAmberDark,
    primaryContainer = WarmAmberContainer,
    onPrimaryContainer = WarmAmberLight,
    secondary = TealPulse,
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = TealContainer,
    onSecondaryContainer = TealOnContainer,
    tertiary = CoralAlert,
    onTertiary = Color(0xFF4C0519),
    tertiaryContainer = CoralContainer,
    onTertiaryContainer = CoralOnContainer,
    background = SlateNight,
    onBackground = CrispIvory,
    surface = SlateSurface,
    onSurface = CrispIvory,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceHigh,
    surfaceContainerHigh = SlateSurfaceHighest,
    outline = SlateOutline,
    outlineVariant = SlateOutlineSubtle,
    error = CoralAlert,
    onError = Color(0xFF4C0519),
    errorContainer = CoralContainer,
    onErrorContainer = CoralOnContainer
)

private val LightColorScheme = lightColorScheme(
    primary = AmberPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = AmberContainerLight,
    onPrimaryContainer = AmberOnContainerLight,
    secondary = TealSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = TealContainerLight,
    onSecondaryContainer = TealOnContainerLight,
    tertiary = CoralErrorLight,
    onTertiary = Color.White,
    tertiaryContainer = CoralContainerLight,
    onTertiaryContainer = Color(0xFF881337),
    background = AlabasterBg,
    onBackground = DeepInk,
    surface = PorcelainSurface,
    onSurface = DeepInk,
    surfaceVariant = SoftMistSurface,
    onSurfaceVariant = CoolGrey,
    surfaceContainerLow = PorcelainSurface,
    surfaceContainer = SoftMistSurface,
    surfaceContainerHigh = SoftMistHigh,
    outline = LightOutline,
    outlineVariant = SoftMistHigh,
    error = CoralErrorLight,
    onError = Color.White,
    errorContainer = CoralContainerLight,
    onErrorContainer = Color(0xFF881337)
)

val HomeSwitchShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun HomeSwitchTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = HomeSwitchTypography,
        shapes = HomeSwitchShapes,
        content = content
    )
}
