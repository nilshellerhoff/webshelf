package de.hellerhoff.webshelf.ui.edit

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.hellerhoff.webshelf.data.IconChange
import de.hellerhoff.webshelf.data.WebAppRepository
import de.hellerhoff.webshelf.data.db.ContainerEntity
import de.hellerhoff.webshelf.data.db.ExternalLinkMode
import de.hellerhoff.webshelf.data.db.SitePermissionDao
import de.hellerhoff.webshelf.data.db.UserAgentMode
import de.hellerhoff.webshelf.data.db.WebAppEntity
import de.hellerhoff.webshelf.icons.IconStore
import de.hellerhoff.webshelf.ui.add.UrlError
import de.hellerhoff.webshelf.web.ContainerMaintenance
import de.hellerhoff.webshelf.web.UrlNormalizer
import de.hellerhoff.webshelf.web.metadata.MetadataFetcher
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class EditMessage {
  NoIconFound,
  ImageNotReadable,
  PermissionsReset,
}

data class EditWebAppUiState(
  val original: WebAppEntity? = null,
  val title: String = "",
  val startUrl: String = "",
  val urlError: UrlError? = null,
  /** Icon currently shown (stored, re-fetched or picked); null = letter icon. */
  val icon: Bitmap? = null,
  val iconMaskable: Boolean = false,
  /** Site theme color; used for the icon preview background (FR-33). */
  val themeColor: Int? = null,
  val fetchingIcon: Boolean = false,
  val userAgentMode: UserAgentMode = UserAgentMode.SYSTEM,
  val customUserAgent: String = "",
  val forceDark: Boolean = false,
  val externalLinkMode: ExternalLinkMode = ExternalLinkMode.POPOVER,
  val blockTrackers: Boolean = true,
  val extraAllowedDomains: String = "",
  /** Selected container; null = move to a new container. */
  val containerId: Long? = null,
  val message: EditMessage? = null,
  val saving: Boolean = false,
  val saved: Boolean = false,
) {
  val containerChanged: Boolean
    get() = original != null && containerId != original.containerId
}

