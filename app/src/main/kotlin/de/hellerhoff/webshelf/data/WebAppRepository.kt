package de.hellerhoff.webshelf.data

import androidx.room.withTransaction
import de.hellerhoff.webshelf.data.db.ContainerDao
import de.hellerhoff.webshelf.data.db.ContainerEntity
import de.hellerhoff.webshelf.data.db.WebAppDao
import de.hellerhoff.webshelf.data.db.WebAppEntity
import de.hellerhoff.webshelf.data.db.WebAppWithContainer
import de.hellerhoff.webshelf.data.db.WebshelfDatabase
import de.hellerhoff.webshelf.icons.IconStore
import de.hellerhoff.webshelf.shortcuts.WebAppShortcuts
import de.hellerhoff.webshelf.web.metadata.SiteMetadata
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class WebAppRepository
@Inject
constructor(
  private val db: WebshelfDatabase,
  private val webAppDao: WebAppDao,
  private val containerDao: ContainerDao,
  private val iconStore: IconStore,
  private val shortcuts: WebAppShortcuts,
) {
  fun observeWebApps(): Flow<List<WebAppEntity>> = webAppDao.observeAll()

  suspend fun get(id: Long): WebAppEntity? = webAppDao.get(id)

  suspend fun getWithContainer(id: Long): WebAppWithContainer? = webAppDao.getWithContainer(id)

  /** Adds a web app in a new, dedicated container (FR-4, FR-41) with fetched metadata (FR-2). */
  suspend fun addWebApp(title: String, startUrl: String, metadata: SiteMetadata): WebAppEntity {
    val iconPath = metadata.icon?.let { iconStore.save(it) }
    return db.withTransaction {
      val now = System.currentTimeMillis()
      val containerId =
        containerDao.insert(
          ContainerEntity(name = title, profileName = "ws-${UUID.randomUUID()}", createdAt = now)
        )
      val app =
        WebAppEntity(
          title = title,
          startUrl = startUrl,
          containerId = containerId,
          createdAt = now,
          iconPath = iconPath,
          iconMaskable = metadata.iconMaskable && iconPath != null,
          themeColor = metadata.themeColor,
        )
      app.copy(id = webAppDao.insert(app))
    }
  }

  /**
   * Deletes a web app, its icon and disables its shortcut (FR-32). If it was the last web app in
   * its container, the container is deleted too (FR-44); the WebView profile itself is removed by
   * [de.hellerhoff.webshelf.web.ContainerProfiles.deleteUnreferenced].
   */
  suspend fun deleteWebApp(id: Long) {
    val app =
      db.withTransaction {
        val app = webAppDao.get(id) ?: return@withTransaction null
        webAppDao.delete(id)
        if (webAppDao.countInContainer(app.containerId) == 0) containerDao.delete(app.containerId)
        app
      } ?: return
    shortcuts.disable(id)
    iconStore.delete(app.iconPath)
  }

  suspend fun referencedProfileNames(): Set<String> = containerDao.allProfileNames().toSet()
}
