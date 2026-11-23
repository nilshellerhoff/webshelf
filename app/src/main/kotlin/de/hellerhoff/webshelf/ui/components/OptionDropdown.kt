package de.hellerhoff.webshelf.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.hellerhoff.webshelf.R
import de.hellerhoff.webshelf.data.db.ContainerEntity

/** Read-only dropdown to pick one of [options] (value to label). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> OptionDropdown(
  label: String,
  options: List<Pair<T, String>>,
  selected: T,
  onSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
  supportingText: String? = null,
) {
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
    OutlinedTextField(
      value = options.firstOrNull { it.first == selected }?.second.orEmpty(),
      onValueChange = {},
      readOnly = true,
      label = { Text(label) },
      supportingText = supportingText?.let { { Text(it) } },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
    )
    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      options.forEach { (value, text) ->
        DropdownMenuItem(
          text = { Text(text) },
          onClick = {
            expanded = false
            onSelect(value)
          },
        )
      }
    }
  }
}

/**
 * Container choice (FR-4, FR-42, FR-54). `null` stands for "new container"; [newLabel] lets the
 * edit screen phrase it differently.
 */
@Composable
fun ContainerPicker(
  containers: List<ContainerEntity>,
  selected: Long?,
  onSelect: (Long?) -> Unit,
  modifier: Modifier = Modifier,
  newLabel: String = stringResource(R.string.container_new),
  supportingText: String? = null,
) {
  OptionDropdown(
    label = stringResource(R.string.container_label),
    options = listOf<Pair<Long?, String>>(null to newLabel) + containers.map { it.id to it.name },
    selected = selected,
    onSelect = onSelect,
    modifier = modifier.fillMaxWidth(),
    supportingText = supportingText,
  )
}
