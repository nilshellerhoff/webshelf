package de.hellerhoff.webshelf.ui.containers

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hellerhoff.webshelf.R
import de.hellerhoff.webshelf.data.db.ContainerEntity
import de.hellerhoff.webshelf.data.db.ContainerWithApps
import de.hellerhoff.webshelf.data.db.WebAppEntity
import de.hellerhoff.webshelf.ui.theme.WebshelfTheme

@Composable
fun ContainersScreen(onBack: () -> Unit, viewModel: ContainersViewModel = hiltViewModel()) {
  val containers by viewModel.containers.collectAsStateWithLifecycle()
  ContainersContent(
    containers = containers,
    onRename = viewModel::rename,
    onClearData = viewModel::clearData,
    onDelete = viewModel::delete,
    onBack = onBack,
  )
}

private sealed interface PendingAction {
  val container: ContainerWithApps

  data class Rename(override val container: ContainerWithApps) : PendingAction

  data class Clear(override val container: ContainerWithApps) : PendingAction

  data class Delete(override val container: ContainerWithApps) : PendingAction
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContainersContent(
  containers: List<ContainerWithApps>?,
  onRename: (Long, String) -> Unit,
  onClearData: (Long) -> Unit,
  onDelete: (Long) -> Unit,
  onBack: () -> Unit,
) {
  var pending by remember { mutableStateOf<PendingAction?>(null) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.containers_title)) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
          }
        },
      )
    }
  ) { padding ->
    when {
      containers == null -> Unit
      containers.isEmpty() ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
          Text(stringResource(R.string.containers_empty), textAlign = TextAlign.Center)
        }
      else ->
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), modifier = Modifier.padding(padding)) {
          items(containers, key = { it.container.id }) { item ->
            ContainerRow(
              item = item,
              onRename = { pending = PendingAction.Rename(item) },
              onClear = { pending = PendingAction.Clear(item) },
              onDelete = { pending = PendingAction.Delete(item) },
            )
          }
        }
    }
  }

  when (val action = pending) {
    null -> Unit
    is PendingAction.Rename -> RenameDialog(action.container.container.name, onDismiss = { pending = null }) {
      onRename(action.container.container.id, it)
      pending = null
    }
    is PendingAction.Clear ->
      ConfirmDialog(
        title = stringResource(R.string.containers_clear_title, action.container.container.name),
        text = stringResource(R.string.containers_clear_message),
        confirm = stringResource(R.string.containers_clear),
        onDismiss = { pending = null },
      ) {
        onClearData(action.container.container.id)
        pending = null
      }
    is PendingAction.Delete ->
      ConfirmDialog(
        title = stringResource(R.string.containers_delete_title, action.container.container.name),
        text =
          if (action.container.webApps.isEmpty()) stringResource(R.string.containers_delete_message_unused)
          else stringResource(R.string.containers_delete_message_used),
        confirm = stringResource(R.string.shelf_delete),
        onDismiss = { pending = null },
      ) {
        onDelete(action.container.container.id)
        pending = null
      }
  }
}

@Composable
private fun ContainerRow(item: ContainerWithApps, onRename: () -> Unit, onClear: () -> Unit, onDelete: () -> Unit) {
  var menuOpen by remember { mutableStateOf(false) }
  ListItem(
    headlineContent = { Text(item.container.name) },
    supportingContent = {
      Text(
        if (item.webApps.isEmpty()) stringResource(R.string.containers_unused)
        else
          pluralStringResource(
            R.plurals.containers_used_by,
            item.webApps.size,
            item.webApps.joinToString { it.title },
          )
      )
    },
    trailingContent = {
      Box {
        IconButton(onClick = { menuOpen = true }) {
          Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.containers_rename)) },
            onClick = {
              menuOpen = false
              onRename()
            },
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.containers_clear)) },
            onClick = {
              menuOpen = false
              onClear()
            },
          )
          DropdownMenuItem(
            text = { Text(stringResource(R.string.shelf_delete)) },
            onClick = {
              menuOpen = false
              onDelete()
            },
          )
        }
      }
    },
  )
}

@Composable
private fun RenameDialog(initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
  var name by remember { mutableStateOf(initial) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.containers_rename)) },
    text = {
      OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true)
    },
    confirmButton = {
      TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) {
        Text(stringResource(R.string.edit_save))
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}

@Composable
private fun ConfirmDialog(
  title: String,
  text: String,
  confirm: String,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}

@Preview(showBackground = true)
@Composable
private fun ContainersPreview() {
  WebshelfTheme {
    ContainersContent(
      containers =
        listOf(
          ContainerWithApps(
            ContainerEntity(1, "Work", "p1", 0),
            listOf(WebAppEntity(1, "Mail", "https://m/", 1, 0), WebAppEntity(2, "Calendar", "https://c/", 1, 0)),
          ),
          ContainerWithApps(ContainerEntity(2, "GitHub", "p2", 0), listOf(WebAppEntity(3, "GitHub", "https://g/", 2, 0))),
        ),
      onRename = { _, _ -> },
      onClearData = {},
      onDelete = {},
      onBack = {},
    )
  }
}
