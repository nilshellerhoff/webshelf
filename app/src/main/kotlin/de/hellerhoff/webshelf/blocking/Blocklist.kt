package de.hellerhoff.webshelf.blocking

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** What the settings screen shows about the active list (FR-62). */
data class BlocklistInfo(
  val domainCount: Int,
  /** Epoch millis of the last successful download, or null for the bundled list. */
  val updatedAt: Long?,
)

/**
 * Tracker/ad blocklist (FR-60 – FR-63): the bundled StevenBlack hosts list, replaced by weekly
 * downloads. The parsed list is cached as a compact binary file so later starts load in
 * milliseconds.
 */
@Singleton
class Blocklist @Inject constructor(@ApplicationContext private val context: Context) {

  @Volatile private var matcher: BlockMatcher? = null
  private val loadLock = Mutex()
  private val cacheFile = File(context.filesDir, "blocklist.bin")

  private val _info = MutableStateFlow<BlocklistInfo?>(null)
  val info: StateFlow<BlocklistInfo?> = _info.asStateFlow()

  /** Current matcher, or [BlockMatcher.EMPTY] while not loaded yet. Thread-safe. */
  fun current(): BlockMatcher = matcher ?: BlockMatcher.EMPTY

  suspend fun ensureLoaded(): BlockMatcher =
    matcher
      ?: loadLock.withLock {
        matcher
          ?: withContext(Dispatchers.IO) {
            val loaded = readCache() ?: fromBundled()
            matcher = loaded.first
            _info.value = BlocklistInfo(loaded.first.size, loaded.second)
            loaded.first
          }
      }

  /**
   * Downloads and activates the latest list. Keeps the current list if the download fails or
   * looks implausibly small.
   */
  suspend fun update() =
    withContext(Dispatchers.IO) {
      val request = Request.Builder().url(SOURCE_URL).build()
      val newMatcher =
        OkHttpClient().newCall(request).execute().use { response ->
          if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
          response.body.charStream().buffered().useLines { BlockMatcher.of(HostsParser.domains(it)) }
        }
      if (newMatcher.size < MIN_PLAUSIBLE_DOMAINS) throw IOException("List too small: ${newMatcher.size}")
      val now = System.currentTimeMillis()
      writeCache(newMatcher, now)
      loadLock.withLock {
        matcher = newMatcher
        _info.value = BlocklistInfo(newMatcher.size, now)
      }
      Log.i(TAG, "Blocklist updated: ${newMatcher.size} domains")
    }

  private fun fromBundled(): Pair<BlockMatcher, Long?> {
    val m =
      GZIPInputStream(context.assets.open(BUNDLED_ASSET)).bufferedReader().useLines {
        BlockMatcher.of(HostsParser.domains(it))
      }
    writeCache(m, BUNDLED)
    return m to null
  }

  /** Cache format: magic, updatedAt (BUNDLED = bundled list), count, sorted hashes. */
  private fun readCache(): Pair<BlockMatcher, Long?>? =
    runCatching {
        DataInputStream(cacheFile.inputStream().buffered()).use { input ->
          if (input.readInt() != MAGIC) return null
          val updatedAt = input.readLong()
          val hashes = LongArray(input.readInt()) { input.readLong() }
          BlockMatcher(hashes) to updatedAt.takeIf { it != BUNDLED }
        }
      }
      .getOrNull()

  private fun writeCache(m: BlockMatcher, updatedAt: Long) {
    val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
    DataOutputStream(tmp.outputStream().buffered()).use { out ->
      out.writeInt(MAGIC)
      out.writeLong(updatedAt)
      val hashes = m.hashes()
      out.writeInt(hashes.size)
      hashes.forEach(out::writeLong)
    }
    if (!tmp.renameTo(cacheFile)) Log.w(TAG, "Could not write blocklist cache")
  }

  companion object {
    private const val TAG = "Blocklist"
    const val SOURCE_URL = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"
    private const val BUNDLED_ASSET = "blocklist-hosts.gz"
    private const val MAGIC = 0x57534231 // "WSB1"
    private const val BUNDLED = -1L
    private const val MIN_PLAUSIBLE_DOMAINS = 10_000
  }
}
