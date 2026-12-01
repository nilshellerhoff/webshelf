package de.hellerhoff.webshelf.icons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import kotlin.math.absoluteValue

/** Renders icons for launcher shortcuts and Recents (FR-30, FR-58 letter icon). */
object IconRenderer {

  /** Shared palette for generated letter icons (also used by the shelf UI). */
  val letterPalette: List<Int> =
    listOf(0xFF5C6BC0, 0xFF26A69A, 0xFFEF6C00, 0xFFAB47BC, 0xFF42A5F5, 0xFF8D6E63).map { it.toInt() }

  fun letterColor(title: String): Int = letterPalette[title.hashCode().absoluteValue % letterPalette.size]

  fun letter(title: String): String = title.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?"

  /**
   * Builds a 108dp-style adaptive icon bitmap (432 px). Adaptive icons only show the inner 72/108
   * of the canvas, so content is scaled into that safe zone:
   * - maskable icons: their 80 % safe zone is mapped onto the visible 72dp area,
   * - regular icons: placed on a background derived from the icon (FR-33, [IconBackdrops]),
   * - no icon: a letter on a colored background.
   */
  fun adaptiveBitmap(icon: Bitmap?, maskable: Boolean, title: String, themeColor: Int? = null): Bitmap {
    val size = ADAPTIVE_SIZE
    val out = createBitmap(size, size)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    when {
      icon == null -> {
        canvas.drawColor(letterColor(title))
        paint.color = Color.WHITE
        paint.textSize = size * 0.3f
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        val y = size / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(letter(title), size / 2f, y, paint)
      }
      maskable -> {
        canvas.drawColor(icon.getPixel(0, 0) or 0xFF000000.toInt())
        val edge = size * (72f / 0.8f) / 108f
        drawCentered(canvas, icon, edge, paint)
      }
      else -> {
        val backdrop = IconBackdrops.analyze(icon, themeColor)
        canvas.drawColor(backdrop.color)
        val visible = size * 72f / 108f
        drawCentered(canvas, icon, visible * scaleFor(backdrop.fill), paint)
      }
    }
    return out
  }

  /** Icon edge relative to the visible shape, shared with the shelf UI. */
  fun scaleFor(fill: IconBackdrop.Fill): Float =
    when (fill) {
      IconBackdrop.Fill.FULL_BLEED -> 1f
      IconBackdrop.Fill.SEAMLESS -> 0.8f
      IconBackdrop.Fill.INSET -> 0.7f
    }

  private fun drawCentered(canvas: Canvas, icon: Bitmap, edge: Float, paint: Paint) {
    val c = canvas.width / 2f
    val scale = edge / maxOf(icon.width, icon.height)
    val w = icon.width * scale
    val h = icon.height * scale
    canvas.drawBitmap(icon, Rect(0, 0, icon.width, icon.height), RectF(c - w / 2, c - h / 2, c + w / 2, c + h / 2), paint)
  }

  private const val ADAPTIVE_SIZE = 432
}
