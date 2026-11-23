package de.hellerhoff.webshelf.ui.shelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.hellerhoff.webshelf.data.WebAppRepository
import de.hellerhoff.webshelf.data.db.WebAppEntity
import de.hellerhoff.webshelf.web.ContainerProfiles
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ShelfUiState {
  data object Loading : ShelfUiState

  data class Loaded(val webApps: List<WebAppEntity>) : ShelfUiState
}

@HiltViewModel
class ShelfViewModel
@Inject
constructor(
  private val repository: WebAppRepository,
  private val containerProfiles: ContainerProfiles,
) : ViewModel() {

  val uiState: StateFlow<ShelfUiState> =
    repository
      .observeWebApps()
      .map { ShelfUiState.Loaded(it) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShelfUiState.Loading)

  init {
    // Retry removal of profiles whose container is gone but which were still in use earlier.
    cleanUpProfiles()
  }

  fun delete(webAppId: Long) {
    viewModelScope.launch {
      repository.deleteWebApp(webAppId)
      cleanUpProfiles()
    }
  }

  private fun cleanUpProfiles() {
    // viewModelScope runs on the main thread, as required by ProfileStore.
    viewModelScope.launch {
      containerProfiles.deleteUnreferenced(repository.referencedProfileNames())
    }
  }
}
