package deltazero.amarok.ui.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import deltazero.amarok.R
import deltazero.amarok.core.CommandTrigger
import deltazero.amarok.core.ShellCommand
import deltazero.amarok.ui.settings.AutomationActions
import deltazero.amarok.ui.settings.DropdownPreferenceItem
import deltazero.amarok.ui.settings.SwitchPreferenceItem
import java.util.UUID

@Composable
internal fun ShellCommandsDialog(
  commands: List<ShellCommand>,
  actions: AutomationActions,
  onDismiss: () -> Unit,
) {
  val listState = rememberLazyListState()
  var adding by rememberSaveable { mutableStateOf(false) }
  var editId by rememberSaveable { mutableStateOf<String?>(null) }
  var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
  val editing = commands.find { it.id == editId }
  val deleting = commands.find { it.id == deleteId }

  if (adding || editing != null) {
    CommandEditorDialog(
      existing = editing,
      onSave = actions.saveShellCommand,
      onDismiss = {
        adding = false
        editId = null
      },
    )
    return
  }

  if (deleting != null) {
    AlertDialog(
      onDismissRequest = { deleteId = null },
      title = { Text(stringResource(R.string.command_delete_confirm)) },
      text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
          Text(
            stringResource(deleting.trigger.label()),
            style = MaterialTheme.typography.titleSmall,
          )
          Text(deleting.command, fontFamily = FontFamily.Monospace)
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            actions.deleteShellCommand(deleting.id)
            deleteId = null
          }
        ) {
          Text(stringResource(R.string.command_delete), color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { deleteId = null }) { Text(stringResource(R.string.cancel)) }
      },
    )
    return
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.shell_commands)) },
    text = {
      LazyColumn(state = listState) {
        item { Text(stringResource(R.string.shell_commands_help)) }
        items(commands, key = { it.id }) { command ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
              Modifier.weight(1f)
                .clickable(onClickLabel = stringResource(R.string.command_edit)) {
                  editId = command.id
                }
                .padding(vertical = 12.dp)
            ) {
              Text(
                stringResource(command.trigger.label()),
                style = MaterialTheme.typography.titleSmall,
              )
              Text(
                command.command,
                fontFamily = FontFamily.Monospace,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              if (command.allowExternal) {
                Text(
                  stringResource(R.string.command_external_enabled),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
            IconButton(onClick = { deleteId = command.id }) {
              Icon(Icons.Outlined.Delete, stringResource(R.string.command_delete))
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = { adding = true }) { Text(stringResource(R.string.command_add)) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
  )
}

@Composable
private fun CommandEditorDialog(
  existing: ShellCommand?,
  onSave: (ShellCommand) -> Unit,
  onDismiss: () -> Unit,
) {
  var trigger by rememberSaveable {
    mutableStateOf(existing?.trigger ?: CommandTrigger.HIDE_FINISHED)
  }
  var command by rememberSaveable { mutableStateOf(existing?.command.orEmpty()) }
  var allowExternal by rememberSaveable { mutableStateOf(existing?.allowExternal ?: false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(stringResource(if (existing == null) R.string.command_add else R.string.command_edit))
    },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        DropdownPreferenceItem(
          title = stringResource(R.string.command_trigger),
          selectedValue = trigger.name,
          options = CommandTrigger.entries.map { it.name to stringResource(it.label()) },
          onValueChange = { trigger = CommandTrigger.valueOf(it) },
        )
        OutlinedTextField(
          value = command,
          onValueChange = { command = it },
          modifier = Modifier.fillMaxWidth(),
          label = { Text(stringResource(R.string.command_text)) },
          textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
          minLines = 2,
          maxLines = 5,
        )
        Text(
          stringResource(R.string.command_permissions),
          modifier = Modifier.padding(top = 8.dp),
          style = MaterialTheme.typography.bodySmall,
        )
        Text(
          stringResource(R.string.command_external_warning),
          modifier = Modifier.padding(top = 12.dp),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
        SwitchPreferenceItem(
          title = stringResource(R.string.command_allow_external),
          checked = allowExternal,
          onCheckedChange = { allowExternal = it },
        )
      }
    },
    confirmButton = {
      TextButton(
        enabled = command.isNotBlank(),
        onClick = {
          val id = existing?.id ?: UUID.randomUUID().toString()
          onSave(ShellCommand(id, trigger, command, allowExternal))
          onDismiss()
        },
      ) {
        Text(stringResource(R.string.command_save))
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}

@StringRes
private fun CommandTrigger.label(): Int =
  when (this) {
    CommandTrigger.APP_HIDDEN -> R.string.command_app_hidden
    CommandTrigger.APP_REVEALED -> R.string.command_app_revealed
    CommandTrigger.FOLDER_HIDDEN -> R.string.command_folder_hidden
    CommandTrigger.FOLDER_REVEALED -> R.string.command_folder_revealed
    CommandTrigger.HIDE_FINISHED -> R.string.command_hide_finished
    CommandTrigger.REVEAL_FINISHED -> R.string.command_reveal_finished
    CommandTrigger.HIDDEN -> R.string.command_hidden
    CommandTrigger.PARTIAL -> R.string.command_partial
    CommandTrigger.VISIBLE -> R.string.command_visible
  }
