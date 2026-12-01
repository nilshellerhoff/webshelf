package de.hellerhoff.webshelf.ui.add

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.hellerhoff.webshelf.data.AppSettings
import de.hellerhoff.webshelf.data.WebAppRepository
import de.hellerhoff.webshelf.data.db.ContainerEntity
import de.hellerhoff.webshelf.shortcuts.WebAppShortcuts
import de.hellerhoff.webshelf.web.UrlNormalizer
import de.hellerhoff.webshelf.web.metadata.MetadataFetcher
import de.hellerhoff.webshelf.web.metadata.SiteMetadata
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class UrlError {
  Invalid,
  InsecureHttp,
}

data class AddWebAppUiState(
  val url: String = "",
  val title: String = "",
  /** Title suggestion from site metadata or the host; used when [title] is left blank. */
  val titlePlaceholder: String = "",
  val icon: Bitmap? = null,
  val iconMaskable: Boolean = false,
  /** Site theme color; used for the icon preview background (FR-33). */
  val themeColor: Int? = null,
  val fetching: Boolean = false,
  val canPinShortcut: Boolean = false,
  val addToHomeScreen: Boolean = false,
  /** null = new container (default, FR-4). */
  val containerId: Long? = null,
  val urlError: UrlError? = null,
  val saving: Boolean = false,
  val saved: Boolean = false,
)

@HiltViewModel
class AddWebAppViewModel
@Inject
constructor(
  private val repository: WebAppRepository,
  private val fetcher: MetadataFetcher,
  private val shortcuts: WebAppShortcuts,
  private val settings: AppSettings,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AddWebAppUiState(canPinShortcut = shortcuts.isPinSupported()))
  val uiState: StateFlow<AddWebAppUiState> = _uiState.asStateFlow()

  val containers: StateFlow<List<ContainerEntity>> =
    repository.observeContainers().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private var fetchJob: Job? = null
  /** Metadata for the normalized URL it was fetched for. */
  private var metadata: Pair<String, SiteMetadata>? = null
  private var prefilled = false
  /** Once the user edits the title, suggestions no longer overwrite it (FR-3). */
  private var titleEdited = false

  /** Pre-fills the URL once, e.g. from a share intent (FR-6). */
  fun prefill(url: String) {
    if (prefilled || url.isBlank()) return
    prefilled = true
    onUrlChange(url, debounce = false)
  }

  fun onUrlChange(url: String) = onUrlChange(url, debounce = true)

  private fun onUrlChange(url: String, debounce: Boolean) {
    fetchJob?.cancel()
    val valid = UrlNormalizer.normalize(url) as? UrlNormalizer.Result.Valid
    val known = metadata?.takeIf { it.first == valid?.url }?.second
    val suggestion = known?.title ?: valid?.let { v -> UrlNormalizer.defaultTitle(v.host) }.orEmpty()
    _uiState.update {
      it.copy(
        url = url,
        urlError = null,
        fetching = false,
        title = if (titleEdited) it.title else suggestion,
        titlePlaceholder = suggestion,
        icon = known?.icon,
        iconMaskable = known?.iconMaskable ?: false,
        themeColor = known?.themeColor,
      )
    }
    if (valid == null || known != null) return
    fetchJob =
      viewModelScope.launch {
        if (debounce) delay(DEBOUNCE_MS)
        fetchMetadata(valid.url)
      }
  }

  fun onTitleChange(title: String) {
    titleEdited = true
    _uiState.update { it.copy(title = title) }
  }

  fun onAddToHomeScreenChange(checked: Boolean) = _uiState.update { it.copy(addToHomeScreen = checked) }

  fun onContainerChange(containerId: Long?) = _uiState.update { it.copy(containerId = containerId) }

  fun save() {
    val state = _uiState.value
    if (state.saving) return
    when (val result = UrlNormalizer.normalize(state.url)) {
      is UrlNormalizer.Result.Valid -> {
        fetchJob?.cancel()
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
          val meta =
            metadata?.takeIf { it.first == result.url }?.second
              ?: withTimeoutOrNull(SAVE_FETCH_TIMEOUT_MS) { fetchMetadata(result.url) }
              ?: SiteMetadata.EMPTY
          val title =
            state.title.trim().ifEmpty { meta.title ?: UrlNormalizer.defaultTitle(result.host) }
          val app =
            repository.addWebApp(
              title = title,
              startUrl = result.url,
              metadata = meta,
              containerId = state.containerId,
              blockTrackers = settings.blockTrackersByDefault(),
            )
          if (state.addToHomeScreen) shortcuts.requestPin(app)
          _uiState.update { it.copy(saving = false, saved = true) }
        }
      }
      UrlNormalizer.Result.InsecureHttp -> _uiState.update { it.copy(urlError = UrlError.InsecureHttp) }
      UrlNormalizer.Result.Empty,
      UrlNormalizer.Result.Invalid -> _uiState.update { it.copy(urlError = UrlError.Invalid) }
    }
  }

  private suspend fun fetchMetadata(url: String): SiteMetadata {
    _uiState.update { it.copy(fetching = true) }
    try {
      val meta = fetcher.fetch(url)
      metadata = url to meta
      _uiState.update {
        val suggestion = meta.title ?: it.titlePlaceholder
        it.copy(
          title = if (titleEdited) it.title else suggestion,
          titlePlaceholder = suggestion,
          icon = meta.icon,
          iconMaskable = meta.iconMaskable,
          themeColor = meta.themeColor,
        )
      }
      return meta
    } finally {
      _uiState.update { it.copy(fetching = false) }
    }
  }

  private companion object {
    const val DEBOUNCE_MS = 700L
    const val SAVE_FETCH_TIMEOUT_MS = 15_000L
  }
}
