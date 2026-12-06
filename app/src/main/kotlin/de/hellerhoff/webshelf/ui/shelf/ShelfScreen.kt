package de.hellerhoff.webshelf.ui.shelf

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.hellerhoff.webshelf.R
import de.hellerhoff.webshelf.data.db.WebAppEntity
import de.hellerhoff.webshelf.ui.WebAppIcon
import de.hellerhoff.webshelf.ui.theme.WebshelfTheme

@Composable
fun ShelfScreen(
  onOpenWebApp: (Long) -> Unit,
  onAddWebApp: () -> Unit,
  onEditWebApp: (Long) -> Unit,
  onOpenContainers: () -> Unit,
  onOpenSettings: () -> Unit,
  viewModel: ShelfViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  ShelfContent(
    state = state,
    onOpenWebApp = onOpenWebApp,
    onAddWebApp = onAddWebApp,
    onEditWebApp = onEditWebApp,
    onOpenContainers = onOpenContainers,
    onOpenSettings = onOpenSettings,
    onAddToHomeScreen = viewModel::addToHomeScreen,
    onDelete = viewModel::delete,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfContent(
  state: ShelfUiState,
  onOpenWebApp: (Long) -> Unit,
  onAddWebApp: () -> Unit,
  onEditWebApp: (Long) -> Unit,
  onOpenContainers: () -> Unit,
  onOpenSettings: () -> Unit,
  onAddToHomeScreen: (Long) -> Unit,
  onDelete: (Long) -> Unit,
) {
  var pendingDelete by remember { mutableStateOf<WebAppEntity?>(null) }
  var overflowOpen by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              painter = painterResource(R.drawable.ic_webshelf),
              contentDescription = null,
              modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.app_name))
          }
        },
        actions = {
          Box {
            IconButton(onClick = { overflowOpen = true }) {
              Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
            }
            DropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }) {
              DropdownMenuItem(
                text = { Text(stringResource(R.string.containers_title)) },
                onClick = {
                  overflowOpen = false
                  onOpenContainers()
                },
              )
              DropdownMenuItem(
                text = { Text(stringResource(R.string.settings_title)) },
                onClick = {
                  overflowOpen = false
                  onOpenSettings()
                },
              )
            }
          }
        },
      )
    },
    floatingActionButton = {
      FloatingActionButton(onClick = onAddWebApp) {
        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.shelf_add))
      }
    },
  ) { padding ->
    when (state) {
      ShelfUiState.Loading -> Unit
      is ShelfUiState.Loaded ->
        if (state.webApps.isEmpty()) {
          Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.shelf_empty), textAlign = TextAlign.Center)
          }
        } else {
          LazyColumn(
            contentPadding = PaddingValues(vertical = 8.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
          ) {
            items(state.webApps, key = { it.id }) { app ->
              ShelfItem(
                webApp = app,
                canPinShortcut = state.canPinShortcut,
                onClick = { onOpenWebApp(app.id) },
                onEdit = { onEditWebApp(app.id) },
                onAddToHomeScreen = { onAddToHomeScreen(app.id) },
                onDeleteRequest = { pendingDelete = app },
              )
            }
          }
        }
    }
  }

  pendingDelete?.let { app ->
    AlertDialog(
      onDismissRequest = { pendingDelete = null },
      title = { Text(stringResource(R.string.shelf_delete_title, app.title)) },
      text = { Text(stringResource(R.string.shelf_delete_message)) },
      confirmButton = {
        TextButton(
          onClick = {
            onDelete(app.id)
            pendingDelete = null
          }
        ) {
          Text(stringResource(R.string.shelf_delete))
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.cancel)) }
      },
    )
  }
}

/** FR-10: icon, title, edit button, overflow menu; tapping the row opens the web app. */
@Composable
private fun ShelfItem(
  webApp: WebAppEntity,
  canPinShortcut: Boolean,
  onClick: () -> Unit,
  onEdit: () -> Unit,
  onAddToHomeScreen: () -> Unit,
  onDeleteRequest: () -> Unit,
) {
  var menuOpen by rememberSaveable { mutableStateOf(false) }
  ListItem(
    leadingContent = {
      WebAppIcon(title = webApp.title, iconPath = webApp.iconPath, maskable = webApp.iconMaskable, themeColor = webApp.themeColor, size = 40.dp)
    },
    headlineContent = { Text(webApp.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    trailingContent = {
      Row {
        IconButton(onClick = onEdit) {
          Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.shelf_edit_cd, webApp.title))
        }
        Box {
          IconButton(onClick = { menuOpen = true }) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more_options))
          }
          ShelfItemMenu(
            expanded = menuOpen,
            canPinShortcut = canPinShortcut,
            onDismiss = { menuOpen = false },
            onAddToHomeScreen = onAddToHomeScreen,
            onDeleteRequest = onDeleteRequest,
          )
        }
      }
    },
    modifier = Modifier.clickable(onClick = onClick),
  )
}

@Composable
private fun ShelfItemMenu(
  expanded: Boolean,
  canPinShortcut: Boolean,
  onDismiss: () -> Unit,
  onAddToHomeScreen: () -> Unit,
  onDeleteRequest: () -> Unit,
) {
  DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
    if (canPinShortcut) {
      DropdownMenuItem(
        text = { Text(stringResource(R.string.add_to_home_screen)) },
        onClick = {
          onDismiss()
          onAddToHomeScreen()
        },
      )
    }
    DropdownMenuItem(
      text = { Text(stringResource(R.string.shelf_delete)) },
      onClick = {
        onDismiss()
        onDeleteRequest()
      },
    )
  }
}

@Preview(showBackground = true)
@Composable
private fun ShelfPreview() {
  WebshelfTheme {
    ShelfContent(
      state =
        ShelfUiState.Loaded(
          listOf(
            WebAppEntity(1, "GitHub", "https://github.com/", 1, 0),
            WebAppEntity(2, "Mail", "https://mail.example.com/", 2, 0),
            WebAppEntity(3, "A very long web app title", "https://x.de/", 3, 0),
          ),
          canPinShortcut = true,
        ),
      onOpenWebApp = {},
      onAddWebApp = {},
      onEditWebApp = {},
      onOpenContainers = {},
      onOpenSettings = {},
      onAddToHomeScreen = {},
      onDelete = {},
    )
  }
}
