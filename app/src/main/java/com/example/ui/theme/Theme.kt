package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = LavenderPrimary,
    onPrimary = OnLavenderPrimary,
    primaryContainer = LavenderAccent,
    onPrimaryContainer = OnLavenderAccent,
    secondary = LavenderSecondary,
    onSecondary = OnLavenderSecondary,
    secondaryContainer = LavenderSecondaryContainer,
    onSecondaryContainer = OnLavenderSecondaryContainer,
    tertiary = LavenderTertiary,
    onTertiary = OnLavenderTertiary,
    tertiaryContainer = LavenderTertiaryContainer,
    onTertiaryContainer = OnLavenderTertiaryContainer,
    background = LavenderBackground,
    onBackground = LavenderOnBackground,
    surface = LavenderSurface,
    onSurface = LavenderOnBackground,
    surfaceVariant = LavenderSurfaceVariant,
    onSurfaceVariant = LavenderOnSurfaceVariant,
    outline = LavenderOutline,
    error = Color(0xFFBA1A1A),
    onError = Color.White,
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkLavenderPrimary,
    onPrimary = DarkOnLavenderPrimary,
    primaryContainer = DarkLavenderContainer,
    onPrimaryContainer = DarkOnLavenderContainer,
    secondary = DarkLavenderSecondary,
    onSecondary = DarkOnLavenderSecondary,
    secondaryContainer = DarkLavenderSecondaryContainer,
    onSecondaryContainer = DarkOnLavenderSecondaryContainer,
    tertiary = DarkLavenderTertiary,
    onTertiary = DarkOnLavenderTertiary,
    tertiaryContainer = DarkLavenderTertiaryContainer,
    onTertiaryContainer = DarkOnLavenderTertiaryContainer,
    background = DarkPlumBackground,
    onBackground = LightInkOnPlum,
    surface = DarkPlumSurface,
    onSurface = LightInkOnPlum,
    surfaceVariant = DarkPlumSurfaceVariant,
    onSurfaceVariant = MutedInkOnPlum,
    outline = DarkPlumOutline,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TawasulTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
