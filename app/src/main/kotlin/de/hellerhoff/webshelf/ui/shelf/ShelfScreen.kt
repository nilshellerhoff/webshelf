package de.hellerhoff.webshelf.ui.shelf

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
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
  viewModel: ShelfViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  ShelfContent(
    state = state,
    onOpenWebApp = onOpenWebApp,
    onAddWebApp = onAddWebApp,
    onEditWebApp = onEditWebApp,
    onOpenContainers = onOpenContainers,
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
  onAddToHomeScreen: (Long) -> Unit,
  onDelete: (Long) -> Unit,
) {
  var pendingDelete by remember { mutableStateOf<WebAppEntity?>(null) }
  var overflowOpen by remember { mutableStateOf(false) }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.app_name)) },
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
          LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 96.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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

@OptIn(ExperimentalFoundationApi::class)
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
  Box {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier =
        Modifier.clip(RoundedCornerShape(12.dp))
          .combinedClickable(onClick = onClick, onLongClick = { menuOpen = true })
          .padding(8.dp),
    ) {
      WebAppIcon(title = webApp.title, iconPath = webApp.iconPath, maskable = webApp.iconMaskable)
      Text(
        text = webApp.title,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp),
      )
    }
    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
      DropdownMenuItem(
        text = { Text(stringResource(R.string.shelf_edit)) },
        onClick = {
          menuOpen = false
          onEdit()
        },
      )
      if (canPinShortcut) {
        DropdownMenuItem(
          text = { Text(stringResource(R.string.add_to_home_screen)) },
          onClick = {
            menuOpen = false
            onAddToHomeScreen()
          },
        )
      }
      DropdownMenuItem(
        text = { Text(stringResource(R.string.shelf_delete)) },
        onClick = {
          menuOpen = false
          onDeleteRequest()
        },
      )
    }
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
      onAddToHomeScreen = {},
      onDelete = {},
    )
  }
}
