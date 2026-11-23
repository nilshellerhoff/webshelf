package de.hellerhoff.webshelf.web.metadata

import de.hellerhoff.webshelf.web.metadata.IconCandidate.Source
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataParserTest {

  private val html =
    """
    <html><head>
      <title>  Inbox – Example   Mail </title>
      <meta property="og:site_name" content="Example Mail">
      <meta name="theme-color" content="#111111" media="(prefers-color-scheme: dark)">
      <meta name="theme-color" content="#1a73e8">
      <link rel="manifest" href="/app.webmanifest">
      <link rel="icon" href="/favicon-32.png" sizes="32x32">
      <link rel="icon" href="/logo.svg" type="image/svg+xml">
      <link rel="apple-touch-icon" href="https://cdn.example.com/touch.png">
    </head></html>
    """
      .trimIndent()

  @Test
  fun `page metadata is parsed with absolute URLs, svg skipped, light theme color preferred`() {
    val page = MetadataParser.parsePage(Jsoup.parse(html, "https://mail.example.com/inbox"))
    assertEquals("Inbox – Example Mail", page.title)
    assertEquals("Example Mail", page.siteName)
    assertEquals(0xFF1A73E8.toInt(), page.themeColor)
    assertEquals("https://mail.example.com/app.webmanifest", page.manifestUrl)
    assertEquals(
      listOf(
        IconCandidate("https://mail.example.com/favicon-32.png", 32, false, Source.LINK_ICON),
        IconCandidate("https://cdn.example.com/touch.png", 0, false, Source.APPLE_TOUCH),
      ),
      page.icons,
    )
  }

  @Test
  fun `manifest icons resolve relative to the manifest and detect maskable`() {
    val manifest =
      MetadataParser.parseManifest(
        """
        {"name": "Example Mail", "short_name": "Mail", "theme_color": "rgb(26, 115, 232)",
         "icons": [
           {"src": "icons/192.png", "sizes": "192x192"},
           {"src": "icons/m512.png", "sizes": "512x512", "purpose": "maskable"},
           {"src": "icons/any.svg", "sizes": "any", "type": "image/svg+xml"}
         ]}
        """,
        "https://mail.example.com/static/app.webmanifest",
      )!!
    assertEquals("Mail", manifest.shortName)
    assertEquals(0xFF1A73E8.toInt(), manifest.themeColor)
    assertEquals(
      listOf(
        IconCandidate("https://mail.example.com/static/icons/192.png", 192, false, Source.MANIFEST),
        IconCandidate("https://mail.example.com/static/icons/m512.png", 512, true, Source.MANIFEST),
      ),
      manifest.icons,
    )
  }

  @Test
  fun `invalid manifest returns null`() {
    assertNull(MetadataParser.parseManifest("not json", "https://a.de/m.json"))
  }

  @Test
  fun `title prefers manifest short name, then name, site name, title`() {
    val page = PageMeta(title = "T", siteName = "S")
    assertEquals("Short", MetadataParser.chooseTitle(ManifestMeta(name = "N", shortName = "Short"), page))
    assertEquals("N", MetadataParser.chooseTitle(ManifestMeta(name = "N"), page))
    assertEquals("S", MetadataParser.chooseTitle(null, page))
    assertEquals("T", MetadataParser.chooseTitle(null, PageMeta(title = "T")))
  }

  @Test
  fun `ranking prefers large maskable icons, drops http and duplicates`() {
    val ranked =
      MetadataParser.rankIcons(
        listOf(
          IconCandidate("https://a.de/favicon.ico", 0, false, Source.FAVICON_ICO),
          IconCandidate("https://a.de/192.png", 192, false, Source.MANIFEST),
          IconCandidate("http://a.de/insecure.png", 512, false, Source.MANIFEST),
          IconCandidate("https://a.de/m.png", 192, true, Source.MANIFEST),
          IconCandidate("https://a.de/touch.png", 0, false, Source.APPLE_TOUCH),
          IconCandidate("https://a.de/192.png", 192, false, Source.LINK_ICON),
        )
      )
    assertEquals(
      listOf("https://a.de/m.png", "https://a.de/192.png", "https://a.de/touch.png", "https://a.de/favicon.ico"),
      ranked.map { it.url },
    )
  }

  @Test
  fun `sizes parsing handles multiple and any`() {
    assertEquals(48, MetadataParser.parseSizes("16x16 32x32 48x48"))
    assertEquals(512, MetadataParser.parseSizes("any"))
    assertEquals(0, MetadataParser.parseSizes(""))
  }

  @Test
  fun `css colors`() {
    assertEquals(0xFFFFFFFF.toInt(), CssColor.parse("#fff"))
    assertEquals(0xFF112233.toInt(), CssColor.parse("#112233cc"))
    assertEquals(0xFF000000.toInt(), CssColor.parse("black"))
    assertNull(CssColor.parse("hsl(10, 20%, 30%)"))
    assertNull(CssColor.parse("#12"))
    assertTrue(CssColor.isLight(0xFFFFFFFF.toInt()))
  }
}
