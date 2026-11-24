package de.hellerhoff.webshelf.webapp

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** Fullscreen video (FR-23): shows the WebView's custom view above everything, bars hidden. */
class FullscreenController {

  private var view: View? = null
  private var callback: WebChromeClient.CustomViewCallback? = null
  private var window: Window? = null

  val isShowing: Boolean
    get() = view != null

  fun show(window: Window, view: View, callback: WebChromeClient.CustomViewCallback) {
    if (this.view != null) {
      callback.onCustomViewHidden()
      return
    }
    view.setBackgroundColor(Color.BLACK)
    (window.decorView as ViewGroup).addView(
      view,
      FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
    )
    WindowCompat.getInsetsController(window, window.decorView).apply {
      systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      hide(WindowInsetsCompat.Type.systemBars())
    }
    this.view = view
    this.callback = callback
    this.window = window
  }

  /**
   * Leaves fullscreen. [notifyWebView] must be true when the app initiates it (e.g. back press),
   * false when the WebView itself requested it via `onHideCustomView`.
   */
  fun hide(notifyWebView: Boolean): Boolean {
    val v = view ?: return false
    val w = window
    val cb = callback
    view = null
    callback = null
    window = null
    (v.parent as? ViewGroup)?.removeView(v)
    if (w != null) WindowCompat.getInsetsController(w, w.decorView).show(WindowInsetsCompat.Type.systemBars())
    if (notifyWebView) cb?.onCustomViewHidden()
    return true
  }
}
