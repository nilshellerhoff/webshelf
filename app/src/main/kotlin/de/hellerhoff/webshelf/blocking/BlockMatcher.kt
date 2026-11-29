package de.hellerhoff.webshelf.blocking

/**
 * Host-based blocklist lookup (FR-60, FR-63).
 *
 * Domains are stored as a sorted array of 64-bit FNV-1a hashes (~8 bytes per domain instead of a
 * String object each); a lookup checks the host and each parent domain with a binary search.
 * Hash collisions between ~100k domains and real hosts are negligible at 64 bits.
 */
class BlockMatcher(private val sortedHashes: LongArray) {

  val size: Int
    get() = sortedHashes.size

  /** True if [host] or any of its parent domains (e.g. "ads.example.com" → "example.com") is listed. */
  fun isBlocked(host: String): Boolean {
    if (sortedHashes.isEmpty()) return false
    var h = host.lowercase().trimEnd('.')
    while (true) {
      if (sortedHashes.binarySearch(hash(h)) >= 0) return true
      val dot = h.indexOf('.')
      if (dot < 0) return false
      h = h.substring(dot + 1)
      // Never match a bare TLD such as "com".
      if (!h.contains('.')) return false
    }
  }

  fun hashes(): LongArray = sortedHashes

  companion object {
    val EMPTY = BlockMatcher(LongArray(0))

    fun of(domains: Sequence<String>): BlockMatcher {
      val hashes = domains.map(::hash).toList().toLongArray()
      hashes.sort()
      return BlockMatcher(distinctSorted(hashes))
    }

    fun hash(s: String): Long {
      var h = -0x340d631b7bdddcdbL // FNV-1a 64 offset basis
      for (c in s) {
        h = h xor c.code.toLong()
        h *= 0x100000001b3L
      }
      return h
    }

    private fun distinctSorted(a: LongArray): LongArray {
      if (a.isEmpty()) return a
      var n = 1
      for (i in 1 until a.size) if (a[i] != a[n - 1]) a[n++] = a[i]
      return a.copyOf(n)
    }
  }
}

/** Parses hosts-file lines ("0.0.0.0 ads.example.com # comment") into domains (FR-61). */
object HostsParser {
  private val ignored = setOf("localhost", "localhost.localdomain", "local", "broadcasthost", "ip6-localhost", "0.0.0.0")

  fun domains(lines: Sequence<String>): Sequence<String> =
    lines.mapNotNull { raw ->
      val line = raw.substringBefore('#').trim()
      if (line.isEmpty()) return@mapNotNull null
      val parts = line.split(' ', '\t').filter { it.isNotEmpty() }
      if (parts.size < 2) return@mapNotNull null
      val ip = parts[0]
      if (ip != "0.0.0.0" && ip != "127.0.0.1") return@mapNotNull null
      val domain = parts[1].lowercase().trimEnd('.')
      domain.takeIf { it !in ignored && it.contains('.') }
    }
}
