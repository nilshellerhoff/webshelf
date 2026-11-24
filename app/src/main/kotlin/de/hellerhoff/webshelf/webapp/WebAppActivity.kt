package de.hellerhoff.webshelf.webapp

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.webkit.Profile
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dagger.hilt.android.AndroidEntryPoint
import de.hellerhoff.webshelf.R
import de.hellerhoff.webshelf.data.WebAppRepository
import de.hellerhoff.webshelf.data.db.UserAgentMode
import de.hellerhoff.webshelf.data.db.WebAppWithContainer
import de.hellerhoff.webshelf.icons.IconStore
import de.hellerhoff.webshelf.ui.WebViewUnsupportedScreen
import de.hellerhoff.webshelf.ui.theme.WebshelfTheme
import de.hellerhoff.webshelf.web.ContainerMaintenance
import de.hellerhoff.webshelf.web.ContainerProfiles
import de.hellerhoff.webshelf.web.UserAgents
import de.hellerhoff.webshelf.web.metadata.CssColor
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * Runs a single web app full-screen in its own task (FR-20, FR-21), bound to the WebView profile
 * of its container (FR-40). Launched in document mode so each web app gets its own Recents entry;
 * re-launching an already open web app brings its existing task to the front.
 */
@AndroidEntryPoint
class WebAppActivity : ComponentActivity() {

  @Inject lateinit var repository: WebAppRepository
  @Inject lateinit var containerProfiles: ContainerProfiles
  @Inject lateinit var iconStore: IconStore
  @Inject lateinit var maintenance: ContainerMaintenance

