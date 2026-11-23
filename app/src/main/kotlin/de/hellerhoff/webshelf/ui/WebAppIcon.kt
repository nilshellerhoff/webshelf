package de.hellerhoff.webshelf.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.hellerhoff.webshelf.icons.IconRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Circular web app icon: fetched/custom icon if available, else a letter icon. */
@Composable
fun WebAppIcon(title: String, iconPath: String?, maskable: Boolean, size: Dp = 56.dp) {
  val bitmap by
    produceState<ImageBitmap?>(initialValue = null, iconPath) {
      value =
        iconPath?.let { path ->
          withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
        }
    }
  WebAppIcon(title = title, bitmap = bitmap, maskable = maskable, size = size)
}

@Composable
fun WebAppIcon(title: String, bitmap: ImageBitmap?, maskable: Boolean, size: Dp = 56.dp) {
  val modifier = Modifier.size(size).clip(CircleShape)
  when {
    bitmap == null ->
      Box(contentAlignment = Alignment.Center, modifier = modifier.background(Color(IconRenderer.letterColor(title)))) {
        Text(IconRenderer.letter(title), color = Color.White, style = MaterialTheme.typography.titleLarge)
      }
    maskable ->
      Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    else ->
      Box(contentAlignment = Alignment.Center, modifier = modifier.background(Color.White)) {
        Image(
          bitmap,
          contentDescription = null,
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize().padding(size / 6),
        )
      }
  }
}
