package com.nakibul.hassan.reelsblocker.core.ui

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The launcher icon of the first installed app among [packages], at [size], or null while it loads
 * or when none is installed. Using the phone's own copy shows each app's current, official icon
 * without shipping its artwork. Needs the packages in the manifest's `<queries>`.
 */
@Composable
fun rememberAppIcon(
    packages: List<String>,
    size: Dp
): ImageBitmap? {
    val manager = LocalContext.current.packageManager
    val px = with(LocalDensity.current) { size.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, packages, px) {
        value = withContext(Dispatchers.IO) { manager.iconOf(packages, px) }
    }
    return icon
}

private fun PackageManager.iconOf(
    packages: List<String>,
    px: Int
): ImageBitmap? =
    packages.firstNotNullOfOrNull { name ->
        runCatching { fullBleed(getApplicationIcon(name), px).asImageBitmap() }.getOrNull()
    }

/**
 * Adaptive icons are drawn edge to edge (their layers are 108 dp with the middle 72 dp showing), so a
 * circle crop shows the whole logo like a round launcher would, not a small icon in a padded square.
 */
private fun fullBleed(
    drawable: Drawable,
    px: Int
): Bitmap {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || drawable !is AdaptiveIconDrawable) {
        return drawable.toBitmap(px, px)
    }
    val bitmap = createBitmap(px, px)
    val canvas = Canvas(bitmap)
    val bleed = (px * ADAPTIVE_BLEED).toInt()
    listOfNotNull(drawable.background, drawable.foreground).forEach { layer ->
        layer.setBounds(-bleed, -bleed, px + bleed, px + bleed)
        layer.draw(canvas)
    }
    return bitmap
}

/** (108 - 72) / 2 / 72: how far an adaptive icon's layers reach past its visible square. */
private const val ADAPTIVE_BLEED = 0.25f
