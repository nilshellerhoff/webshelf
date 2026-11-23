package de.hellerhoff.webshelf.ui.containers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.hellerhoff.webshelf.data.WebAppRepository
import de.hellerhoff.webshelf.data.db.ContainerWithApps
import de.hellerhoff.webshelf.web.ContainerMaintenance
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Container management (FR-43). */
@HiltViewModel
class ContainersViewModel
@Inject
constructor(private val repository: WebAppRepository, private val maintenance: ContainerMaintenance) :
  ViewModel() {

  val containers: StateFlow<List<ContainerWithApps>?> =
    repository.observeContainersWithApps().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

  fun rename(containerId: Long, name: String) {
    if (name.isBlank()) return
    viewModelScope.launch { repository.renameContainer(containerId, name) }
  }

  fun clearData(containerId: Long) {
    viewModelScope.launch {
      val affected = repository.clearContainerData(containerId)
      maintenance.cleanUp(closeWebAppIds = affected)
    }
  }

  fun delete(containerId: Long) {
    viewModelScope.launch {
      val affected = repository.deleteContainer(containerId)
      maintenance.cleanUp(closeWebAppIds = affected)
    }
  }
}
