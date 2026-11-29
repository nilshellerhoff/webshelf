package de.hellerhoff.webshelf.data

import androidx.room.withTransaction
import de.hellerhoff.webshelf.data.db.ContainerDao
import de.hellerhoff.webshelf.data.db.ContainerEntity
import de.hellerhoff.webshelf.data.db.ContainerWithApps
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

/** Icon change requested in the edit screen (FR-51). */
sealed interface IconChange {
  data object None : IconChange

  data object Letter : IconChange

  data class Bitmap(val bitmap: android.graphics.Bitmap, val maskable: Boolean) : IconChange
}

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

  fun observeContainers(): Flow<List<ContainerEntity>> = containerDao.observeAll()

  fun observeContainersWithApps(): Flow<List<ContainerWithApps>> = containerDao.observeAllWithApps()

  suspend fun get(id: Long): WebAppEntity? = webAppDao.get(id)

  suspend fun getWithContainer(id: Long): WebAppWithContainer? = webAppDao.getWithContainer(id)

  /**
   * Adds a web app with fetched metadata (FR-2). [containerId] null creates a new, dedicated
   * container (FR-4, FR-41); otherwise the web app joins that existing container.
   */
  suspend fun addWebApp(
    title: String,
    startUrl: String,
    metadata: SiteMetadata,
    containerId: Long? = null,
    blockTrackers: Boolean = true,
  ): WebAppEntity {
    val iconPath = metadata.icon?.let { iconStore.save(it) }
    return db.withTransaction {
      val now = System.currentTimeMillis()
      val app =
        WebAppEntity(
          title = title,
          startUrl = startUrl,
          containerId = containerId ?: newContainer(title),
          createdAt = now,
          iconPath = iconPath,
          iconMaskable = metadata.iconMaskable && iconPath != null,
          themeColor = metadata.themeColor,
          blockTrackers = blockTrackers,
        )
      app.copy(id = webAppDao.insert(app))
    }
  }

  /**
   * Saves edited settings (FR-50 – FR-56). [newContainerId] null with [moveToNewContainer] creates
   * a fresh container; a container left without web apps is deleted (FR-44). Returns the saved app.
   */
  suspend fun updateWebApp(
    updated: WebAppEntity,
    iconChange: IconChange,
    themeColor: Int? = updated.themeColor,
    moveToNewContainer: Boolean = false,
  ): WebAppEntity {
    val old = webAppDao.get(updated.id) ?: return updated
    var app = updated.copy(themeColor = themeColor)
    when (iconChange) {
      IconChange.None -> Unit
      IconChange.Letter -> app = app.copy(iconPath = null, iconMaskable = false)
      is IconChange.Bitmap ->
        app = app.copy(iconPath = iconStore.save(iconChange.bitmap), iconMaskable = iconChange.maskable)
    }
    val saved =
      db.withTransaction {
        if (moveToNewContainer) app = app.copy(containerId = newContainer(app.title))
        webAppDao.update(app)
        if (app.containerId != old.containerId) deleteContainerIfEmpty(old.containerId)
        app
      }
    if (saved.iconPath != old.iconPath) iconStore.delete(old.iconPath)
    shortcuts.update(saved)
    return saved
  }

  /**
   * Deletes a web app, its icon and disables its shortcut (FR-32). If it was the last web app in
   * its container, the container is deleted too (FR-44).
   */
  suspend fun deleteWebApp(id: Long) {
    val app =
      db.withTransaction {
        val app = webAppDao.get(id) ?: return@withTransaction null
        webAppDao.delete(id)
        deleteContainerIfEmpty(app.containerId)
        app
      } ?: return
    shortcuts.disable(id)
    iconStore.delete(app.iconPath)
  }

  suspend fun renameContainer(id: Long, name: String) = containerDao.rename(id, name.trim())

  /**
   * Clears all data of a container (FR-43) by switching it to a fresh WebView profile; the old
   * profile is deleted by the profile cleanup. Returns the ids of the affected web apps.
   */
  suspend fun clearContainerData(id: Long): List<Long> =
    db.withTransaction {
      containerDao.setProfileName(id, newProfileName())
      webAppDao.getInContainer(id).map { it.id }
    }

  /**
   * Deletes a container (FR-43). Its web apps each move to a new container of their own (their
   * logins are lost). Returns the ids of the affected web apps.
   */
  suspend fun deleteContainer(id: Long): List<Long> =
    db.withTransaction {
      val apps = webAppDao.getInContainer(id)
      apps.forEach { webAppDao.update(it.copy(containerId = newContainer(it.title))) }
      containerDao.delete(id)
      apps.map { it.id }
    }

  suspend fun referencedProfileNames(): Set<String> = containerDao.allProfileNames().toSet()

  private suspend fun newContainer(name: String): Long =
    containerDao.insert(
      ContainerEntity(name = name, profileName = newProfileName(), createdAt = System.currentTimeMillis())
    )

  private suspend fun deleteContainerIfEmpty(containerId: Long) {
    if (webAppDao.countInContainer(containerId) == 0) containerDao.delete(containerId)
  }

  private fun newProfileName() = "ws-${UUID.randomUUID()}"
}
