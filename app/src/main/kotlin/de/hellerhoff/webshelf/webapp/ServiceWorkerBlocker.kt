package de.hellerhoff.webshelf.webapp

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.util.Log
import android.webkit.WebView
import androidx.core.content.edit
import androidx.webkit.Profile
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Disables service workers for a web app with a non-default user agent (FR-53).
 *
 * WebView does not apply `WebSettings.userAgentString` to requests made by service workers; they
 * always send the default (mobile WebView) user agent. Sites that serve per-user-agent content
 * then break, e.g. Teams redirects the service worker's navigation fetch to its "unsupported
 * browser" page, which fails with net::ERR_FAILED. Without a service worker, all requests go
 * through the page and carry the configured user agent.
 *
 * - New registrations are blocked by a document-start script in every frame.
 * - Registrations created earlier (e.g. before the user agent was changed) would still intercept
 *   navigations before any script runs, so they are removed via `WebStorage.deleteOrigin` once
 *   per profile and origin, and again (once per session) if a main-frame load fails.
 */
@SuppressLint("RequiresFeature") // Only used with MULTI_PROFILE; DOCUMENT_START_SCRIPT is checked.
class ServiceWorkerBlocker(context: Context, private val profile: Profile) {

  private val prefs = context.getSharedPreferences("service_worker_blocker", Context.MODE_PRIVATE)
  private val retriedOrigins = mutableSetOf<String>()

  fun install(webView: WebView) {
    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
      WebViewCompat.addDocumentStartJavaScript(webView, SCRIPT, setOf("*"))
    } else {
      Log.w(TAG, "DOCUMENT_START_SCRIPT unsupported; service workers can't be blocked")
    }
  }

  /**
   * Removes existing service worker registrations of [url]'s origin once per profile.
   *
   * @return true if a removal was triggered now (it completes asynchronously).
   */
  fun clearOnce(url: String): Boolean {
    val origin = originOf(url) ?: return false
    val key = "${profile.name}|$origin"
    if (prefs.getBoolean(key, false)) return false
    clear(origin)
    prefs.edit { putBoolean(key, true) }
    return true
  }

  /**
   * A main-frame load failed; a leftover service worker may be the cause (e.g. on a different
   * origin than the start URL). Clears it and allows one retry per origin and session.
   *
   * @return true if the caller should retry the load.
   */
  fun onMainFrameError(url: String): Boolean {
    val origin = originOf(url) ?: return false
    if (!retriedOrigins.add(origin)) return false
    clear(origin)
    prefs.edit { putBoolean("${profile.name}|$origin", true) }
    return true
  }

  private fun clear(origin: String) {
    Log.i(TAG, "Removing service workers of $origin in ${profile.name}")
    profile.webStorage.deleteOrigin(origin)
  }

  private fun originOf(url: String): String? {
    val uri = Uri.parse(url)
    val scheme = uri.scheme ?: return null
    val host = uri.host ?: return null
    return if (uri.port == -1) "$scheme://$host" else "$scheme://$host:${uri.port}"
  }

  companion object {
    private const val TAG = "ServiceWorkerBlocker"

    /** Delay before loading after a removal was triggered, as deleteOrigin is asynchronous. */
    const val CLEAR_DELAY_MS = 500L

    private val SCRIPT =
      """
      (function () {
        try {
          if (!('serviceWorker' in navigator) || typeof ServiceWorkerContainer === 'undefined') return;
          ServiceWorkerContainer.prototype.register = function () {
            return Promise.reject(new DOMException('Service workers are disabled in this web app', 'SecurityError'));
          };
          navigator.serviceWorker.getRegistrations()
            .then(function (rs) { rs.forEach(function (r) { r.unregister(); }); })
            .catch(function () {});
        } catch (e) {}
      })();
      """
        .trimIndent()
  }
}
