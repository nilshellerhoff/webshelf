package de.hellerhoff.webshelf.icons

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * How a non-maskable icon is placed on its round shelf plate / adaptive shortcut background (FR-33).
 *
 * @property color opaque ARGB background color.
 */
data class IconBackdrop(val color: Int, val fill: Fill) {
  enum class Fill {
    /** Opaque icon with varied edges: scaled to cover the whole shape. */
    FULL_BLEED,
    /** Opaque icon with a uniform edge color: drawn large, background blends with its edge. */
    SEAMLESS,
    /** Icon with transparent edges: drawn smaller on a contrasting background. */
    INSET,
  }
}

/** Derives an [IconBackdrop] from the icon's pixels (FR-33). Pure Kotlin so it is unit-testable. */
object IconBackdrops {

  fun analyze(bitmap: Bitmap, themeColor: Int?): IconBackdrop {
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    return analyze(pixels, w, h, themeColor)
  }

  fun analyze(pixels: IntArray, width: Int, height: Int, themeColor: Int?): IconBackdrop {
    val border = borderPixels(pixels, width, height)
    if (border.isNotEmpty() && border.count { alpha(it) >= OPAQUE } >= border.size * OPAQUE_EDGE_SHARE) {
      val opaque = border.filter { alpha(it) >= OPAQUE }
      val edge = average(opaque)
      val uniform = opaque.count { distance(it, edge) <= UNIFORM_DISTANCE } >= opaque.size * UNIFORM_SHARE
      return IconBackdrop(edge, if (uniform) IconBackdrop.Fill.SEAMLESS else IconBackdrop.Fill.FULL_BLEED)
    }
    val ink = averageVisible(pixels) ?: return IconBackdrop(NEUTRAL, IconBackdrop.Fill.INSET)
    val theme = themeColor?.let { it or OPAQUE_MASK }
    if (theme != null && contrast(theme, ink) >= MIN_CONTRAST) return IconBackdrop(theme, IconBackdrop.Fill.INSET)
    // Tint of the icon's own color: dark plate for light icons, pastel plate for dark/colored ones.
    val plate = if (luminance(ink) > 0.5) blend(ink, DARK, 0.8) else blend(ink, LIGHT, 0.75)
    return IconBackdrop(plate, IconBackdrop.Fill.INSET)
  }

  /**
   * Outermost pixel ring, without the outer 20 % at each end of every edge so that rounded-corner
   * icons still count as opaque.
   */
  private fun borderPixels(pixels: IntArray, w: Int, h: Int): List<Int> {
    if (w < 4 || h < 4) return emptyList()
    val out = ArrayList<Int>(2 * (w + h))
    val x0 = w / 5
    val x1 = w - w / 5
    val y0 = h / 5
    val y1 = h - h / 5
    for (x in x0 until x1) {
      out += pixels[x]
      out += pixels[(h - 1) * w + x]
    }
    for (y in y0 until y1) {
      out += pixels[y * w]
      out += pixels[y * w + w - 1]
    }
    return out
  }

  private fun alpha(c: Int) = c ushr 24

  private fun red(c: Int) = (c shr 16) and 0xFF

  private fun green(c: Int) = (c shr 8) and 0xFF

  private fun blue(c: Int) = c and 0xFF

  private fun rgb(r: Int, g: Int, b: Int) = OPAQUE_MASK or (r shl 16) or (g shl 8) or b

  private fun average(colors: List<Int>): Int {
    var r = 0L
    var g = 0L
    var b = 0L
    colors.forEach {
      r += red(it)
      g += green(it)
      b += blue(it)
    }
    val n = colors.size
    return rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
  }

  /** Average color of the pixels with alpha ≥ [VISIBLE], or null if there are none. */
  private fun averageVisible(pixels: IntArray): Int? {
    var r = 0L
    var g = 0L
    var b = 0L
    var n = 0
    for (c in pixels) {
      if (alpha(c) < VISIBLE) continue
      r += red(c)
      g += green(c)
      b += blue(c)
      n++
    }
    return if (n == 0) null else rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
  }

  private fun distance(a: Int, b: Int) =
    max(abs(red(a) - red(b)), max(abs(green(a) - green(b)), abs(blue(a) - blue(b))))

  private fun blend(from: Int, to: Int, amount: Double): Int {
    fun mix(a: Int, b: Int) = (a + (b - a) * amount).toInt().coerceIn(0, 255)
    return rgb(mix(red(from), red(to)), mix(green(from), green(to)), mix(blue(from), blue(to)))
  }

  /** WCAG relative luminance. */
  internal fun luminance(c: Int): Double {
    fun channel(v: Int): Double {
      val s = v / 255.0
      return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(red(c)) + 0.7152 * channel(green(c)) + 0.0722 * channel(blue(c))
  }

  internal fun contrast(a: Int, b: Int): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
  }

  private const val OPAQUE = 250
  private const val VISIBLE = 128
  private const val OPAQUE_EDGE_SHARE = 0.95
  private const val UNIFORM_DISTANCE = 24
  private const val UNIFORM_SHARE = 0.9
  private const val MIN_CONTRAST = 3.0
  private const val OPAQUE_MASK = 0xFF000000.toInt()
  private const val NEUTRAL = 0xFF9E9E9E.toInt()
  private const val DARK = 0xFF202124.toInt()
  private const val LIGHT = 0xFFFFFFFF.toInt()
}
