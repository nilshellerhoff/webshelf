package de.hellerhoff.webshelf.web.metadata

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.webkit.WebSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup

data class SiteMetadata(
  val title: String?,
  val themeColor: Int?,
  val icon: Bitmap?,
  val iconMaskable: Boolean,
) {
  companion object {
    val EMPTY = SiteMetadata(null, null, null, false)
  }
}

/**
 * Fetches title, theme color and the best icon of a website (FR-2). Requests go only to the
 * website itself (NFR-4) and use the WebView's user agent so sites serve the same markup.
 */
@Singleton
class MetadataFetcher @Inject constructor(@ApplicationContext private val context: Context) {

  private val userAgent: String by lazy { WebSettings.getDefaultUserAgent(context) }

  suspend fun fetch(url: String): SiteMetadata =
    withContext(Dispatchers.IO) {
      val doc =
        runCatching {
            Jsoup.connect(url)
              .userAgent(userAgent)
              .timeout(TIMEOUT_MS)
              .maxBodySize(MAX_HTML_BYTES)
              .followRedirects(true)
              .get()
          }
          .onFailure { Log.i(TAG, "Page fetch failed for $url: $it") }
          .getOrNull()
      val page = doc?.let(MetadataParser::parsePage)
      val manifest =
        page?.manifestUrl?.let { manifestUrl ->
          runCatching {
              val body =
                Jsoup.connect(manifestUrl)
                  .userAgent(userAgent)
                  .ignoreContentType(true)
                  .timeout(TIMEOUT_MS)
                  .maxBodySize(MAX_MANIFEST_BYTES)
                  .execute()
                  .body()
              MetadataParser.parseManifest(body, manifestUrl)
            }
            .getOrNull()
        }

      val pageUrl = doc?.location() ?: url
      val candidates =
        MetadataParser.rankIcons(
          manifest?.icons.orEmpty() + page?.icons.orEmpty() + listOfNotNull(MetadataParser.faviconIco(pageUrl))
        )
      var icon: Bitmap? = null
      var maskable = false
      for (candidate in candidates.take(MAX_ICON_ATTEMPTS)) {
        icon = download(candidate.url) ?: continue
        maskable = candidate.maskable
        break
      }

      SiteMetadata(
        title = MetadataParser.chooseTitle(manifest, page),
        themeColor = manifest?.themeColor ?: page?.themeColor,
        icon = icon,
        iconMaskable = maskable,
      )
    }

  private fun download(url: String): Bitmap? =
    runCatching {
        val bytes =
          Jsoup.connect(url)
            .userAgent(userAgent)
            .ignoreContentType(true)
            .timeout(TIMEOUT_MS)
            .maxBodySize(MAX_ICON_BYTES)
            .execute()
            .bodyAsBytes()
        decodeScaled(bytes)
      }
      .getOrNull()

  private fun decodeScaled(bytes: ByteArray): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_ICON_EDGE) sample *= 2
    val bitmap =
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return null
    val edge = maxOf(bitmap.width, bitmap.height)
    if (edge <= MAX_ICON_EDGE) return bitmap
    val scale = MAX_ICON_EDGE.toFloat() / edge
    return Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
  }

  private companion object {
    const val TAG = "MetadataFetcher"
    const val TIMEOUT_MS = 10_000
    const val MAX_HTML_BYTES = 2 * 1024 * 1024
    const val MAX_MANIFEST_BYTES = 512 * 1024
    const val MAX_ICON_BYTES = 1024 * 1024
    const val MAX_ICON_ATTEMPTS = 6
    const val MAX_ICON_EDGE = 512
  }
}
