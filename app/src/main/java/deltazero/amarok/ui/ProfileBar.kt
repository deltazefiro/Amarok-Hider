package deltazero.amarok.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import deltazero.amarok.R
import deltazero.amarok.core.AppProfile

/** Opens a renaming / creation dialog for a profile name. Returns the trimmed name on confirm. */
@Composable
internal fun ProfileNameDialog(
  title: String,
  initialName: String,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  var name by remember { mutableStateOf(initialName) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        singleLine = true,
        label = { Text(stringResource(R.string.profile_name_hint)) },
      )
    },
    confirmButton = {
      TextButton(onClick = { if (name.isNotBlank()) onConfirm(name.trim()) }) {
        Text(stringResource(android.R.string.ok))
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}

/**
 * Horizontal chips for switching the active app profile. Shared by the Apps screen and the
 * Dashboard card. [onCreate] opens a name dialog for "save as new profile".
 */
@Composable
internal fun ProfileChips(
  state: ProfileUiState,
  onSelect: (AppProfile) -> Unit,
  onCreate: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    for (profile in state.profiles) {
      val selected = profile.id == state.activeProfileId
      FilterChip(
        selected = selected,
        onClick = { if (!selected) onSelect(profile) },
        leadingIcon =
          if (selected) {
            { Icon(Icons.Default.Check, contentDescription = null) }
          } else {
            null
          },
        label = { Text(profile.name) },
      )
    }
    AssistChip(
      onClick = onCreate,
      label = { Text(stringResource(R.string.profile_add)) },
      leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
    )
  }
}

/**
 * Profile switcher used in the Apps screen under the title: horizontal chips to switch profiles
 * (with a "+" chip to create), plus a kebab menu on the right with Rename / Clone / Delete for the
 * active profile.
 */
@Composable
internal fun AppsProfileBar(
  state: ProfileUiState,
  onSelect: (AppProfile) -> Unit,
  onCreate: (String) -> Unit,
  onRename: (AppProfile, String) -> Unit,
  onDelete: (AppProfile) -> Unit,
  modifier: Modifier = Modifier,
  onClone: ((AppProfile) -> Unit)? = null,
  onEditApps: (() -> Unit)? = null,
) {
  var showCreate by remember { mutableStateOf(false) }
  var renaming by remember { mutableStateOf<AppProfile?>(null) }
  var deleting by remember { mutableStateOf<AppProfile?>(null) }
  var menuExpanded by remember { mutableStateOf(false) }
  val active = state.activeProfile
  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    ProfileChips(
      state = state,
      onSelect = onSelect,
      onCreate = { showCreate = true },
      modifier = Modifier.weight(1f),
    )
    if (onEditApps != null) {
      IconButton(onClick = onEditApps) {
        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.set_hide_apps))
      }
    }
    Box {
      IconButton(onClick = { menuExpanded = true }, enabled = active != null) {
        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.profile_menu))
      }
      DropdownMenu(
        expanded = menuExpanded,
        onDismissRequest = { menuExpanded = false },
        modifier = Modifier.heightIn(max = 200.dp),
      ) {
        DropdownMenuItem(
          text = { Text(stringResource(R.string.profile_rename)) },
          onClick = {
            menuExpanded = false
            renaming = active
          },
          enabled = active != null,
          modifier = Modifier.height(36.dp),
          contentPadding = PaddingValues(horizontal = 12.dp),
        )
        DropdownMenuItem(
          text = { Text(stringResource(R.string.profile_clone)) },
          onClick = {
            menuExpanded = false
            active?.let { onClone?.invoke(it) }
          },
          enabled = active != null,
          modifier = Modifier.height(36.dp),
          contentPadding = PaddingValues(horizontal = 12.dp),
        )
        DropdownMenuItem(
          text = { Text(stringResource(R.string.profile_delete)) },
          onClick = {
            menuExpanded = false
            deleting = active
          },
          enabled = active != null,
          modifier = Modifier.height(36.dp),
          contentPadding = PaddingValues(horizontal = 12.dp),
        )
      }
    }
  }
  deleting?.let { profile ->
    AlertDialog(
      onDismissRequest = { deleting = null },
      title = { Text(stringResource(R.string.profile_delete)) },
      text = { Text(stringResource(R.string.profile_delete_message, profile.name)) },
      confirmButton = {
        TextButton(
          onClick = {
            deleting = null
            onDelete(profile)
          }
        ) {
          Text(stringResource(android.R.string.ok))
        }
      },
      dismissButton = {
        TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) }
      },
    )
  }
  if (showCreate) {
    ProfileNameDialog(
      title = stringResource(R.string.profile_add),
      initialName = "",
      onDismiss = { showCreate = false },
      onConfirm = {
        showCreate = false
        onCreate(it)
      },
    )
  }
  renaming?.let { profile ->
    ProfileNameDialog(
      title = stringResource(R.string.profile_rename),
      initialName = profile.name,
      onDismiss = { renaming = null },
      onConfirm = {
        renaming = null
        onRename(profile, it)
      },
    )
  }
}
