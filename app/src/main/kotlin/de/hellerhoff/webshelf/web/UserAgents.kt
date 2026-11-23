package de.hellerhoff.webshelf.web

import de.hellerhoff.webshelf.data.db.UserAgentMode

/** Resolves the user agent string for a web app (FR-53). */
object UserAgents {

  private val chromeVersion = Regex("""Chrome/([\d.]+)""")
  private val versionToken = Regex("""Version/[\d.]+ """)

  /** @return the user agent to set, or null to keep the WebView default. */
  fun resolve(mode: UserAgentMode, custom: String?, systemUserAgent: String): String? =
    when (mode) {
      UserAgentMode.SYSTEM -> null
      UserAgentMode.MOBILE -> mobile(systemUserAgent)
      UserAgentMode.DESKTOP -> desktop(systemUserAgent)
      UserAgentMode.CUSTOM -> custom?.trim()?.ifEmpty { null }
    }

  /** The WebView UA without the "wv" and "Version/x" markers, i.e. what mobile Chrome sends. */
  fun mobile(systemUserAgent: String): String =
    systemUserAgent.replace("; wv)", ")").replace(versionToken, "")

  /** A desktop Chrome UA (Linux) using the WebView's Chrome version. */
  fun desktop(systemUserAgent: String): String {
    val version = chromeVersion.find(systemUserAgent)?.groupValues?.get(1) ?: "130.0.0.0"
    return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$version Safari/537.36"
  }
}
