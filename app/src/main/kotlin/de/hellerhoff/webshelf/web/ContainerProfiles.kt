package de.hellerhoff.webshelf.web

import android.annotation.SuppressLint
import android.util.Log
import androidx.annotation.MainThread
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Maps Webshelf containers onto androidx.webkit WebView profiles (NFR-2). All ProfileStore calls
 * must happen on the main thread.
 */
@Singleton
@SuppressLint("RequiresFeature") // Callers check isSupported() first.
class ContainerProfiles @Inject constructor() {

  fun isSupported(): Boolean = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

  @MainThread
  fun getOrCreate(profileName: String): Profile =
    ProfileStore.getInstance().getOrCreateProfile(profileName)

  /**
   * Deletes all WebView profiles that no container references anymore. Profiles still in use by a
   * live WebView cannot be deleted; they are retried on the next call.
   */
  @MainThread
  fun deleteUnreferenced(referenced: Set<String>) {
    if (!isSupported()) return
    val store = ProfileStore.getInstance()
    store.allProfileNames
      .filter { it != Profile.DEFAULT_PROFILE_NAME && it !in referenced }
      .forEach { name ->
        runCatching { store.deleteProfile(name) }
          .onFailure { Log.i(TAG, "Profile $name not deleted yet: ${it.message}") }
      }
  }

  private companion object {
    const val TAG = "ContainerProfiles"
  }
}
