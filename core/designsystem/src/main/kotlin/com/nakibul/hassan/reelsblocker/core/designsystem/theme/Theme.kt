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
        secondaryContainer = BrandColors.Teal700,
        onSecondaryContainer = BrandColors.Teal200,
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
        outline = BrandColors.Slate600
    )

internal val LightColors: ColorScheme =
    lightColorScheme(
        primary = BrandColors.Violet600,
        onPrimary = BrandColors.White,
        primaryContainer = BrandColors.Violet200,
        onPrimaryContainer = BrandColors.Violet800,
        secondary = BrandColors.Teal700,
        onSecondary = BrandColors.White,
        secondaryContainer = BrandColors.Teal200,
        onSecondaryContainer = BrandColors.Navy900,
        background = BrandColors.Navy50,
        onBackground = BrandColors.Navy900,
        surface = BrandColors.Navy50,
        onSurface = BrandColors.Navy900,
        surfaceVariant = BrandColors.Navy100,
        onSurfaceVariant = BrandColors.Slate600,
        outline = BrandColors.Slate400
    )

val LocalSpacing = staticCompositionLocalOf { Spacing() }
val LocalElevation = staticCompositionLocalOf { Elevation() }
val LocalMotion = staticCompositionLocalOf { Motion() }
val LocalSemanticColors = staticCompositionLocalOf { DarkSemanticColors }

/**
 * App theme. Dark-first brand palette by default; [dynamicColor] (Android 12+) is an opt-in setting.
 * [reduceMotion] should be true when the user enables it in settings or the system animator scale is 0.
 */
@Composable
fun ReelsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    reduceMotion: Boolean = false,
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
        LocalSemanticColors provides semantic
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
