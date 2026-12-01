package de.hellerhoff.webshelf.ui.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hellerhoff.webshelf.R
import de.hellerhoff.webshelf.data.db.ContainerEntity
import de.hellerhoff.webshelf.ui.components.ContainerPicker
import de.hellerhoff.webshelf.ui.WebAppIcon
import de.hellerhoff.webshelf.ui.theme.WebshelfTheme

@Composable
fun AddWebAppScreen(
  initialUrl: String,
  onDone: () -> Unit,
  viewModel: AddWebAppViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val containers by viewModel.containers.collectAsStateWithLifecycle()
  LaunchedEffect(initialUrl) { viewModel.prefill(initialUrl) }
  LaunchedEffect(state.saved) { if (state.saved) onDone() }
  AddWebAppContent(
    state = state,
    containers = containers,
    onUrlChange = viewModel::onUrlChange,
    onTitleChange = viewModel::onTitleChange,
    onAddToHomeScreenChange = viewModel::onAddToHomeScreenChange,
    onContainerChange = viewModel::onContainerChange,
    onSave = viewModel::save,
    onBack = onDone,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddWebAppContent(
  state: AddWebAppUiState,
  containers: List<ContainerEntity>,
  onUrlChange: (String) -> Unit,
  onTitleChange: (String) -> Unit,
  onAddToHomeScreenChange: (Boolean) -> Unit,
  onContainerChange: (Long?) -> Unit,
  onSave: () -> Unit,
  onBack: () -> Unit,
) {
  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.add_title)) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
          }
        },
      )
    }
  ) { padding ->
    Column(
      verticalArrangement = Arrangement.spacedBy(16.dp),
      modifier = Modifier.fillMaxSize().padding(padding).imePadding().padding(16.dp),
    ) {
      OutlinedTextField(
        value = state.url,
        onValueChange = onUrlChange,
        label = { Text(stringResource(R.string.add_url_label)) },
        placeholder = { Text(stringResource(R.string.add_url_placeholder)) },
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
        keyboardOptions =
          KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            autoCorrectEnabled = false,
            capitalization = KeyboardCapitalization.None,
            imeAction = ImeAction.Next,
          ),
        modifier = Modifier.fillMaxWidth(),
      )

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(56.dp)) {
          if (state.fetching) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
          } else {
            val bitmap = remember(state.icon) { state.icon?.asImageBitmap() }
            WebAppIcon(
              title = state.title.ifBlank { state.titlePlaceholder.ifBlank { "?" } },
              bitmap = bitmap,
              maskable = state.iconMaskable,
              themeColor = state.themeColor,
            )
          }
        }
        OutlinedTextField(
          value = state.title,
          onValueChange = onTitleChange,
          label = { Text(stringResource(R.string.add_name_label)) },
          placeholder = { Text(state.titlePlaceholder) },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
          keyboardActions = KeyboardActions(onDone = { onSave() }),
          modifier = Modifier.weight(1f),
        )
      }

      if (containers.isNotEmpty()) {
        ContainerPicker(
          containers = containers,
          selected = state.containerId,
          onSelect = onContainerChange,
          supportingText = stringResource(R.string.container_shared_hint).takeIf { state.containerId != null },
        )
      }

      if (state.canPinShortcut) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier.fillMaxWidth()
              .toggleable(
                value = state.addToHomeScreen,
                role = Role.Checkbox,
                onValueChange = onAddToHomeScreenChange,
              ),
        ) {
          Checkbox(checked = state.addToHomeScreen, onCheckedChange = null)
          Text(stringResource(R.string.add_to_home_screen), modifier = Modifier.padding(start = 12.dp))
        }
      }

      Button(
        onClick = onSave,
        enabled = !state.saving && state.url.isNotBlank(),
        modifier = Modifier.align(Alignment.End),
      ) {
        Text(stringResource(R.string.add_save))
      }
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun AddWebAppPreview() {
  WebshelfTheme {
    AddWebAppContent(
      state = AddWebAppUiState(url = "github.com", titlePlaceholder = "GitHub", canPinShortcut = true),
      containers = emptyList(),
      onUrlChange = {},
      onTitleChange = {},
      onAddToHomeScreenChange = {},
      onContainerChange = {},
      onSave = {},
      onBack = {},
    )
  }
}
