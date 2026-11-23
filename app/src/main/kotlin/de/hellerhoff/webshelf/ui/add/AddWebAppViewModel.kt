package de.hellerhoff.webshelf.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.hellerhoff.webshelf.data.WebAppRepository
import de.hellerhoff.webshelf.web.UrlNormalizer
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class UrlError {
  Invalid,
  InsecureHttp,
}

data class AddWebAppUiState(
  val url: String = "",
  val title: String = "",
  /** Title suggestion derived from the URL; used when [title] is left blank. */
  val titlePlaceholder: String = "",
  val urlError: UrlError? = null,
  val saving: Boolean = false,
  val saved: Boolean = false,
)

@HiltViewModel
class AddWebAppViewModel @Inject constructor(private val repository: WebAppRepository) :
  ViewModel() {

  private val _uiState = MutableStateFlow(AddWebAppUiState())
  val uiState: StateFlow<AddWebAppUiState> = _uiState.asStateFlow()

  fun onUrlChange(url: String) {
    val placeholder =
      (UrlNormalizer.normalize(url) as? UrlNormalizer.Result.Valid)
        ?.let { UrlNormalizer.defaultTitle(it.host) }
        .orEmpty()
    _uiState.update { it.copy(url = url, titlePlaceholder = placeholder, urlError = null) }
  }

  fun onTitleChange(title: String) {
    _uiState.update { it.copy(title = title) }
  }

  fun save() {
    val state = _uiState.value
    if (state.saving) return
    when (val result = UrlNormalizer.normalize(state.url)) {
      is UrlNormalizer.Result.Valid -> {
        val title = state.title.trim().ifEmpty { UrlNormalizer.defaultTitle(result.host) }
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
          repository.addWebApp(title = title, startUrl = result.url)
          _uiState.update { it.copy(saving = false, saved = true) }
        }
      }
      UrlNormalizer.Result.InsecureHttp -> _uiState.update { it.copy(urlError = UrlError.InsecureHttp) }
      UrlNormalizer.Result.Empty,
      UrlNormalizer.Result.Invalid -> _uiState.update { it.copy(urlError = UrlError.Invalid) }
    }
  }
}
