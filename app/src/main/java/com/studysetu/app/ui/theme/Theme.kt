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
val LocalStudyGridLineColor = staticCompositionLocalOf { BlueprintLightGridLine }

private val LightColorScheme = lightColorScheme(
    primary = BlueprintLightAccent,
    onPrimary = BlueprintLightOnAccent,
    primaryContainer = BlueprintLightAccentContainer,
    onPrimaryContainer = BlueprintLightOnAccentContainer,
    secondary = BlueprintLightSecondary,
    onSecondary = BlueprintLightOnSecondary,
    secondaryContainer = BlueprintLightSecondaryContainer,
    onSecondaryContainer = BlueprintLightOnSecondaryContainer,
    tertiary = BlueprintLightTertiary,
    onTertiary = BlueprintLightOnTertiary,
    tertiaryContainer = BlueprintLightTertiaryContainer,
    onTertiaryContainer = BlueprintLightOnTertiaryContainer,
    background = BlueprintLightBackground,
    onBackground = BlueprintLightText,
    surface = BlueprintLightSurface,
    onSurface = BlueprintLightText,
    surfaceVariant = BlueprintLightSurfaceVariant,
    onSurfaceVariant = BlueprintLightTextSecondary,
    surfaceContainerLowest = BlueprintLightSurface,
    surfaceContainerLow = Color(0xFFF8FBFF),
    surfaceContainer = BlueprintLightSurface,
    surfaceContainerHigh = BlueprintLightSurface,
    surfaceContainerHighest = BlueprintLightSurfaceVariant,
    outline = BlueprintLightBorder,
    outlineVariant = BlueprintLightBorder,
    error = StatusDanger,
    errorContainer = StatusDangerContainer
)

private val DarkColorScheme = darkColorScheme(
    primary = BlueprintDarkAccent,
    onPrimary = BlueprintDarkOnAccent,
    primaryContainer = BlueprintDarkAccentContainer,
    onPrimaryContainer = BlueprintDarkOnAccentContainer,
    secondary = BlueprintDarkSecondary,
    onSecondary = BlueprintDarkOnSecondary,
    secondaryContainer = BlueprintDarkSecondaryContainer,
    onSecondaryContainer = BlueprintDarkOnSecondaryContainer,
    tertiary = BlueprintDarkTertiary,
    onTertiary = BlueprintDarkOnTertiary,
    tertiaryContainer = BlueprintDarkTertiaryContainer,
    onTertiaryContainer = BlueprintDarkOnTertiaryContainer,
    background = BlueprintDarkBackground,
    onBackground = BlueprintDarkText,
    surface = BlueprintDarkSurface,
    onSurface = BlueprintDarkText,
    surfaceVariant = BlueprintDarkSurfaceVariant,
    onSurfaceVariant = BlueprintDarkTextSecondary,
    surfaceContainerLowest = Color(0xFF071736),
    surfaceContainerLow = Color(0xFF0B2350),
    surfaceContainer = BlueprintDarkSurface,
    surfaceContainerHigh = BlueprintDarkSurface,
    surfaceContainerHighest = BlueprintDarkSurfaceVariant,
    outline = BlueprintDarkBorder,
    outlineVariant = BlueprintDarkBorder,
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
    val gridLineColor = if (darkTheme) BlueprintDarkGridLine else BlueprintLightGridLine

    CompositionLocalProvider(
        LocalStudySemanticColors provides semanticColors,
        LocalStudyDarkTheme provides darkTheme,
        LocalStudyGridLineColor provides gridLineColor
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
    val gridLineColor: Color
        @Composable get() = LocalStudyGridLineColor.current
}
