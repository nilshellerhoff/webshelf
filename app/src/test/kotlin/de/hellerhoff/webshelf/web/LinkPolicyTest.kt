package de.hellerhoff.webshelf.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The real eTLD+1 lookup (public suffix list) needs Android assets and is verified on device;
 * here a simple resolver that knows "co.uk" stands in for it.
 */
class LinkPolicyTest {

  private fun fakeDomain(host: String): String {
    val labels = host.split('.')
    val n = if (host.endsWith(".co.uk")) 3 else 2
    return labels.takeLast(n).joinToString(".")
  }

  private fun external(
    url: String,
    start: String = "https://mail.example.co.uk/inbox",
    extra: List<String> = emptyList(),
    mainFrame: Boolean = true,
    gesture: Boolean = true,
    redirect: Boolean = false,
  ) = LinkPolicy.isExternal(url, start, extra, mainFrame, gesture, redirect, ::fakeDomain)

  @Test
  fun `same registrable domain is in scope`() {
    assertFalse(external("https://calendar.example.co.uk/"))
    assertFalse(external("https://example.co.uk/"))
    assertTrue(external("https://other.co.uk/"))
  }

  @Test
  fun `other domains are external only for user-initiated main-frame navigations`() {
    assertTrue(external("https://github.com/foo"))
    assertFalse(external("https://github.com/foo", gesture = false))
    assertFalse(external("https://github.com/foo", redirect = true))
    assertFalse(external("https://github.com/foo", mainFrame = false))
  }

  @Test
  fun `auth providers and extra domains stay in app`() {
    assertFalse(external("https://accounts.google.com/o/oauth2"))
    assertFalse(external("https://acme.okta.com/login"))
    assertFalse(external("https://sso.acme.com/", extra = listOf("acme.com")))
    assertTrue(external("https://notacme.com/", extra = listOf("acme.com")))
  }

  @Test
  fun `extra domains are parsed leniently`() {
    assertEquals(
      listOf("acme.com", "login.example.org", "foo.net"),
      LinkPolicy.parseDomains("acme.com, https://login.example.org/path\n*.foo.net acme.com"),
    )
  }
}
