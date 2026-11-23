package de.hellerhoff.webshelf.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Stores web app icons as PNG files in internal storage (NFR-5). */
@Singleton
class IconStore @Inject constructor(@ApplicationContext private val context: Context) {

  private val dir = File(context.filesDir, "icons")

  /** Saves the bitmap under a fresh file name (so caches keyed by path never go stale). */
  suspend fun save(bitmap: Bitmap): String =
    withContext(Dispatchers.IO) {
      dir.mkdirs()
      val file = File(dir, "${UUID.randomUUID()}.png")
      file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
      file.absolutePath
    }

  suspend fun load(path: String): Bitmap? = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) }

  suspend fun delete(path: String?) {
    if (path == null) return
    withContext(Dispatchers.IO) { File(path).takeIf { it.parentFile == dir }?.delete() }
  }

  /**
   * Decodes a user-picked image (FR-58) into a square icon of at most [MAX_EDGE] px, center
   * cropped. Returns null if the image cannot be decoded.
   */
  suspend fun decodePicked(uri: Uri): Bitmap? =
    withContext(Dispatchers.IO) {
      runCatching {
          val source = ImageDecoder.createSource(context.contentResolver, uri)
          val decoded =
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
              decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
              val shortEdge = minOf(info.size.width, info.size.height)
              if (shortEdge > MAX_EDGE) {
                val scale = MAX_EDGE.toFloat() / shortEdge
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
              }
            }
          val edge = minOf(decoded.width, decoded.height)
          Bitmap.createBitmap(decoded, (decoded.width - edge) / 2, (decoded.height - edge) / 2, edge, edge)
        }
        .getOrNull()
    }

  private companion object {
    const val MAX_EDGE = 512
  }
}
