package de.hellerhoff.webshelf.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconBackdropsTest {

  private val size = 40
  private val transparent = 0x00000000
  private val white = 0xFFFFFFFF.toInt()
  private val blue = 0xFF1A73E8.toInt()
  private val yellow = 0xFFFFEB3B.toInt()

  /** Square icon: [edge] color outside the centre, [ink] in the centre. */
  private fun icon(edge: Int, ink: Int, cornerRadius: Int = 0): IntArray =
    IntArray(size * size) { i ->
      val x = i % size
      val y = i / size
      val cx = minOf(x, size - 1 - x)
      val cy = minOf(y, size - 1 - y)
      when {
        cx < cornerRadius && cy < cornerRadius -> transparent
        x in 10 until 30 && y in 10 until 30 -> ink
        else -> edge
      }
    }

  @Test
  fun opaqueUniformEdgeIsSeamlessWithEdgeColor() {
    val backdrop = IconBackdrops.analyze(icon(blue, white), size, size, themeColor = null)
    assertEquals(IconBackdrop(blue, IconBackdrop.Fill.SEAMLESS), backdrop)
  }

  @Test
  fun roundedCornersStillCountAsOpaque() {
    val backdrop = IconBackdrops.analyze(icon(blue, white, cornerRadius = 6), size, size, themeColor = null)
    assertEquals(IconBackdrop.Fill.SEAMLESS, backdrop.fill)
  }

  @Test
  fun opaqueVariedEdgeIsFullBleed() {
    val stripes = IntArray(size * size) { i -> if ((i % size) % 4 < 2) blue else yellow }
    assertEquals(IconBackdrop.Fill.FULL_BLEED, IconBackdrops.analyze(stripes, size, size, null).fill)
  }

  @Test
  fun transparentEdgeUsesContrastingThemeColor() {
    val backdrop = IconBackdrops.analyze(icon(transparent, white), size, size, themeColor = blue)
    assertEquals(IconBackdrop(blue, IconBackdrop.Fill.INSET), backdrop)
  }

  @Test
  fun transparentEdgeIgnoresLowContrastThemeColor() {
    val backdrop = IconBackdrops.analyze(icon(transparent, blue), size, size, themeColor = 0xFF1A70E0.toInt())
    assertEquals(IconBackdrop.Fill.INSET, backdrop.fill)
    assertTrue(IconBackdrops.contrast(backdrop.color, blue) >= 2.0)
  }

  @Test
  fun transparentEdgeWithoutThemeIsTintedNotWhite() {
    val dark = IconBackdrops.analyze(icon(transparent, blue), size, size, null)
    assertNotEquals(white, dark.color)
    assertTrue(IconBackdrops.luminance(dark.color) > IconBackdrops.luminance(blue))

    val light = IconBackdrops.analyze(icon(transparent, yellow), size, size, null)
    assertTrue(IconBackdrops.luminance(light.color) < IconBackdrops.luminance(yellow))
  }
}
