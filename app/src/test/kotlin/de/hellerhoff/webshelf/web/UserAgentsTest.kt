package de.hellerhoff.webshelf.web

import de.hellerhoff.webshelf.data.db.UserAgentMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UserAgentsTest {
  private val webView =
    "Mozilla/5.0 (Linux; Android 16; sdk_gphone64_x86_64 Build/BP31; wv) AppleWebKit/537.36 " +
      "(KHTML, like Gecko) Version/4.0 Chrome/142.0.7444.0 Mobile Safari/537.36"

  @Test
  fun `system keeps default, custom is trimmed`() {
    assertNull(UserAgents.resolve(UserAgentMode.SYSTEM, null, webView))
    assertEquals("Foo/1", UserAgents.resolve(UserAgentMode.CUSTOM, "  Foo/1 ", webView))
    assertNull(UserAgents.resolve(UserAgentMode.CUSTOM, "  ", webView))
  }

  @Test
  fun `mobile removes webview markers`() {
    assertEquals(
      "Mozilla/5.0 (Linux; Android 16; sdk_gphone64_x86_64 Build/BP31) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/142.0.7444.0 Mobile Safari/537.36",
      UserAgents.resolve(UserAgentMode.MOBILE, null, webView),
    )
  }

  @Test
  fun `desktop uses webview chrome version`() {
    assertEquals(
      "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.7444.0 Safari/537.36",
      UserAgents.resolve(UserAgentMode.DESKTOP, null, webView),
    )
  }
}
