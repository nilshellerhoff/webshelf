package de.hellerhoff.webshelf.web.metadata

import java.net.URI
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jsoup.nodes.Document

data class IconCandidate(
  val url: String,
  /** Largest declared edge in px, or 0 if unknown. */
  val size: Int,
  val maskable: Boolean,
  val source: Source,
) {
  enum class Source {
    MANIFEST,
    APPLE_TOUCH,
    LINK_ICON,
    FAVICON_ICO,
  }
}

data class PageMeta(
  val title: String? = null,
  val siteName: String? = null,
  val themeColor: Int? = null,
  val manifestUrl: String? = null,
  val icons: List<IconCandidate> = emptyList(),
)

data class ManifestMeta(
  val name: String? = null,
  val shortName: String? = null,
  val themeColor: Int? = null,
  val icons: List<IconCandidate> = emptyList(),
)

/** Pure parsing/ranking logic for website metadata (FR-2); network access lives elsewhere. */
object MetadataParser {

  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  fun parsePage(doc: Document): PageMeta {
    val icons =
      doc.select("link[rel][href]").mapNotNull { link ->
        val rel = link.attr("rel").lowercase().split(Regex("\\s+"))
        val source =
          when {
            "apple-touch-icon" in rel || "apple-touch-icon-precomposed" in rel ->
              IconCandidate.Source.APPLE_TOUCH
            "icon" in rel -> IconCandidate.Source.LINK_ICON
            else -> return@mapNotNull null
          }
        val url = link.absUrl("href").ifEmpty { return@mapNotNull null }
        if (isSvg(url, link.attr("type"))) return@mapNotNull null
        IconCandidate(url, parseSizes(link.attr("sizes")), maskable = false, source = source)
      }
    val themeColor =
      doc
        .select("meta[name=theme-color][content]")
        .sortedBy { if (it.attr("media").contains("dark")) 1 else 0 }
        .firstNotNullOfOrNull { CssColor.parse(it.attr("content")) }
    return PageMeta(
      title = doc.title().clean(),
      siteName = doc.selectFirst("meta[property=og:site_name][content]")?.attr("content").clean(),
      themeColor = themeColor,
      manifestUrl = doc.selectFirst("link[rel=manifest][href]")?.absUrl("href")?.ifEmpty { null },
      icons = icons,
    )
  }

  fun parseManifest(body: String, manifestUrl: String): ManifestMeta? {
    val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
    fun str(key: String) = (root[key] as? JsonPrimitive)?.contentOrNull.clean()
    val icons =
      (root["icons"] as? JsonArray).orEmpty().mapNotNull { el ->
        val icon = el as? JsonObject ?: return@mapNotNull null
        fun field(key: String) = (icon[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val src = field("src").ifEmpty { return@mapNotNull null }
        val url = resolve(manifestUrl, src) ?: return@mapNotNull null
        if (isSvg(url, field("type"))) return@mapNotNull null
        val purposes = field("purpose").lowercase().split(Regex("\\s+"))
        IconCandidate(
          url = url,
          size = parseSizes(field("sizes")),
          maskable = "maskable" in purposes && "any" !in purposes,
          source = IconCandidate.Source.MANIFEST,
        )
      }
    return ManifestMeta(
      name = str("name"),
      shortName = str("short_name"),
      themeColor = CssColor.parse(str("theme_color")),
      icons = icons,
    )
  }

  /** Title preference: manifest short_name, manifest name, og:site_name, then `<title>`. */
  fun chooseTitle(manifest: ManifestMeta?, page: PageMeta?): String? =
    manifest?.shortName ?: manifest?.name ?: page?.siteName ?: page?.title

  fun faviconIco(pageUrl: String): IconCandidate? =
    resolve(pageUrl, "/favicon.ico")?.let { IconCandidate(it, 0, false, IconCandidate.Source.FAVICON_ICO) }

  /**
   * Orders candidates best-first: large icons (>= 96 px) before small ones, maskable manifest
   * icons preferred among large ones, then by size. Only https URLs are kept (NFR-6).
   */
  fun rankIcons(candidates: List<IconCandidate>): List<IconCandidate> =
    candidates
      .filter { it.url.startsWith("https://", ignoreCase = true) }
      .distinctBy { it.url }
      .sortedWith(
        compareByDescending<IconCandidate> { effectiveSize(it) >= 96 }
          .thenByDescending { it.maskable }
          .thenByDescending { effectiveSize(it).coerceAtMost(512) }
          .thenBy { it.source.ordinal }
      )

  internal fun effectiveSize(icon: IconCandidate): Int =
    if (icon.size > 0) icon.size
    else
      when (icon.source) {
        IconCandidate.Source.APPLE_TOUCH -> 180
        IconCandidate.Source.MANIFEST -> 0
        IconCandidate.Source.LINK_ICON,
        IconCandidate.Source.FAVICON_ICO -> 32
      }

  internal fun parseSizes(sizes: String): Int =
    sizes
      .lowercase()
      .split(Regex("\\s+"))
      .maxOfOrNull { s ->
        if (s == "any") 512 else s.substringBefore('x').toIntOrNull() ?: 0
      } ?: 0

  private fun isSvg(url: String, type: String) =
    type.contains("svg", ignoreCase = true) ||
      url.substringBefore('?').endsWith(".svg", ignoreCase = true)

  private fun resolve(base: String, ref: String): String? =
    runCatching { URI(base).resolve(ref.trim()).toString() }.getOrNull()

  private fun String?.clean(): String? = this?.replace(Regex("\\s+"), " ")?.trim()?.ifEmpty { null }
}
