package de.hellerhoff.webshelf.web

import de.hellerhoff.webshelf.web.UrlNormalizer.Result
import org.junit.Assert.assertEquals
import org.junit.Test

class UrlNormalizerTest {

  @Test
  fun `bare domain gets https and root path`() {
    assertEquals(Result.Valid("https://github.com/", "github.com"), UrlNormalizer.normalize("github.com"))
  }

  @Test
  fun `full url keeps path query and fragment, lowercases host`() {
    assertEquals(
      Result.Valid("https://app.example.com/inbox?x=1#top", "app.example.com"),
      UrlNormalizer.normalize("  https://App.Example.com/inbox?x=1#top "),
    )
  }

  @Test
  fun `default port is dropped, custom port kept`() {
    assertEquals("https://a.de/", (UrlNormalizer.normalize("https://a.de:443") as Result.Valid).url)
    assertEquals("https://a.de:8443/", (UrlNormalizer.normalize("a.de:8443") as Result.Valid).url)
  }

  @Test
  fun `empty, invalid and http inputs are rejected`() {
    assertEquals(Result.Empty, UrlNormalizer.normalize("   "))
    assertEquals(Result.Invalid, UrlNormalizer.normalize("not a url"))
    assertEquals(Result.Invalid, UrlNormalizer.normalize("intranet"))
    assertEquals(Result.Invalid, UrlNormalizer.normalize("ftp://example.com"))
    assertEquals(Result.InsecureHttp, UrlNormalizer.normalize("http://example.com"))
  }

  @Test
  fun `default title strips www`() {
    assertEquals("github.com", UrlNormalizer.defaultTitle("www.github.com"))
  }
}
