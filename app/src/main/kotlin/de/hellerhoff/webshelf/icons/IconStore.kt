package de.hellerhoff.webshelf.icons

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Stores web app icons as PNG files in internal storage (NFR-5). */
@Singleton
class IconStore @Inject constructor(@ApplicationContext context: Context) {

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
}
