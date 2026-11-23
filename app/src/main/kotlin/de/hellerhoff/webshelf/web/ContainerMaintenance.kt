package de.hellerhoff.webshelf.web

import android.app.ActivityManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.hellerhoff.webshelf.data.WebAppRepository
import de.hellerhoff.webshelf.webapp.WebAppActivity
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Keeps WebView profiles in sync with containers: closes running web apps whose container setup
 * changed, then deletes profiles that no container references anymore (FR-43, FR-44).
 */
@Singleton
class ContainerMaintenance
@Inject
constructor(
  @ApplicationContext private val context: Context,
  private val repository: WebAppRepository,
  private val profiles: ContainerProfiles,
) {

  /** Closes the tasks of the given web apps (they must reload with new settings/profile). */
  fun closeWebApps(webAppIds: Collection<Long>) {
    if (webAppIds.isEmpty()) return
    val am = context.getSystemService(ActivityManager::class.java)
    am.appTasks
      .filter { task ->
        runCatching { WebAppActivity.webAppIdFrom(task.taskInfo?.baseIntent) in webAppIds }.getOrDefault(false)
      }
      .forEach { runCatching { it.finishAndRemoveTask() } }
  }

  /** Closes [closeWebAppIds] and deletes unreferenced profiles. */
  suspend fun cleanUp(closeWebAppIds: Collection<Long> = emptyList()) {
    withContext(Dispatchers.Main) {
      closeWebApps(closeWebAppIds)
      // Destroying the WebViews of closed tasks happens asynchronously; give them a moment.
      if (closeWebAppIds.isNotEmpty()) delay(1_000)
      profiles.deleteUnreferenced(repository.referencedProfileNames())
    }
  }
}
