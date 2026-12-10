package com.nakibul.hassan.reelsblocker.core.designsystem.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

internal val DarkColors: ColorScheme =
    darkColorScheme(
        primary = BrandColors.Ember400,
        onPrimary = BrandColors.Ember950,
        primaryContainer = BrandColors.Ember900,
        onPrimaryContainer = BrandColors.Ember200,
        secondary = BrandColors.Ember300,
        onSecondary = BrandColors.Ember950,
        // Tonal buttons and chips: charcoal keys with orange glyphs, like the reference style.
        secondaryContainer = BrandColors.Ink700,
        onSecondaryContainer = BrandColors.Ember200,
        background = BrandColors.Ink950,
        onBackground = BrandColors.Ink100,
        surface = BrandColors.Ink950,
        onSurface = BrandColors.Ink100,
        surfaceVariant = BrandColors.Ink800,
        onSurfaceVariant = BrandColors.Ink200,
        surfaceContainerLowest = BrandColors.Ink950,
        surfaceContainerLow = BrandColors.Ink900,
        surfaceContainer = BrandColors.Ink850,
        surfaceContainerHigh = BrandColors.Ink800,
        surfaceContainerHighest = BrandColors.Ink700,
        outline = BrandColors.Ink400,
        outlineVariant = BrandColors.Ink700,
        error = DarkSemanticColors.danger,
        onError = BrandColors.Ink950,
        errorContainer = DarkSemanticColors.dangerContainer,
        onErrorContainer = DarkSemanticColors.onDangerContainer
    )

internal val LightColors: ColorScheme =
    lightColorScheme(
        primary = BrandColors.Ember700,
        onPrimary = BrandColors.White,
        primaryContainer = BrandColors.Ember100,
        onPrimaryContainer = BrandColors.Ember900,
        secondary = BrandColors.Ember700,
        onSecondary = BrandColors.White,
        secondaryContainer = BrandColors.Paper150,
        onSecondaryContainer = BrandColors.Ember900,
        background = BrandColors.Paper50,
        onBackground = BrandColors.Paper900,
        surface = BrandColors.Paper50,
        onSurface = BrandColors.Paper900,
        surfaceVariant = BrandColors.Paper100,
        onSurfaceVariant = BrandColors.Paper600,
        // Every container role is set so nothing falls back to Material's baseline colors.
        surfaceContainerLowest = BrandColors.White,
        surfaceContainerLow = BrandColors.White,
        surfaceContainer = BrandColors.Paper100,
        surfaceContainerHigh = BrandColors.Paper150,
        surfaceContainerHighest = BrandColors.Paper200,
        outline = BrandColors.Ink400,
        outlineVariant = BrandColors.Paper200,
        error = LightSemanticColors.danger,
        onError = BrandColors.White,
        errorContainer = LightSemanticColors.dangerContainer,
        onErrorContainer = LightSemanticColors.onDangerContainer
    )

val LocalSpacing = staticCompositionLocalOf { Spacing() }
val LocalElevation = staticCompositionLocalOf { Elevation() }
val LocalMotion = staticCompositionLocalOf { Motion() }
val LocalSemanticColors = staticCompositionLocalOf { DarkSemanticColors }

/** True when glass surfaces must be drawn solid (user setting, ADR-042). */
val LocalReduceTransparency = staticCompositionLocalOf { false }

/**
 * App theme. Dark-first brand palette by default; [dynamicColor] (Android 12+) is an opt-in setting.
 * [reduceMotion] should be true when the user enables it in settings or the system animator scale is 0.
 */
@Composable
fun ReelsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    reduceMotion: Boolean = false,
    reduceTransparency: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme =
        when {
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }

            darkTheme -> DarkColors

            else -> LightColors
        }
    val semantic = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(
        LocalSpacing provides Spacing(),
        LocalElevation provides Elevation(),
        LocalMotion provides Motion(reduced = reduceMotion),
        LocalSemanticColors provides semantic,
        LocalReduceTransparency provides reduceTransparency
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ReelsTypography,
            shapes = ReelsShapes,
            content = content
        )
    }
}

/** Accessors for brand tokens, mirroring `MaterialTheme.colorScheme` style. */
object ReelsTokens {
    val spacing: Spacing
        @Composable @ReadOnlyComposable
        get() = LocalSpacing.current

    val elevation: Elevation
        @Composable @ReadOnlyComposable
        get() = LocalElevation.current

    val motion: Motion
        @Composable @ReadOnlyComposable
        get() = LocalMotion.current

    val semanticColors: SemanticColors
        @Composable @ReadOnlyComposable
        get() = LocalSemanticColors.current
}
