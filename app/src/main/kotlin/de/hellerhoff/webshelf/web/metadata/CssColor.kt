package de.hellerhoff.webshelf.web.metadata

/** Minimal CSS color parser for theme colors (hex, rgb()/rgba(), a few keywords). */
object CssColor {

  private val rgbFunction = Regex("""^rgba?\(\s*(\d{1,3})\s*[, ]\s*(\d{1,3})\s*[, ]\s*(\d{1,3}).*\)$""")

  /** Returns an opaque ARGB color, or null if the value is not understood. */
  fun parse(value: String?): Int? {
    val v = value?.trim()?.lowercase() ?: return null
    if (v.startsWith("#")) return parseHex(v.substring(1))
    rgbFunction.matchEntire(v)?.let { m ->
      val (r, g, b) = m.destructured
      return opaque(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255))
    }
    return when (v) {
      "white" -> opaque(255, 255, 255)
      "black" -> opaque(0, 0, 0)
      else -> null
    }
  }

  private fun parseHex(hex: String): Int? {
    if (!hex.all { it.isDigit() || it in 'a'..'f' }) return null
    return when (hex.length) {
      3,
      4 -> opaque(dup(hex[0]), dup(hex[1]), dup(hex[2]))
      6,
      8 -> opaque(hex.substring(0, 2).toInt(16), hex.substring(2, 4).toInt(16), hex.substring(4, 6).toInt(16))
      else -> null
    }
  }

  private fun dup(c: Char) = "$c$c".toInt(16)

  private fun opaque(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

  /** Relative luminance approximation in 0..1, used to pick light or dark system bar icons. */
  fun isLight(color: Int): Boolean {
    val r = (color shr 16) and 0xFF
    val g = (color shr 8) and 0xFF
    val b = color and 0xFF
    return (0.299 * r + 0.587 * g + 0.114 * b) / 255 > 0.6
  }
}
