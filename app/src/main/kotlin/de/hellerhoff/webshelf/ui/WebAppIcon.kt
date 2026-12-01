package de.hellerhoff.webshelf.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.hellerhoff.webshelf.icons.IconBackdrop
import de.hellerhoff.webshelf.icons.IconBackdrops
import de.hellerhoff.webshelf.icons.IconRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Circular web app icon: fetched/custom icon if available, else a letter icon. */
@Composable
fun WebAppIcon(title: String, iconPath: String?, maskable: Boolean, themeColor: Int?, size: Dp = 56.dp) {
  val icon by
    produceState<Pair<ImageBitmap, IconBackdrop?>?>(initialValue = null, iconPath, maskable, themeColor) {
      value =
        iconPath?.let { path ->
          withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(path)?.let { bitmap ->
              bitmap.asImageBitmap() to if (maskable) null else IconBackdrops.analyze(bitmap, themeColor)
            }
          }
        }
    }
  IconPlate(title = title, bitmap = icon?.first, maskable = maskable, backdrop = icon?.second, size = size)
}

/** Preview variant for an icon that is not stored yet (add/edit screens). */
@Composable
fun WebAppIcon(title: String, bitmap: ImageBitmap?, maskable: Boolean, themeColor: Int?, size: Dp = 56.dp) {
  val backdrop by
    produceState<IconBackdrop?>(initialValue = null, bitmap, maskable, themeColor) {
      value =
        if (bitmap == null || maskable) null
        else withContext(Dispatchers.Default) { IconBackdrops.analyze(bitmap.asAndroidBitmap(), themeColor) }
    }
  IconPlate(title = title, bitmap = bitmap, maskable = maskable, backdrop = backdrop, size = size)
}

@Composable
private fun IconPlate(title: String, bitmap: ImageBitmap?, maskable: Boolean, backdrop: IconBackdrop?, size: Dp) {
  val modifier = Modifier.size(size).clip(CircleShape)
  when {
    bitmap == null ->
      Box(contentAlignment = Alignment.Center, modifier = modifier.background(Color(IconRenderer.letterColor(title)))) {
        Text(IconRenderer.letter(title), color = Color.White, style = MaterialTheme.typography.titleLarge)
      }
    maskable ->
      Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    // FR-33: wait for the analysis instead of flashing a placeholder background.
    backdrop == null -> Box(modifier)
    backdrop.fill == IconBackdrop.Fill.FULL_BLEED ->
      Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.background(Color(backdrop.color)))
    else ->
      Box(contentAlignment = Alignment.Center, modifier = modifier.background(Color(backdrop.color))) {
        Image(
          bitmap,
          contentDescription = null,
          contentScale = ContentScale.Fit,
          modifier = Modifier.size(size * IconRenderer.scaleFor(backdrop.fill)),
        )
      }
  }
}
