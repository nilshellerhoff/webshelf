package de.hellerhoff.webshelf.ui.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hellerhoff.webshelf.R
import de.hellerhoff.webshelf.ui.theme.WebshelfTheme

@Composable
fun AddWebAppScreen(onDone: () -> Unit, viewModel: AddWebAppViewModel = hiltViewModel()) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  LaunchedEffect(state.saved) { if (state.saved) onDone() }
  AddWebAppContent(
    state = state,
    onUrlChange = viewModel::onUrlChange,
    onTitleChange = viewModel::onTitleChange,
    onSave = viewModel::save,
    onBack = onDone,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddWebAppContent(
  state: AddWebAppUiState,
  onUrlChange: (String) -> Unit,
  onTitleChange: (String) -> Unit,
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
      OutlinedTextField(
        value = state.title,
        onValueChange = onTitleChange,
        label = { Text(stringResource(R.string.add_name_label)) },
        placeholder = { Text(state.titlePlaceholder) },
        singleLine = true,
        keyboardOptions =
          KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onSave() }),
        modifier = Modifier.fillMaxWidth(),
      )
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
      state = AddWebAppUiState(url = "github.com", titlePlaceholder = "github.com"),
      onUrlChange = {},
      onTitleChange = {},
      onSave = {},
      onBack = {},
    )
  }
}