@HiltViewModel
class EditWebAppViewModel
@Inject
constructor(
  private val repository: WebAppRepository,
  private val iconStore: IconStore,
  private val fetcher: MetadataFetcher,
  private val maintenance: ContainerMaintenance,
  private val sitePermissionDao: SitePermissionDao,
) : ViewModel() {

  private val _uiState = MutableStateFlow(EditWebAppUiState())
  val uiState: StateFlow<EditWebAppUiState> = _uiState.asStateFlow()

  val containers: StateFlow<List<ContainerEntity>> =
    repository.observeContainers().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private var iconChange: IconChange = IconChange.None
  private var themeColor: Int? = null
  private var loadedId: Long? = null
  private val webAppId = MutableStateFlow<Long?>(null)

  /** Number of remembered site permission decisions (FR-23). */
  @OptIn(ExperimentalCoroutinesApi::class)
  val permissionCount: StateFlow<Int> =
    webAppId
      .filterNotNull()
      .flatMapLatest { sitePermissionDao.observeCount(it) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

  fun load(webAppId: Long) {
    if (loadedId == webAppId) return
    loadedId = webAppId
    this.webAppId.value = webAppId
    viewModelScope.launch {
      val app = repository.get(webAppId) ?: return@launch
      themeColor = app.themeColor
      _uiState.update {
        it.copy(
          original = app,
          title = app.title,
          startUrl = app.startUrl,
          icon = app.iconPath?.let { path -> iconStore.load(path) },
          iconMaskable = app.iconMaskable,
          themeColor = app.themeColor,
          userAgentMode = app.userAgentMode,
          customUserAgent = app.customUserAgent.orEmpty(),
          forceDark = app.forceDark,
          externalLinkMode = app.externalLinkMode,
          extraAllowedDomains = app.extraAllowedDomains,
          blockTrackers = app.blockTrackers,
          containerId = app.containerId,
        )
      }
    }
  }

  fun onTitleChange(v: String) = _uiState.update { it.copy(title = v) }

  fun onStartUrlChange(v: String) = _uiState.update { it.copy(startUrl = v, urlError = null) }

  fun onUserAgentModeChange(v: UserAgentMode) = _uiState.update { it.copy(userAgentMode = v) }

  fun onCustomUserAgentChange(v: String) = _uiState.update { it.copy(customUserAgent = v) }

  fun onForceDarkChange(v: Boolean) = _uiState.update { it.copy(forceDark = v) }

  fun onContainerChange(v: Long?) = _uiState.update { it.copy(containerId = v) }

  fun onExternalLinkModeChange(v: ExternalLinkMode) = _uiState.update { it.copy(externalLinkMode = v) }

  fun onExtraDomainsChange(v: String) = _uiState.update { it.copy(extraAllowedDomains = v) }

  fun onBlockTrackersChange(v: Boolean) = _uiState.update { it.copy(blockTrackers = v) }

  /** Forget all remembered site permission decisions of this web app (FR-23). */
  fun resetPermissions() {
    val id = loadedId ?: return
    viewModelScope.launch {
      sitePermissionDao.clear(id)
      _uiState.update { it.copy(message = EditMessage.PermissionsReset) }
    }
  }

  fun onMessageShown() = _uiState.update { it.copy(message = null) }

  /** FR-51: re-fetch icon and theme color from the (possibly edited) start URL. */
  fun refetchIcon() {
    val url = (UrlNormalizer.normalize(_uiState.value.startUrl) as? UrlNormalizer.Result.Valid)?.url
    if (url == null) {
      _uiState.update { it.copy(urlError = UrlError.Invalid) }
      return
    }
    _uiState.update { it.copy(fetchingIcon = true) }
    viewModelScope.launch {
      val meta = fetcher.fetch(url)
      meta.themeColor?.let { themeColor = it }
      val icon = meta.icon
      if (icon != null) iconChange = IconChange.Bitmap(icon, meta.iconMaskable)
      _uiState.update {
        if (icon != null)
          it.copy(icon = icon, iconMaskable = meta.iconMaskable, themeColor = themeColor, fetchingIcon = false)
        else it.copy(themeColor = themeColor, fetchingIcon = false, message = EditMessage.NoIconFound)
      }
    }
  }

  /** FR-58: custom icon from the photo picker. */
  fun onImagePicked(uri: Uri) {
    viewModelScope.launch {
      val bitmap = iconStore.decodePicked(uri)
      if (bitmap == null) {
        _uiState.update { it.copy(message = EditMessage.ImageNotReadable) }
        return@launch
      }
      iconChange = IconChange.Bitmap(bitmap, maskable = false)
      _uiState.update { it.copy(icon = bitmap, iconMaskable = false) }
    }
  }

  /** FR-58: generated letter icon. */
  fun useLetterIcon() {
    iconChange = IconChange.Letter
    _uiState.update { it.copy(icon = null, iconMaskable = false) }
  }

  fun save() {
    val state = _uiState.value
    val original = state.original ?: return
    if (state.saving) return
    val url =
      when (val r = UrlNormalizer.normalize(state.startUrl)) {
        is UrlNormalizer.Result.Valid -> r.url
        UrlNormalizer.Result.InsecureHttp -> return _uiState.update { it.copy(urlError = UrlError.InsecureHttp) }
        else -> return _uiState.update { it.copy(urlError = UrlError.Invalid) }
      }
    _uiState.update { it.copy(saving = true) }
    viewModelScope.launch {
      val updated =
        original.copy(
          title = state.title.trim().ifEmpty { original.title },
          startUrl = url,
          userAgentMode = state.userAgentMode,
          customUserAgent = state.customUserAgent.trim().ifEmpty { null },
          forceDark = state.forceDark,
          externalLinkMode = state.externalLinkMode,
          extraAllowedDomains = state.extraAllowedDomains.trim(),
          blockTrackers = state.blockTrackers,
          containerId = state.containerId ?: original.containerId,
        )
      val saved =
        repository.updateWebApp(
          updated = updated,
          iconChange = iconChange,
          themeColor = themeColor,
          moveToNewContainer = state.containerId == null,
        )
      // Settings that only apply when the WebView is created: restart a running instance.
      val needsRestart =
        saved.startUrl != original.startUrl ||
          saved.userAgentMode != original.userAgentMode ||
          saved.customUserAgent != original.customUserAgent ||
          saved.forceDark != original.forceDark ||
          saved.externalLinkMode != original.externalLinkMode ||
          saved.extraAllowedDomains != original.extraAllowedDomains ||
          saved.blockTrackers != original.blockTrackers ||
          saved.containerId != original.containerId ||
          saved.themeColor != original.themeColor
      maintenance.cleanUp(closeWebAppIds = if (needsRestart) listOf(saved.id) else emptyList())
      _uiState.update { it.copy(saving = false, saved = true) }
    }
  }
}
