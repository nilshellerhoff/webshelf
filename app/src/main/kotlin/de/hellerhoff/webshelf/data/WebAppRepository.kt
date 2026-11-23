package de.hellerhoff.webshelf.data

import androidx.room.withTransaction
import de.hellerhoff.webshelf.data.db.ContainerDao
import de.hellerhoff.webshelf.data.db.ContainerEntity
import de.hellerhoff.webshelf.data.db.WebAppDao
import de.hellerhoff.webshelf.data.db.WebAppEntity
import de.hellerhoff.webshelf.data.db.WebAppWithContainer
import de.hellerhoff.webshelf.data.db.WebshelfDatabase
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
) {
  fun observeWebApps(): Flow<List<WebAppEntity>> = webAppDao.observeAll()

  suspend fun getWithContainer(id: Long): WebAppWithContainer? = webAppDao.getWithContainer(id)

  /** Adds a web app in a new, dedicated container (FR-4, FR-41). */
  suspend fun addWebApp(title: String, startUrl: String): Long =
    db.withTransaction {
      val now = System.currentTimeMillis()
      val containerId =
        containerDao.insert(
          ContainerEntity(name = title, profileName = "ws-${UUID.randomUUID()}", createdAt = now)
        )
      webAppDao.insert(
        WebAppEntity(title = title, startUrl = startUrl, containerId = containerId, createdAt = now)
      )
    }

  /**
   * Deletes a web app. If it was the last web app in its container, the container is deleted too
   * (FR-44). The underlying WebView profile is removed by [ContainerProfiles.deleteUnreferenced].
   */
  suspend fun deleteWebApp(id: Long) {
    db.withTransaction {
      val app = webAppDao.get(id) ?: return@withTransaction
      webAppDao.delete(id)
      if (webAppDao.countInContainer(app.containerId) == 0) containerDao.delete(app.containerId)
    }
  }

  suspend fun referencedProfileNames(): Set<String> = containerDao.allProfileNames().toSet()
}
