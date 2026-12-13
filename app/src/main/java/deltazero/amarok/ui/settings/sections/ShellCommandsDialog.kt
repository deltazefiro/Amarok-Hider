package deltazero.amarok.ui.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import deltazero.amarok.R
import deltazero.amarok.core.CommandTrigger
import deltazero.amarok.core.ShellCommand
import deltazero.amarok.ui.settings.AutomationActions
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
          CommandSummary(deleting)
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
      LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (commands.isEmpty()) {
          item {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
              ) {
                Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                  Icon(Icons.Outlined.Terminal, contentDescription = null)
                }
              }
              Text(
                stringResource(R.string.shell_commands_empty),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(stringResource(R.string.shell_commands_description), textAlign = TextAlign.Center)
            }
          }
        } else {
          item { Text(stringResource(R.string.shell_commands_help)) }
          items(commands, key = { it.id }) { command ->
            Surface(
              onClick = { editId = command.id },
              shape = MaterialTheme.shapes.medium,
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                CommandSummary(command, Modifier.weight(1f).padding(vertical = 12.dp), maxLines = 2)
                IconButton(onClick = { deleteId = command.id }) {
                  Icon(
                    Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.command_delete),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { adding = true }) {
        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.command_add))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.shell_commands_close)) }
    },
  )
}

@Composable
private fun CommandSummary(command: ShellCommand, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
  Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      stringResource(command.trigger.label()),
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.primary,
    )
    Text(
      command.command,
      style = MaterialTheme.typography.bodySmall,
      fontFamily = FontFamily.Monospace,
      maxLines = maxLines,
      overflow = TextOverflow.Ellipsis,
    )
    if (command.allowExternal) {
      Text(
        stringResource(R.string.command_external_enabled),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.error,
      )
    }
  }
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
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        TriggerPicker(trigger) { trigger = it }
        OutlinedTextField(
          value = command,
          onValueChange = { command = it },
          modifier = Modifier.fillMaxWidth(),
          label = { Text(stringResource(R.string.command_text)) },
          shape = MaterialTheme.shapes.medium,
          textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
          minLines = 3,
          maxLines = 5,
        )
        Text(stringResource(R.string.command_permissions), style = MaterialTheme.typography.bodySmall)
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = if (allowExternal) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
          Column(
            Modifier.toggleable(allowExternal, role = Role.Switch) { allowExternal = it }
              .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                stringResource(R.string.command_allow_external),
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                style = MaterialTheme.typography.titleSmall,
              )
              Switch(checked = allowExternal, onCheckedChange = null)
            }
            Text(
              stringResource(R.string.command_external_warning),
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TriggerPicker(trigger: CommandTrigger, onSelect: (CommandTrigger) -> Unit) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  ExposedDropdownMenuBox(expanded, onExpandedChange = { expanded = it }) {
    OutlinedTextField(
      value = stringResource(trigger.label()),
      onValueChange = {},
      readOnly = true,
      modifier = Modifier.fillMaxWidth().menuAnchor(androidx.compose.material3.ExposedDropdownMenuAnchorType.PrimaryNotEditable),
      label = { Text(stringResource(R.string.command_trigger)) },
      textStyle = MaterialTheme.typography.bodyMedium,
      shape = MaterialTheme.shapes.medium,
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
    )
    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      CommandTrigger.entries.forEach { option ->
        DropdownMenuItem(
          text = {
            Text(
              stringResource(option.label()),
              style = MaterialTheme.typography.bodyMedium,
              color = if (option == trigger) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
            )
          },
          onClick = {
            onSelect(option)
            expanded = false
          },
        )
      }
    }
  }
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
