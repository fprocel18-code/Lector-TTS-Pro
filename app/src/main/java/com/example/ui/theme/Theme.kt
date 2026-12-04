package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class StudioExtendedColors(
    val isLight: Boolean,
    val cardBorder: Color,
    val success: Color,
    val successContainer: Color,
    val pauseAmber: Color,
    val pauseContainer: Color,
    val dialoguePurple: Color,
    val dialogueContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val subtleSurface: Color
)

val LocalStudioColors = staticCompositionLocalOf {
    StudioExtendedColors(
        isLight = false,
        cardBorder = DarkSurfaceBorder,
        success = EmeraldSuccess,
        successContainer = Color(0xFF064E3B),
        pauseAmber = AmberPause,
        pauseContainer = Color(0xFF451A03),
        dialoguePurple = PurpleDialogueDark,
        dialogueContainer = Color(0xFF3B0764),
        danger = RoseError,
        dangerContainer = Color(0xFF4C0519),
        subtleSurface = Color(0xFF0B1120)
    )
}

private val DarkColors = darkColorScheme(
    primary = SkyPrimaryDark,
    onPrimary = Color(0xFF020617),
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = IndigoSecondaryDark,
    onSecondary = Color(0xFF020617),
    secondaryContainer = Color(0xFF1E1B4B),
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = PurpleDialogueDark,
    onTertiary = Color(0xFF020617),
    tertiaryContainer = Color(0xFF3B0764),
    onTertiaryContainer = Color(0xFFF3E8FF),
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkSurfaceBorder,
    error = RoseError,
    onError = Color.White
)

private val LightColors = lightColorScheme(
    primary = SkyPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = IndigoSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = Color(0xFF1E1B4B),
    tertiary = PurpleDialogueLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF3E8FF),
    onTertiaryContainer = Color(0xFF3B0764),
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightSurfaceBorder,
    error = Color(0xFFE11D48),
    onError = Color.White
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun LectorTtsTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val extended = if (darkTheme) {
        StudioExtendedColors(
            isLight = false,
            cardBorder = DarkSurfaceBorder.copy(alpha = 0.7f),
            success = EmeraldSuccess,
            successContainer = Color(0xFF064E3B).copy(alpha = 0.65f),
            pauseAmber = AmberPause,
            pauseContainer = Color(0xFF78350F).copy(alpha = 0.4f),
            dialoguePurple = PurpleDialogueDark,
            dialogueContainer = Color(0xFF3B0764).copy(alpha = 0.45f),
            danger = RoseError,
            dangerContainer = Color(0xFF4C0519).copy(alpha = 0.55f),
            subtleSurface = Color(0xFF0B1120)
        )
    } else {
        StudioExtendedColors(
            isLight = true,
            cardBorder = LightSurfaceBorder,
            success = Color(0xFF059669),
            successContainer = Color(0xFFD1FAE5),
            pauseAmber = Color(0xFFD97706),
            pauseContainer = Color(0xFFFEF3C7),
            dialoguePurple = PurpleDialogueLight,
            dialogueContainer = Color(0xFFF3E8FF),
            danger = Color(0xFFE11D48),
            dangerContainer = Color(0xFFFFE4E6),
            subtleSurface = Color(0xFFF8FAFC)
        )
    }

    CompositionLocalProvider(LocalStudioColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
