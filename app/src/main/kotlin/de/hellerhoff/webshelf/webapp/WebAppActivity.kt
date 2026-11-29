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
import android.os.Message
import android.util.Log
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import de.hellerhoff.webshelf.blocking.BlockMatcher
import de.hellerhoff.webshelf.blocking.Blocklist
import de.hellerhoff.webshelf.data.WebAppRepository
import de.hellerhoff.webshelf.data.db.ExternalLinkMode
import de.hellerhoff.webshelf.data.db.SitePermissionDao
import de.hellerhoff.webshelf.data.db.UserAgentMode
import de.hellerhoff.webshelf.data.db.WebAppEntity
import de.hellerhoff.webshelf.data.db.WebAppWithContainer
import de.hellerhoff.webshelf.icons.IconStore
import de.hellerhoff.webshelf.ui.WebViewUnsupportedScreen
import de.hellerhoff.webshelf.ui.theme.WebshelfTheme
import de.hellerhoff.webshelf.web.ContainerMaintenance
import de.hellerhoff.webshelf.web.ContainerProfiles
import de.hellerhoff.webshelf.web.LinkPolicy
import de.hellerhoff.webshelf.web.UserAgents
import de.hellerhoff.webshelf.web.metadata.CssColor
import java.io.ByteArrayInputStream
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * Runs a single web app full-screen in its own task (FR-20, FR-21), bound to the WebView profile
 * of its container (FR-40). Launched in document mode so each web app gets its own Recents entry;
 * re-launching an already open web app brings its existing task to the front.
 *
 * Web features (FR-23, FR-24): external-link popover, popups, downloads, file uploads, site
 * permissions and fullscreen video.
 */
@AndroidEntryPoint
class WebAppActivity : ComponentActivity() {

  @Inject lateinit var repository: WebAppRepository
  @Inject lateinit var containerProfiles: ContainerProfiles
  @Inject lateinit var iconStore: IconStore
  @Inject lateinit var maintenance: ContainerMaintenance
  @Inject lateinit var sitePermissionDao: SitePermissionDao
  @Inject lateinit var blocklist: Blocklist

  private var webView: WebView? = null
  private var profile: Profile? = null
  private var app: WebAppEntity? = null
  private var userAgent: String? = null
  private var extraDomains: List<String> = emptyList()
  private var serviceWorkerBlocker: ServiceWorkerBlocker? = null
  private var popover: PopoverDialog? = null
  private var permissions: SitePermissionController? = null

  // FR-60: read from WebView background threads in shouldInterceptRequest.
  @Volatile private var blockMatcher: BlockMatcher? = null
  @Volatile private var firstPartyDomain: String? = null

  // Registered as properties so the result launchers exist before the activity is STARTED.
  private val fileChooser = FileChooserController(this)
  private val fullscreen = FullscreenController()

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
    permissions = SitePermissionController(this, webAppId, sitePermissionDao)

