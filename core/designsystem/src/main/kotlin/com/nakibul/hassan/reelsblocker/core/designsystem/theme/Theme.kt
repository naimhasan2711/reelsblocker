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
        primary = BrandColors.Violet300,
        onPrimary = BrandColors.Navy950,
        primaryContainer = BrandColors.Violet800,
        onPrimaryContainer = BrandColors.Violet200,
        secondary = BrandColors.Teal300,
        onSecondary = BrandColors.Navy950,
        // Tonal buttons and chips use secondaryContainer: keep them in the violet family, teal stays an accent.
        secondaryContainer = BrandColors.Navy700,
        onSecondaryContainer = BrandColors.Violet200,
        background = BrandColors.Navy950,
        onBackground = BrandColors.Navy100,
        surface = BrandColors.Navy950,
        onSurface = BrandColors.Navy100,
        surfaceVariant = BrandColors.Navy800,
        onSurfaceVariant = BrandColors.Slate400,
        surfaceContainerLowest = BrandColors.Navy950,
        surfaceContainerLow = BrandColors.Navy900,
        surfaceContainer = BrandColors.Navy900,
        surfaceContainerHigh = BrandColors.Navy800,
        surfaceContainerHighest = BrandColors.Navy700,
        outline = BrandColors.Slate600,
        outlineVariant = BrandColors.Navy700,
        error = DarkSemanticColors.danger,
        onError = BrandColors.Navy950,
        errorContainer = DarkSemanticColors.dangerContainer,
        onErrorContainer = DarkSemanticColors.onDangerContainer
    )

internal val LightColors: ColorScheme =
    lightColorScheme(
        primary = BrandColors.Violet600,
        onPrimary = BrandColors.White,
        primaryContainer = BrandColors.Violet200,
        onPrimaryContainer = BrandColors.Violet800,
        secondary = BrandColors.Teal700,
        onSecondary = BrandColors.White,
        secondaryContainer = BrandColors.Navy150,
        onSecondaryContainer = BrandColors.Violet800,
        background = BrandColors.Navy50,
        onBackground = BrandColors.Navy900,
        surface = BrandColors.Navy50,
        onSurface = BrandColors.Navy900,
        surfaceVariant = BrandColors.Navy100,
        onSurfaceVariant = BrandColors.Slate600,
        // Without these, Material falls back to its baseline lavender and cards drift off-brand.
        surfaceContainerLowest = BrandColors.White,
        surfaceContainerLow = BrandColors.White,
        surfaceContainer = BrandColors.Navy75,
        surfaceContainerHigh = BrandColors.Navy100,
        surfaceContainerHighest = BrandColors.Navy150,
        outline = BrandColors.Slate400,
        outlineVariant = BrandColors.Navy150,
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
