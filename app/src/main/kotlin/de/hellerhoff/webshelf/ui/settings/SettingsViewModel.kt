package de.hellerhoff.webshelf.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import de.hellerhoff.webshelf.backup.BackupManager
import de.hellerhoff.webshelf.blocking.Blocklist
import de.hellerhoff.webshelf.blocking.BlocklistInfo
import de.hellerhoff.webshelf.blocking.BlocklistUpdateWorker
import de.hellerhoff.webshelf.data.AppSettings
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SettingsMessage {
  data class Exported(val count: Int) : SettingsMessage

  data class Imported(val imported: Int, val skipped: Int) : SettingsMessage

  data object BackupFailed : SettingsMessage

  data object BlocklistUpdated : SettingsMessage

  data object BlocklistUpdateFailed : SettingsMessage
}

/** Global settings (section 3.9): tracker blocking default, blocklist updates, backup. */
@HiltViewModel
class SettingsViewModel
@Inject
constructor(
  @ApplicationContext private val context: Context,
  private val settings: AppSettings,
  private val blocklist: Blocklist,
  private val backup: BackupManager,
) : ViewModel() {

  val blockTrackersByDefault: StateFlow<Boolean> =
    settings.blockTrackersByDefault.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

  val blocklistInfo: StateFlow<BlocklistInfo?> = blocklist.info

  val updateState: StateFlow<WorkInfo.State?> =
    BlocklistUpdateWorker.manualState(context).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

  private val _message = MutableStateFlow<SettingsMessage?>(null)
  val message: StateFlow<SettingsMessage?> = _message.asStateFlow()

  private var updateRequested = false

  init {
    viewModelScope.launch { blocklist.ensureLoaded() }
    // Report the outcome of an "Update now" started from this screen.
    viewModelScope.launch {
      updateState.collect { state ->
        if (!updateRequested) return@collect
        when (state) {
          WorkInfo.State.SUCCEEDED -> {
            updateRequested = false
            _message.value = SettingsMessage.BlocklistUpdated
          }
          WorkInfo.State.FAILED,
          WorkInfo.State.CANCELLED -> {
            updateRequested = false
            _message.value = SettingsMessage.BlocklistUpdateFailed
          }
          else -> Unit
        }
      }
    }
  }

  fun setBlockTrackersByDefault(value: Boolean) {
    viewModelScope.launch { settings.setBlockTrackersByDefault(value) }
  }

  fun updateBlocklistNow() {
    updateRequested = true
    BlocklistUpdateWorker.runNow(context)
  }

  fun export(uri: Uri) {
    viewModelScope.launch {
      _message.value =
        runCatching { SettingsMessage.Exported(backup.export(uri)) }.getOrElse { SettingsMessage.BackupFailed }
    }
  }

  fun import(uri: Uri) {
    viewModelScope.launch {
      _message.value =
        runCatching { backup.import(uri).let { SettingsMessage.Imported(it.imported, it.skipped) } }
          .getOrElse { SettingsMessage.BackupFailed }
    }
  }

  fun onMessageShown() {
    _message.value = null
  }
}
