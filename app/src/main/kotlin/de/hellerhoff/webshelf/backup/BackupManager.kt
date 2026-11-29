package de.hellerhoff.webshelf.backup

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import de.hellerhoff.webshelf.data.AppSettings
import de.hellerhoff.webshelf.data.db.ContainerDao
import de.hellerhoff.webshelf.data.db.ContainerEntity
import de.hellerhoff.webshelf.data.db.ExternalLinkMode
import de.hellerhoff.webshelf.data.db.UserAgentMode
import de.hellerhoff.webshelf.data.db.WebAppDao
import de.hellerhoff.webshelf.data.db.WebAppEntity
import de.hellerhoff.webshelf.icons.IconStore
import de.hellerhoff.webshelf.web.UrlNormalizer
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupFile(
  val format: Int = FORMAT,
  val exportedAt: Long,
  val settings: BackupSettings,
  val containers: List<BackupContainer>,
  val webApps: List<BackupWebApp>,
) {
  companion object {
    const val FORMAT = 1
  }
}

@Serializable data class BackupSettings(val blockTrackersByDefault: Boolean = true)

@Serializable data class BackupContainer(val id: Long, val name: String)

@Serializable
data class BackupWebApp(
  val title: String,
  val startUrl: String,
  val containerId: Long,
  /** Zip entry name of the icon PNG, null for a letter icon. */
  val icon: String? = null,
  val iconMaskable: Boolean = false,
  val themeColor: Int? = null,
  val userAgentMode: String = UserAgentMode.SYSTEM.name,
  val customUserAgent: String? = null,
  val forceDark: Boolean = false,
  val externalLinkMode: String = ExternalLinkMode.POPOVER.name,
  val extraAllowedDomains: String = "",
  val blockTrackers: Boolean = true,
)

data class ImportResult(val imported: Int, val skipped: Int)

/**
 * Export/import of web apps, containers, icons and settings as a zip (FR-70 – FR-72). Logins,
 * cookies and site data are never exported; imported containers start empty.
 */
