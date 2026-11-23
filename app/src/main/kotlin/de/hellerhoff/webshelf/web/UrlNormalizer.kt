package de.hellerhoff.webshelf.web

import java.net.URI
import java.net.URISyntaxException

/** Validates and normalizes user input into a start URL (FR-1). */
object UrlNormalizer {

  sealed interface Result {
    data class Valid(val url: String, val host: String) : Result

    data object Empty : Result

    data object Invalid : Result

    /** Plain HTTP is not allowed yet (NFR-6: only with explicit opt-in, not available in v0.1). */
    data object InsecureHttp : Result
  }

  private val schemePrefix = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://")

  fun normalize(input: String): Result {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return Result.Empty
    val withScheme = if (schemePrefix.containsMatchIn(trimmed)) trimmed else "https://$trimmed"

    val uri =
      try {
        URI(withScheme)
      } catch (_: URISyntaxException) {
        return Result.Invalid
      }

    val scheme = uri.scheme?.lowercase()
    if (scheme == "http") return Result.InsecureHttp
    if (scheme != "https") return Result.Invalid

    val host = uri.host?.lowercase()?.trimEnd('.') ?: return Result.Invalid
    if (!host.contains('.') && host != "localhost") return Result.Invalid

    val path = uri.rawPath.takeUnless { it.isNullOrEmpty() } ?: "/"
    val normalized = buildString {
      append("https://")
      append(host)
      if (uri.port != -1 && uri.port != 443) append(':').append(uri.port)
      append(path)
      uri.rawQuery?.let { append('?').append(it) }
      uri.rawFragment?.let { append('#').append(it) }
    }
    return Result.Valid(normalized, host)
  }

  /** A readable default title derived from the host, e.g. "www.github.com" -> "github.com". */
  fun defaultTitle(host: String): String = host.removePrefix("www.")
}
