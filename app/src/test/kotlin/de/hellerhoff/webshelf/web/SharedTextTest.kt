package de.hellerhoff.webshelf.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedTextTest {
  @Test
  fun `extracts first url from shared text`() {
    assertEquals(
      "https://github.com/foo/bar",
      SharedText.extractUrl("Check this out: https://github.com/foo/bar. Cool, right?"),
    )
  }

  @Test
  fun `bare domain is accepted, plain text is not`() {
    assertEquals("github.com", SharedText.extractUrl(" github.com "))
    assertNull(SharedText.extractUrl("hello world"))
    assertNull(SharedText.extractUrl(null))
  }
}
