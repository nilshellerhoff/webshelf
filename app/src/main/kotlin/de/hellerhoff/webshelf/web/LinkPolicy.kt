package de.hellerhoff.webshelf.web

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Decides whether a navigation stays inside the web app or counts as an external link (FR-24).
 *
 * Only user-initiated main-frame navigations can be external: redirects and script-initiated
 * navigations always stay in the app, so OAuth/SSO flows through arbitrary identity providers
 * keep working.
 */
object LinkPolicy {

  /** Identity providers that stay in-app even when the user taps a "Sign in with …" link. */
  val AUTH_DOMAINS =
    listOf(
      "accounts.google.com",
      "login.microsoftonline.com",
      "login.microsoft.com",
      "login.live.com",
      "account.live.com",
      "appleid.apple.com",
      "auth0.com",
      "okta.com",
      "oktapreview.com",
      "onelogin.com",
      "duosecurity.com",
    )

  /** eTLD+1, e.g. "mail.example.co.uk" -> "example.co.uk"; the host itself if unknown. */
  fun registrableDomain(host: String): String =
    "https://$host/".toHttpUrlOrNull()?.topPrivateDomain() ?: host

  /**
   * @param domainOf eTLD+1 resolver; defaults to the public suffix list (replaceable in JVM unit
   *   tests, where OkHttp's Android asset-based list is unavailable).
   */
  fun isExternal(
    url: String,
    startUrl: String,
    extraDomains: List<String>,
    isMainFrame: Boolean,
    hasGesture: Boolean,
    isRedirect: Boolean,
    domainOf: (String) -> String = ::registrableDomain,
  ): Boolean {
    if (!isMainFrame || isRedirect || !hasGesture) return false
    val host = hostOf(url) ?: return false
    val startHost = hostOf(startUrl) ?: return false
    if (domainOf(host) == domainOf(startHost)) return false
    return (extraDomains + AUTH_DOMAINS).none { matches(host, it) }
  }

  /** Parses the user's extra domains (FR-55): separated by commas or whitespace. */
  fun parseDomains(text: String): List<String> =
    text
      .split(',', ' ', '\n', '\t', ';')
      .map { it.trim().lowercase().removePrefix("https://").removePrefix("http://").substringBefore('/').removePrefix("*.") }
      .filter { it.isNotEmpty() }
      .distinct()

  private fun matches(host: String, domain: String) = host == domain || host.endsWith(".$domain")

  private fun hostOf(url: String): String? = url.toHttpUrlOrNull()?.host
}
