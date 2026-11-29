package de.hellerhoff.webshelf.ui.settings

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import de.hellerhoff.webshelf.R
import de.hellerhoff.webshelf.blocking.BlocklistInfo
import de.hellerhoff.webshelf.ui.theme.WebshelfTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
  val blockByDefault by viewModel.blockTrackersByDefault.collectAsStateWithLifecycle()
  val info by viewModel.blocklistInfo.collectAsStateWithLifecycle()
  val updateState by viewModel.updateState.collectAsStateWithLifecycle()
  val message by viewModel.message.collectAsStateWithLifecycle()

  val exportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
      uri?.let(viewModel::export)
    }
  val importLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::import) }

  SettingsContent(
    blockTrackersByDefault = blockByDefault,
    blocklistInfo = info,
    updating = updateState == WorkInfo.State.ENQUEUED || updateState == WorkInfo.State.RUNNING,
    message = message,
    onBlockTrackersByDefaultChange = viewModel::setBlockTrackersByDefault,
    onUpdateBlocklist = viewModel::updateBlocklistNow,
    onExport = {
      val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
      exportLauncher.launch("webshelf-backup-$date.zip")
    },
    onImport = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
    onMessageShown = viewModel::onMessageShown,
    onBack = onBack,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
  blockTrackersByDefault: Boolean,
  blocklistInfo: BlocklistInfo?,
  updating: Boolean,
  message: SettingsMessage?,
  onBlockTrackersByDefaultChange: (Boolean) -> Unit,
  onUpdateBlocklist: () -> Unit,
  onExport: () -> Unit,
  onImport: () -> Unit,
  onMessageShown: () -> Unit,
  onBack: () -> Unit,
) {
  val snackbar = remember { SnackbarHostState() }
  val messageText =
    when (message) {
      is SettingsMessage.Exported -> pluralStringResource(R.plurals.settings_exported, message.count, message.count)
      is SettingsMessage.Imported -> stringResource(R.string.settings_imported, message.imported, message.skipped)
      SettingsMessage.BackupFailed -> stringResource(R.string.settings_backup_failed)
      SettingsMessage.BlocklistUpdated -> stringResource(R.string.settings_blocklist_updated)
      SettingsMessage.BlocklistUpdateFailed -> stringResource(R.string.settings_blocklist_update_failed)
      null -> null
    }
  LaunchedEffect(messageText) {
    if (messageText != null) {
      snackbar.showSnackbar(messageText)
      onMessageShown()
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text(stringResource(R.string.settings_title)) },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
          }
        },
      )
    },
    snackbarHost = { SnackbarHost(snackbar) },
  ) { padding ->
    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
      SectionHeader(stringResource(R.string.settings_section_blocking))
      ListItem(
        headlineContent = { Text(stringResource(R.string.settings_block_default)) },
        supportingContent = { Text(stringResource(R.string.settings_block_default_hint)) },
        trailingContent = { Switch(checked = blockTrackersByDefault, onCheckedChange = null) },
        modifier =
          Modifier.toggleable(
            value = blockTrackersByDefault,
            role = Role.Switch,
            onValueChange = onBlockTrackersByDefaultChange,
          ),
      )
      ListItem(
        headlineContent = { Text(stringResource(R.string.settings_blocklist)) },
        supportingContent = { Text(blocklistDescription(blocklistInfo)) },
        trailingContent = {
          if (updating) CircularProgressIndicator(Modifier.padding(8.dp))
          else TextButton(onClick = onUpdateBlocklist) { Text(stringResource(R.string.settings_update_now)) }
        },
      )

      HorizontalDivider(Modifier.padding(vertical = 8.dp))
      SectionHeader(stringResource(R.string.settings_section_backup))
      ListItem(
        headlineContent = { Text(stringResource(R.string.settings_export)) },
        supportingContent = { Text(stringResource(R.string.settings_export_hint)) },
        trailingContent = { TextButton(onClick = onExport) { Text(stringResource(R.string.settings_export_action)) } },
      )
      ListItem(
        headlineContent = { Text(stringResource(R.string.settings_import)) },
        supportingContent = { Text(stringResource(R.string.settings_import_hint)) },
        trailingContent = { TextButton(onClick = onImport) { Text(stringResource(R.string.settings_import_action)) } },
      )

      HorizontalDivider(Modifier.padding(vertical = 8.dp))
      SectionHeader(stringResource(R.string.settings_section_about))
      ListItem(
        headlineContent = { Text(stringResource(R.string.app_name)) },
        supportingContent = { Text(stringResource(R.string.settings_about_blocklist)) },
      )
    }
  }
}

@Composable
private fun SectionHeader(text: String) {
  Text(
    text,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
  )
}

@Composable
private fun blocklistDescription(info: BlocklistInfo?): String =
  when {
    info == null -> stringResource(R.string.settings_blocklist_loading)
    info.updatedAt == null -> pluralStringResource(R.plurals.settings_blocklist_bundled, info.domainCount, info.domainCount)
    else ->
      pluralStringResource(
        R.plurals.settings_blocklist_updated_at,
        info.domainCount,
        info.domainCount,
        DateUtils.getRelativeTimeSpanString(info.updatedAt).toString(),
      )
  }

@Preview(showBackground = true)
@Composable
private fun SettingsPreview() {
  WebshelfTheme {
    SettingsContent(
      blockTrackersByDefault = true,
      blocklistInfo = BlocklistInfo(81684, null),
      updating = false,
      message = null,
      onBlockTrackersByDefaultChange = {},
      onUpdateBlocklist = {},
      onExport = {},
      onImport = {},
      onMessageShown = {},
      onBack = {},
    )
  }
}
