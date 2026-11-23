package de.hellerhoff.webshelf.web

/** Extracts a URL from text shared to Webshelf via ACTION_SEND (FR-6). */
object SharedText {
  private val httpUrl = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)

  fun extractUrl(text: String?): String? {
    val t = text?.trim().orEmpty()
    if (t.isEmpty()) return null
    httpUrl.find(t)?.let { return it.value.trimEnd('.', ',', ')', ';') }
    // A bare domain like "github.com" shared on its own.
    return t.takeIf { !it.any(Char::isWhitespace) && it.contains('.') }
  }
}