@Singleton
class BackupManager
@Inject
constructor(
  @ApplicationContext private val context: Context,
  private val webAppDao: WebAppDao,
  private val containerDao: ContainerDao,
  private val iconStore: IconStore,
  private val settings: AppSettings,
) {
  private val json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  suspend fun export(target: Uri): Int =
    withContext(Dispatchers.IO) {
      val apps = webAppDao.getAll()
      val usedContainers = apps.map { it.containerId }.toSet()
      val containers = containerDao.getAll().filter { it.id in usedContainers }
      val icons = mutableMapOf<String, File>()
      val backup =
        BackupFile(
          exportedAt = System.currentTimeMillis(),
          settings = BackupSettings(blockTrackersByDefault = settings.blockTrackersByDefault()),
          containers = containers.map { BackupContainer(it.id, it.name) },
          webApps =
            apps.map { app ->
              val iconFile = app.iconPath?.let(::File)?.takeIf { it.isFile }
              val iconEntry = iconFile?.let { "icons/${app.id}.png".also { name -> icons[name] = it } }
              BackupWebApp(
                title = app.title,
                startUrl = app.startUrl,
                containerId = app.containerId,
                icon = iconEntry,
                iconMaskable = app.iconMaskable,
                themeColor = app.themeColor,
                userAgentMode = app.userAgentMode.name,
                customUserAgent = app.customUserAgent,
                forceDark = app.forceDark,
                externalLinkMode = app.externalLinkMode.name,
                extraAllowedDomains = app.extraAllowedDomains,
                blockTrackers = app.blockTrackers,
              )
            },
        )
      val out = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("Cannot write $target")
      ZipOutputStream(out.buffered()).use { zip ->
        zip.putNextEntry(ZipEntry(JSON_ENTRY))
        zip.write(json.encodeToString(BackupFile.serializer(), backup).toByteArray())
        zip.closeEntry()
        icons.forEach { (name, file) ->
          zip.putNextEntry(ZipEntry(name))
          file.inputStream().use { it.copyTo(zip) }
          zip.closeEntry()
        }
      }
      apps.size
    }

  /** Adds web apps from a backup; apps whose start URL already exists are skipped (FR-72). */
  suspend fun import(source: Uri): ImportResult =
    withContext(Dispatchers.IO) {
      val entries = readZip(source)
      val backup =
        entries[JSON_ENTRY]?.let { json.decodeFromString(BackupFile.serializer(), it.decodeToString()) }
          ?: throw IOException("Not a Webshelf backup")
      if (backup.format > BackupFile.FORMAT) throw IOException("Backup is from a newer Webshelf version")

      settings.setBlockTrackersByDefault(backup.settings.blockTrackersByDefault)
      val containerNames = backup.containers.associate { it.id to it.name }
      val existingUrls = webAppDao.getAll().map { it.startUrl }.toMutableSet()
      val newContainerIds = mutableMapOf<Long, Long>()
      var imported = 0
      var skipped = 0
      for (app in backup.webApps) {
        val url = (UrlNormalizer.normalize(app.startUrl) as? UrlNormalizer.Result.Valid)?.url
        if (url == null || url in existingUrls) {
          skipped++
          continue
        }
        val iconPath =
          app.icon
            ?.let { entries[it] }
            ?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            ?.let { iconStore.save(it) }
        val now = System.currentTimeMillis()
        // Containers are recreated empty, and only if a web app actually uses them.
        val containerId =
          newContainerIds.getOrPut(app.containerId) {
            containerDao.insert(
              ContainerEntity(
                name = containerNames[app.containerId] ?: app.title,
                profileName = "ws-${UUID.randomUUID()}",
                createdAt = now,
              )
            )
          }
        webAppDao.insert(
          WebAppEntity(
            title = app.title,
            startUrl = url,
            containerId = containerId,
            createdAt = now,
            iconPath = iconPath,
            iconMaskable = app.iconMaskable && iconPath != null,
            themeColor = app.themeColor,
            userAgentMode = enumOr(app.userAgentMode, UserAgentMode.SYSTEM),
            customUserAgent = app.customUserAgent,
            forceDark = app.forceDark,
            externalLinkMode = enumOr(app.externalLinkMode, ExternalLinkMode.POPOVER),
            extraAllowedDomains = app.extraAllowedDomains,
            blockTrackers = app.blockTrackers,
          )
        )
        existingUrls += url
        imported++
      }
      ImportResult(imported, skipped)
    }

  /** Reads the JSON and icon entries; anything else or oversized is ignored. */
  private fun readZip(source: Uri): Map<String, ByteArray> {
    val input = context.contentResolver.openInputStream(source) ?: throw IOException("Cannot read $source")
    val entries = mutableMapOf<String, ByteArray>()
    ZipInputStream(input.buffered()).use { zip ->
      while (true) {
        val entry = zip.nextEntry ?: break
        val name = entry.name
        if (!entry.isDirectory && (name == JSON_ENTRY || ICON_ENTRY.matches(name))) {
          val bytes = zip.readNBytesCompat(MAX_ENTRY_BYTES + 1)
          if (bytes.size <= MAX_ENTRY_BYTES) entries[name] = bytes
        }
        zip.closeEntry()
      }
    }
    return entries
  }

  private fun ZipInputStream.readNBytesCompat(limit: Int): ByteArray {
    val buffer = java.io.ByteArrayOutputStream()
    val chunk = ByteArray(8192)
    while (buffer.size() < limit) {
      val n = read(chunk, 0, minOf(chunk.size, limit - buffer.size()))
      if (n < 0) break
      buffer.write(chunk, 0, n)
    }
    return buffer.toByteArray()
  }

  private inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
    runCatching { enumValueOf<E>(name) }.getOrDefault(default)

  companion object {
    private const val JSON_ENTRY = "webshelf.json"
    private val ICON_ENTRY = Regex("""icons/\d+\.png""")
    private const val MAX_ENTRY_BYTES = 5 * 1024 * 1024
  }
}
