package com.studysetu.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class StudySemanticColors(
    val good: Color,
    val goodContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color
)

private val LightSemanticColors = StudySemanticColors(
    good = StatusGood,
    goodContainer = StatusGoodContainer,
    warning = StatusWarning,
    warningContainer = StatusWarningContainer,
    danger = StatusDanger,
    dangerContainer = StatusDangerContainer
)

private val DarkSemanticColors = StudySemanticColors(
    good = StatusGoodDark,
    goodContainer = StatusGoodContainerDark,
    warning = StatusWarningDark,
    warningContainer = StatusWarningContainerDark,
    danger = StatusDangerDark,
    dangerContainer = StatusDangerContainerDark
)

val LocalStudySemanticColors = staticCompositionLocalOf { LightSemanticColors }
val LocalStudyDarkTheme = staticCompositionLocalOf { false }

private val LightColorScheme = lightColorScheme(
    primary = TealPrimary,
    onPrimary = TealOnPrimary,
    primaryContainer = TealPrimaryContainer,
    onPrimaryContainer = TealOnPrimaryContainer,
    secondary = NeutralSecondary,
    onSecondary = NeutralOnSecondary,
    secondaryContainer = NeutralSecondaryContainer,
    onSecondaryContainer = NeutralOnSecondaryContainer,
    tertiary = NeutralTertiary,
    onTertiary = NeutralOnTertiary,
    tertiaryContainer = NeutralTertiaryContainer,
    onTertiaryContainer = NeutralOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = Color(0xFFFAFBFB),
    surfaceContainer = Color(0xFFF1F4F3),
    surfaceContainerHigh = Color(0xFFEAEFED),
    surfaceContainerHighest = Color(0xFFE2E8E6),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = StatusDanger,
    errorContainer = StatusDangerContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkTealPrimary,
    onPrimary = DarkTealOnPrimary,
    primaryContainer = DarkTealPrimaryContainer,
    onPrimaryContainer = DarkTealOnPrimaryContainer,
    secondary = DarkNeutralSecondary,
    onSecondary = DarkNeutralOnSecondary,
    secondaryContainer = DarkNeutralSecondaryContainer,
    onSecondaryContainer = DarkNeutralOnSecondaryContainer,
    tertiary = DarkNeutralTertiary,
    onTertiary = DarkNeutralOnTertiary,
    tertiaryContainer = DarkNeutralTertiaryContainer,
    onTertiaryContainer = DarkNeutralOnTertiaryContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF0C1111),
    surfaceContainerLow = Color(0xFF131A1A),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = Color(0xFF1C2524),
    surfaceContainerHighest = Color(0xFF232E2D),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = StatusDangerDark,
    errorContainer = StatusDangerContainerDark
)

@Composable
fun StudySetuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(
        LocalStudySemanticColors provides semanticColors,
        LocalStudyDarkTheme provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StudySetuTypography,
            shapes = StudySetuShapes,
            content = content
        )
    }
}

object StudyTheme {
    val semanticColors: StudySemanticColors
        @Composable get() = LocalStudySemanticColors.current
    val isDarkTheme: Boolean
        @Composable get() = LocalStudyDarkTheme.current
}
