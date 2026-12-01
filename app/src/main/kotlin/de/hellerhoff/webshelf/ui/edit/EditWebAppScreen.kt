package de.hellerhoff.webshelf.ui.edit

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hellerhoff.webshelf.R
import de.hellerhoff.webshelf.data.db.ContainerEntity
import de.hellerhoff.webshelf.data.db.ExternalLinkMode
import de.hellerhoff.webshelf.data.db.UserAgentMode
import de.hellerhoff.webshelf.data.db.WebAppEntity
import de.hellerhoff.webshelf.ui.WebAppIcon
import de.hellerhoff.webshelf.ui.add.UrlError
import de.hellerhoff.webshelf.ui.components.ContainerPicker
import de.hellerhoff.webshelf.ui.components.OptionDropdown
import de.hellerhoff.webshelf.ui.theme.WebshelfTheme

@Composable
fun EditWebAppScreen(webAppId: Long, onDone: () -> Unit, viewModel: EditWebAppViewModel = hiltViewModel()) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val containers by viewModel.containers.collectAsStateWithLifecycle()
  val permissionCount by viewModel.permissionCount.collectAsStateWithLifecycle()
  LaunchedEffect(webAppId) { viewModel.load(webAppId) }
  LaunchedEffect(state.saved) { if (state.saved) onDone() }

  val pickImage =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      uri?.let(viewModel::onImagePicked)
    }

  EditWebAppContent(
    state = state,
    containers = containers,
    permissionCount = permissionCount,
    onTitleChange = viewModel::onTitleChange,
    onStartUrlChange = viewModel::onStartUrlChange,
    onRefetchIcon = viewModel::refetchIcon,
    onPickImage = {
      pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    },
    onUseLetterIcon = viewModel::useLetterIcon,
    onUserAgentModeChange = viewModel::onUserAgentModeChange,
    onCustomUserAgentChange = viewModel::onCustomUserAgentChange,
    onForceDarkChange = viewModel::onForceDarkChange,
    onContainerChange = viewModel::onContainerChange,
    onExternalLinkModeChange = viewModel::onExternalLinkModeChange,
    onExtraDomainsChange = viewModel::onExtraDomainsChange,
    onBlockTrackersChange = viewModel::onBlockTrackersChange,
    onResetPermissions = viewModel::resetPermissions,
    onMessageShown = viewModel::onMessageShown,
    onSave = viewModel::save,
    onBack = onDone,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditWebAppContent(
  state: EditWebAppUiState,
  containers: List<ContainerEntity>,
  permissionCount: Int,
  onTitleChange: (String) -> Unit,
  onStartUrlChange: (String) -> Unit,
  onRefetchIcon: () -> Unit,
  onPickImage: () -> Unit,
  onUseLetterIcon: () -> Unit,
  onUserAgentModeChange: (UserAgentMode) -> Unit,
  onCustomUserAgentChange: (String) -> Unit,
  onForceDarkChange: (Boolean) -> Unit,
  onContainerChange: (Long?) -> Unit,
  onExternalLinkModeChange: (ExternalLinkMode) -> Unit,
  onExtraDomainsChange: (String) -> Unit,
  onBlockTrackersChange: (Boolean) -> Unit,
  onResetPermissions: () -> Unit,
  onMessageShown: () -> Unit,
  onSave: () -> Unit,
  onBack: () -> Unit,
) {
  val snackbarHostState = remember { SnackbarHostState() }
  val messageText =
    when (state.message) {
      EditMessage.NoIconFound -> stringResource(R.string.edit_no_icon_found)
      EditMessage.ImageNotReadable -> stringResource(R.string.edit_image_not_readable)
      EditMessage.PermissionsReset -> stringResource(R.string.edit_permissions_reset)
      null -> null
    }
  LaunchedEffect(messageText) {
    if (messageText != null) {
      snackbarHostState.showSnackbar(messageText)
      onMessageShown()
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.edit_title)) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
          }
        },
        actions = {
          TextButton(onClick = onSave, enabled = state.original != null && !state.saving) {
            Text(stringResource(R.string.edit_save))
          }
        },
      )
    },
    snackbarHost = { SnackbarHost(snackbarHostState) },
  ) { padding ->
    if (state.original == null) return@Scaffold
    Column(
      verticalArrangement = Arrangement.spacedBy(16.dp),
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
    ) {
      // Icon (FR-51, FR-58)
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(72.dp)) {
          if (state.fetchingIcon) {
            CircularProgressIndicator(modifier = Modifier.size(36.dp))
          } else {
            val bitmap = remember(state.icon) { state.icon?.asImageBitmap() }
            WebAppIcon(
              title = state.title.ifBlank { state.original.title },
              bitmap = bitmap,
              maskable = state.iconMaskable,
              themeColor = state.themeColor,
              size = 72.dp,
            )
          }
        }
        Column {
          TextButton(onClick = onRefetchIcon, enabled = !state.fetchingIcon) {
            Text(stringResource(R.string.edit_icon_refetch))
          }
          TextButton(onClick = onPickImage) { Text(stringResource(R.string.edit_icon_pick)) }
          TextButton(onClick = onUseLetterIcon) { Text(stringResource(R.string.edit_icon_letter)) }
        }
      }

      OutlinedTextField(
        value = state.title,
        onValueChange = onTitleChange,
        label = { Text(stringResource(R.string.add_name_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      OutlinedTextField(
        value = state.startUrl,
        onValueChange = onStartUrlChange,
        label = { Text(stringResource(R.string.edit_start_url)) },
        isError = state.urlError != null,
        supportingText =
          state.urlError?.let { error ->
            {
              Text(
                stringResource(
                  when (error) {
                    UrlError.Invalid -> R.string.add_error_invalid
                    UrlError.InsecureHttp -> R.string.add_error_http
                  }
                )
              )
            }
          },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
      )

      // Container (FR-42, FR-54)
      ContainerPicker(
        containers = containers,
        selected = state.containerId,
        onSelect = onContainerChange,
        newLabel = stringResource(R.string.container_move_to_new),
        supportingText = stringResource(R.string.container_change_warning).takeIf { state.containerChanged },
      )

      // User agent (FR-53)
      OptionDropdown(
        label = stringResource(R.string.edit_user_agent),
        options =
          listOf(
            UserAgentMode.SYSTEM to stringResource(R.string.ua_system),
            UserAgentMode.MOBILE to stringResource(R.string.ua_mobile),
            UserAgentMode.DESKTOP to stringResource(R.string.ua_desktop),
            UserAgentMode.CUSTOM to stringResource(R.string.ua_custom),
          ),
        selected = state.userAgentMode,
        onSelect = onUserAgentModeChange,
        modifier = Modifier.fillMaxWidth(),
      )
      if (state.userAgentMode == UserAgentMode.CUSTOM) {
        OutlinedTextField(
          value = state.customUserAgent,
          onValueChange = onCustomUserAgentChange,
          label = { Text(stringResource(R.string.ua_custom_label)) },
          modifier = Modifier.fillMaxWidth(),
        )
      }

      // Force dark (FR-56)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
          Modifier.fillMaxWidth()
            .toggleable(value = state.forceDark, role = Role.Switch, onValueChange = onForceDarkChange),
      ) {
        Column(Modifier.weight(1f)) {
          Text(stringResource(R.string.edit_force_dark))
          Text(
            stringResource(R.string.edit_force_dark_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(checked = state.forceDark, onCheckedChange = null)
      }

      // External links (FR-24, FR-55)
      OptionDropdown(
        label = stringResource(R.string.edit_external_links),
        options =
          listOf(
            ExternalLinkMode.POPOVER to stringResource(R.string.link_mode_popover),
            ExternalLinkMode.BROWSER to stringResource(R.string.link_mode_browser),
            ExternalLinkMode.IN_APP to stringResource(R.string.link_mode_in_app),
          ),
        selected = state.externalLinkMode,
        onSelect = onExternalLinkModeChange,
        modifier = Modifier.fillMaxWidth(),
      )
      if (state.externalLinkMode != ExternalLinkMode.IN_APP) {
        OutlinedTextField(
          value = state.extraAllowedDomains,
          onValueChange = onExtraDomainsChange,
          label = { Text(stringResource(R.string.edit_extra_domains)) },
          supportingText = { Text(stringResource(R.string.edit_extra_domains_hint)) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
          modifier = Modifier.fillMaxWidth(),
        )
      }

      // Tracker blocking (FR-57)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
          Modifier.fillMaxWidth()
            .toggleable(value = state.blockTrackers, role = Role.Switch, onValueChange = onBlockTrackersChange),
      ) {
        Column(Modifier.weight(1f)) {
          Text(stringResource(R.string.edit_block_trackers))
          Text(
            stringResource(R.string.edit_block_trackers_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Switch(checked = state.blockTrackers, onCheckedChange = null)
      }

      // Site permissions (FR-23)
      TextButton(onClick = onResetPermissions, enabled = permissionCount > 0) {
        Text(stringResource(R.string.edit_reset_permissions, permissionCount))
      }
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun EditWebAppPreview() {
  val app = WebAppEntity(1, "GitHub", "https://github.com/", 1, 0)
  WebshelfTheme {
    EditWebAppContent(
      state =
        EditWebAppUiState(
          original = app,
          title = app.title,
          startUrl = app.startUrl,
          containerId = 2,
          userAgentMode = UserAgentMode.CUSTOM,
        ),
      containers = listOf(ContainerEntity(1, "GitHub", "p1", 0), ContainerEntity(2, "Work", "p2", 0)),
      permissionCount = 2,
      onTitleChange = {},
      onStartUrlChange = {},
      onRefetchIcon = {},
      onPickImage = {},
      onUseLetterIcon = {},
      onUserAgentModeChange = {},
      onCustomUserAgentChange = {},
      onForceDarkChange = {},
      onContainerChange = {},
      onExternalLinkModeChange = {},
      onExtraDomainsChange = {},
      onBlockTrackersChange = {},
      onResetPermissions = {},
      onMessageShown = {},
      onSave = {},
      onBack = {},
    )
  }
}