  private var webView: WebView? = null
  private var profile: Profile? = null
  private var serviceWorkerBlocker: ServiceWorkerBlocker? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)

    if (!containerProfiles.isSupported()) {
      setContent { WebshelfTheme { WebViewUnsupportedScreen() } }
      return
    }

    val webAppId = webAppIdFrom(intent)
    if (webAppId == null) {
      finishAndRemoveTask()
      return
    }

    // FR-22: back navigates history; at the start of history the task goes to the background.
    onBackPressedDispatcher.addCallback(this) {
      val wv = webView
      if (wv != null && wv.canGoBack()) wv.goBack() else moveTaskToBack(true)
    }

    val webViewState = savedInstanceState?.getBundle(KEY_WEBVIEW_STATE)
    lifecycleScope.launch {
      val app = repository.getWithContainer(webAppId)
      if (app == null) {
        Toast.makeText(this@WebAppActivity, R.string.webapp_not_found, Toast.LENGTH_LONG).show()
        finishAndRemoveTask()
        return@launch
      }
      // Profiles of deleted/cleared containers can only be removed while no WebView in this
      // process uses them, i.e. typically right after a cold start (FR-43, FR-44).
      maintenance.cleanUp()
      val icon = app.webApp.iconPath?.let { iconStore.load(it) }
      showWebApp(app, icon, webViewState)
    }
  }

  @SuppressLint("SetJavaScriptEnabled", "RequiresFeature") // MULTI_PROFILE checked in onCreate.
  private fun showWebApp(app: WebAppWithContainer, icon: Bitmap?, savedState: Bundle?) {
    setTaskDescription(app.webApp.title, icon)

    // FR-56: a dark theme makes the WebView render dark (prefers-color-scheme + darkening).
    // Must be applied before the WebView is created, as it reads the context theme.
    val forceDark = app.webApp.forceDark
    if (forceDark) setTheme(R.style.Theme_Webshelf_WebApp_Dark)
    val darkUi =
      forceDark ||
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    val profile = containerProfiles.getOrCreate(app.container.profileName)
    this.profile = profile

    val wv = WebView(this)
    // Must happen before any other use of this WebView instance.
    WebViewCompat.setProfile(wv, profile.name)
    // FR-53: user agent; desktop mode also needs a desktop-sized viewport.
    val mode = app.webApp.userAgentMode
    val userAgent = UserAgents.resolve(mode, app.webApp.customUserAgent, WebSettings.getDefaultUserAgent(this))
    wv.settings.apply {
      javaScriptEnabled = true
      domStorageEnabled = true
      mediaPlaybackRequiresUserGesture = true
      setSupportMultipleWindows(false)

      userAgent?.let { userAgentString = it }
      if (mode == UserAgentMode.DESKTOP) {
        useWideViewPort = true
        loadWithOverviewMode = true
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
      }
    }
    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
      WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, forceDark)
    }
    // FR-23: third-party cookies are required by many login flows.
    profile.cookieManager.setAcceptCookie(true)
    profile.cookieManager.setAcceptThirdPartyCookies(wv, true)
    wv.webViewClient = WebAppClient()
    webView = wv
    // Service worker requests ignore the custom user agent, so such web apps run without them.
    val blocker = userAgent?.let { ServiceWorkerBlocker(this, profile).also { b -> b.install(wv) } }
    serviceWorkerBlocker = blocker

    // FR-26: system bar areas use the site's theme color, with matching icon contrast.
    val barColor = app.webApp.themeColor.takeUnless { forceDark } ?: if (darkUi) Color.BLACK else Color.WHITE
    val root = FrameLayout(this)
    root.setBackgroundColor(barColor)
    WindowInsetsControllerCompat(window, root).apply {
      val light = CssColor.isLight(barColor)
      isAppearanceLightStatusBars = light
      isAppearanceLightNavigationBars = light
    }
    root.addView(wv, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
      val bars =
        insets.getInsets(
          WindowInsetsCompat.Type.systemBars() or
            WindowInsetsCompat.Type.displayCutout() or
            WindowInsetsCompat.Type.ime()
        )
      view.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
      WindowInsetsCompat.CONSUMED
    }
    setContentView(root)

    if (savedState == null || wv.restoreState(savedState) == null) {
      val startUrl = app.webApp.startUrl
      if (blocker?.clearOnce(startUrl) == true) {
        wv.postDelayed({ wv.loadUrl(startUrl) }, ServiceWorkerBlocker.CLEAR_DELAY_MS)
      } else {
        wv.loadUrl(startUrl)
      }
    }
  }

  /** Own title and icon in Recents (FR-21). */
  private fun setTaskDescription(title: String, icon: Bitmap?) {
    val description =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ActivityManager.TaskDescription.Builder()
          .setLabel(title)
          .apply { icon?.let { setIcon(Icon.createWithBitmap(it)) } }
          .build()
      } else {
        @Suppress("DEPRECATION") ActivityManager.TaskDescription(title, icon)
      }
    setTaskDescription(description)
    this.title = title
  }

  override fun onResume() {
    super.onResume()
    webView?.onResume()
  }

  override fun onPause() {
    webView?.onPause()
    profile?.cookieManager?.flush()
    super.onPause()
  }

  override fun onSaveInstanceState(outState: Bundle) {
    super.onSaveInstanceState(outState)
    webView?.let { wv -> outState.putBundle(KEY_WEBVIEW_STATE, Bundle().also { wv.saveState(it) }) }
  }

  override fun onDestroy() {
    webView?.destroy()
    webView = null
    super.onDestroy()
  }

  private inner class WebAppClient : WebViewClient() {
    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
      if (!request.isForMainFrame) return
      val url = request.url.toString()
      // A leftover service worker may have caused this (see ServiceWorkerBlocker): retry once.
      if (serviceWorkerBlocker?.onMainFrameError(url) == true) {
        view.postDelayed({ view.loadUrl(url) }, ServiceWorkerBlocker.CLEAR_DELAY_MS)
      }
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
      val url = request.url
      return when (url.scheme?.lowercase()) {
        // M1: all http(s) navigation stays in the web app. External-link handling is FR-24 (M4).
        "http",
        "https" -> false
        else -> {
          openExternally(url)
          true
        }
      }
    }
  }

  /** Hands non-web schemes (mailto:, tel:, intent:, app links …) to Android (FR-24). */
  private fun openExternally(uri: Uri) {
    val intent =
      if (uri.scheme.equals("intent", ignoreCase = true)) {
        runCatching { Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME) }
          .getOrNull()
          ?.apply {
            // Never let a website target a specific (possibly non-exported) component.
            component = null
            selector = null
            addCategory(Intent.CATEGORY_BROWSABLE)
          }
      } else {
        Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
      } ?: return
    try {
      startActivity(intent)
    } catch (_: ActivityNotFoundException) {
      Toast.makeText(this, R.string.webapp_no_handler, Toast.LENGTH_SHORT).show()
    }
  }

  companion object {
    private const val KEY_WEBVIEW_STATE = "webview_state"
    private const val SCHEME = "webshelf"
    private const val HOST = "app"

    /**
     * The data URI identifies the web app; with documentLaunchMode="intoExisting" Android reuses
     * the task whose base intent has the same data.
     */
    fun intent(context: Context, webAppId: Long): Intent =
      Intent(context, WebAppActivity::class.java)
        .setAction(Intent.ACTION_VIEW)
        .setData("$SCHEME://$HOST/$webAppId".toUri())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)

    fun webAppIdFrom(intent: Intent?): Long? {
      val data = intent?.data ?: return null
      if (data.scheme != SCHEME || data.host != HOST) return null
      return data.lastPathSegment?.toLongOrNull()
    }
  }
}
