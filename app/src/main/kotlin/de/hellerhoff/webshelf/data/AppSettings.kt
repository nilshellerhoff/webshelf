package de.hellerhoff.webshelf.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "settings")

/** Global settings (section 3.9), stored in DataStore (NFR-5). */
@Singleton
class AppSettings @Inject constructor(@ApplicationContext private val context: Context) {

  /** FR-57 default for newly added web apps (open point 1: on). */
  val blockTrackersByDefault: Flow<Boolean> =
    context.settingsStore.data.map { it[BLOCK_TRACKERS_DEFAULT] ?: true }

  suspend fun blockTrackersByDefault(): Boolean = blockTrackersByDefault.first()

  suspend fun setBlockTrackersByDefault(value: Boolean) {
    context.settingsStore.edit { it[BLOCK_TRACKERS_DEFAULT] = value }
  }

  private companion object {
    val BLOCK_TRACKERS_DEFAULT = booleanPreferencesKey("block_trackers_default")
  }
}
