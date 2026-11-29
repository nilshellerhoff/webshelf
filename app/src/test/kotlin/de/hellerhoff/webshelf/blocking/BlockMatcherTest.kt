package de.hellerhoff.webshelf.blocking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockMatcherTest {

  private val hosts =
    """
    # Title: test
    127.0.0.1 localhost
    0.0.0.0 0.0.0.0
    0.0.0.0 doubleclick.net
    0.0.0.0   tracker.example.com   # inline comment
    127.0.0.1 ADS.Example.org.
    ::1 ip6.example.com
    0.0.0.0 doubleclick.net
    garbage line
    """
      .trimIndent()

  @Test
  fun `hosts file is parsed`() {
    assertEquals(
      listOf("doubleclick.net", "tracker.example.com", "ads.example.org", "doubleclick.net"),
      HostsParser.domains(hosts.lineSequence()).toList(),
    )
  }

  @Test
  fun `matches host and subdomains but not parents or siblings`() {
    val m = BlockMatcher.of(HostsParser.domains(hosts.lineSequence()))
    assertEquals(3, m.size)
    assertTrue(m.isBlocked("doubleclick.net"))
    assertTrue(m.isBlocked("stats.g.doubleclick.net"))
    assertTrue(m.isBlocked("TRACKER.example.com"))
    assertFalse(m.isBlocked("example.com"))
    assertFalse(m.isBlocked("www.example.com"))
    assertFalse(m.isBlocked("net"))
    assertFalse(BlockMatcher.EMPTY.isBlocked("doubleclick.net"))
  }
}