    // FR-22: back leaves fullscreen, then navigates history; at the start of history the task
    // goes to the background.
    onBackPressedDispatcher.addCallback(this) {
      if (fullscreen.hide(notifyWebView = true)) return@addCallback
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
      if (app.webApp.blockTrackers) {
        blockMatcher = blocklist.ensureLoaded()
        firstPartyDomain = app.webApp.startUrl.toUri().host?.let(LinkPolicy::registrableDomain)
      }
      val icon = app.webApp.iconPath?.let { iconStore.load(it) }
      showWebApp(app, icon, webViewState)
    }
  }

  @SuppressLint("RequiresFeature") // MULTI_PROFILE checked in onCreate.
  private fun showWebApp(app: WebAppWithContainer, icon: Bitmap?, savedState: Bundle?) {
    val webApp = app.webApp
    this.app = webApp
    setTaskDescription(webApp.title, icon)

    // FR-56: a dark theme makes the WebView render dark (prefers-color-scheme + darkening).
    // Must be applied before the WebView is created, as it reads the context theme.
    if (webApp.forceDark) setTheme(R.style.Theme_Webshelf_WebApp_Dark)
    val darkUi =
      webApp.forceDark ||
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    val profile = containerProfiles.getOrCreate(app.container.profileName)
    this.profile = profile
    userAgent = UserAgents.resolve(webApp.userAgentMode, webApp.customUserAgent, WebSettings.getDefaultUserAgent(this))
    extraDomains = LinkPolicy.parseDomains(webApp.extraAllowedDomains)
    // Service worker requests ignore the custom user agent, so such web apps run without them.
    serviceWorkerBlocker = userAgent?.let { ServiceWorkerBlocker(this, profile) }

    val wv = createWebView(isPopover = false)
    wv.webViewClient = MainClient()
    webView = wv

    // FR-26: system bar areas use the site's theme color, with matching icon contrast.
    val barColor = webApp.themeColor.takeUnless { webApp.forceDark } ?: if (darkUi) Color.BLACK else Color.WHITE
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
      val startUrl = webApp.startUrl
      if (serviceWorkerBlocker?.clearOnce(startUrl) == true) {
        wv.postDelayed({ wv.loadUrl(startUrl) }, ServiceWorkerBlocker.CLEAR_DELAY_MS)
      } else {
        wv.loadUrl(startUrl)
      }
    }
  }

  /** A WebView bound to the web app's container with its settings (main view and popovers). */
  @SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
  private fun createWebView(isPopover: Boolean): WebView {
    val webApp = checkNotNull(app)
    val profile = checkNotNull(profile)
    val wv = WebView(this)
    // Must happen before any other use of this WebView instance.
    WebViewCompat.setProfile(wv, profile.name)
    wv.settings.apply {
      javaScriptEnabled = true
      domStorageEnabled = true
      mediaPlaybackRequiresUserGesture = true
      // window.open / target=_blank create real windows (shown in the popover) so login popups
      // keep their opener; popovers themselves don't open further windows.
      setSupportMultipleWindows(!isPopover)

      // FR-53: user agent; desktop mode also needs a desktop-sized viewport.
      userAgent?.let { userAgentString = it }
      if (webApp.userAgentMode == UserAgentMode.DESKTOP) {
        useWideViewPort = true
        loadWithOverviewMode = true
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
      }
    }
    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
      WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, webApp.forceDark)
    }
    // FR-23: third-party cookies are required by many login flows.
    profile.cookieManager.setAcceptCookie(true)
    profile.cookieManager.setAcceptThirdPartyCookies(wv, true)
    serviceWorkerBlocker?.install(wv)
    wv.setDownloadListener { url, ua, contentDisposition, mimeType, _ ->
      Downloads.enqueue(this, profile, url, ua, contentDisposition, mimeType)
    }
    wv.webChromeClient = ChromeClient(isPopover)
    return wv
  }

  // --- FR-24: external links & popups ---------------------------------------------------------

  private fun showPopover(url: String?): PopoverDialog {
    popover?.dismiss()
    val child = createWebView(isPopover = true)
    child.webViewClient = PopoverClient()
    val dialog =
      PopoverDialog(
        this,
        child,
        onOpenInBrowser = ::openInBrowser,
        onDismissed = { if (popover === it) popover = null },
      )
    popover = dialog
    dialog.show()
    url?.let {
      dialog.update(url = it)
      child.loadUrl(it)
    }
    return dialog
  }

  private fun handleExternalLink(url: String): Boolean =
    when (app?.externalLinkMode ?: ExternalLinkMode.POPOVER) {
      ExternalLinkMode.IN_APP -> false
      ExternalLinkMode.POPOVER -> {
        showPopover(url)
        true
      }
      ExternalLinkMode.BROWSER -> {
        openInBrowser(url)
        true
      }
    }

  private fun openInBrowser(url: String) {
    try {
      startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (_: ActivityNotFoundException) {
      Toast.makeText(this, R.string.webapp_no_handler, Toast.LENGTH_SHORT).show()
    }
  }

  /**
   * FR-60: answers requests to blocklisted hosts (and their subdomains) with an empty response.
   * Main-frame navigations and the web app's own domain are never blocked.
   */
  private fun blockIfListed(request: WebResourceRequest): WebResourceResponse? {
    val matcher = blockMatcher ?: return null
    if (request.isForMainFrame) return null
    val host = request.url.host ?: return null
    if (!matcher.isBlocked(host)) return null
    if (LinkPolicy.registrableDomain(host) == firstPartyDomain) return null
    // Off by default; enable with: adb shell setprop log.tag.WebshelfBlock DEBUG
    if (Log.isLoggable(BLOCK_LOG_TAG, Log.DEBUG)) Log.d(BLOCK_LOG_TAG, "Blocked $host")
    return WebResourceResponse("text/plain", "utf-8", 204, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
  }

  private inner class MainClient : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
      blockIfListed(request)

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
        "http",
        "https" -> {
          val webApp = app ?: return false
          val external =
            LinkPolicy.isExternal(
              url = url.toString(),
              startUrl = webApp.startUrl,
              extraDomains = extraDomains,
              isMainFrame = request.isForMainFrame,
              hasGesture = request.hasGesture(),
              isRedirect = request.isRedirect,
            )
          external && handleExternalLink(url.toString())
        }
        else -> {
          openExternally(url)
          true
        }
      }
    }
  }

  /** Inside the popover everything web stays there; only non-web schemes leave. */
  private inner class PopoverClient : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
      blockIfListed(request)

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
      val url = request.url
      return when (url.scheme?.lowercase()) {
        "http",
        "https" -> false
        else -> {
          openExternally(url)
          true
        }
      }
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
      if (view === popover?.webView) popover?.update(url = url)
    }
  }

  // --- FR-23: permissions, uploads, fullscreen, popups -----------------------------------------

  private inner class ChromeClient(private val isPopover: Boolean) : WebChromeClient() {

    override fun onPermissionRequest(request: PermissionRequest) {
      permissions?.onPermissionRequest(request) ?: request.deny()
    }

    override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
      permissions?.onGeolocationPrompt(origin, callback) ?: callback.invoke(origin, false, false)
    }

    override fun onShowFileChooser(
      webView: WebView,
      filePathCallback: ValueCallback<Array<Uri>>,
      fileChooserParams: FileChooserParams,
    ): Boolean = fileChooser.show(filePathCallback, fileChooserParams)

    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
      val targetWindow = if (isPopover) popover?.window else window
      if (targetWindow == null) callback.onCustomViewHidden()
      else fullscreen.show(targetWindow, view, callback)
    }

    override fun onHideCustomView() {
      fullscreen.hide(notifyWebView = false)
    }

    override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
      if (isPopover) return false
      val dialog = showPopover(url = null)
      (resultMsg.obj as WebView.WebViewTransport).webView = dialog.webView
      resultMsg.sendToTarget()
      return true
    }

    override fun onCloseWindow(window: WebView) {
      if (window === popover?.webView) popover?.dismiss()
    }

    override fun onReceivedTitle(view: WebView, title: String?) {
      if (isPopover && view === popover?.webView) popover?.update(title = title.orEmpty())
    }

    override fun onProgressChanged(view: WebView, newProgress: Int) {
      if (isPopover && view === popover?.webView) popover?.update(url = view.url, progress = newProgress)
    }
  }

  // --- Lifecycle --------------------------------------------------------------------------------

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
    fullscreen.hide(notifyWebView = false)
    popover?.dismiss()
    webView?.destroy()
    webView = null
    super.onDestroy()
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
    private const val BLOCK_LOG_TAG = "WebshelfBlock"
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
