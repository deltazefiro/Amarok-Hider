package deltazero.amarok.ui.settings.sections

import android.content.ClipData
import android.content.ClipDescription
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import deltazero.amarok.R
import deltazero.amarok.core.IntentApiSettings
import deltazero.amarok.receivers.ActionReceiver
import deltazero.amarok.ui.settings.AutomationActions
import deltazero.amarok.ui.settings.AutomationSettingsState
import deltazero.amarok.ui.settings.ClickPreferenceItem
import deltazero.amarok.ui.settings.PreferenceGroupHeader
import deltazero.amarok.ui.settings.SettingsSectionPreview
import deltazero.amarok.ui.settings.prefIcon
import deltazero.amarok.ui.settings.previewAutomationActions
import deltazero.amarok.ui.settings.previewState
import kotlinx.coroutines.launch

@Composable
internal fun AutomationSection(state: AutomationSettingsState, actions: AutomationActions) {
  var showGuide by rememberSaveable { mutableStateOf(false) }
  var showCommands by rememberSaveable { mutableStateOf(false) }

  PreferenceGroupHeader(stringResource(R.string.automation))
  ClickPreferenceItem(
    title = stringResource(R.string.intent_api),
    summary = stringResource(R.string.intent_api_description),
    icon = prefIcon(Icons.Outlined.Sensors),
    onClick = { showGuide = true },
  )
  ClickPreferenceItem(
    title = stringResource(R.string.shell_commands),
    summary = stringResource(R.string.shell_commands_description),
    icon = prefIcon(Icons.Outlined.Terminal),
    onClick = { showCommands = true },
  )

  if (showGuide) IntentGuideDialog(state.intentApi, actions) { showGuide = false }
  if (showCommands) {
    ShellCommandsDialog(state.shellCommands, actions, onDismiss = { showCommands = false })
  }
}

@Composable
private fun IntentGuideDialog(
  api: IntentApiSettings,
  actions: AutomationActions,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val docsUrl = stringResource(R.string.doc_url) + "api.html"
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.intent_api)) },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        ApiAccess(api, actions)
        if (api.enabled) {
          Text(
            stringResource(R.string.intent_api_commands),
            modifier = Modifier.padding(start = 14.dp, bottom = 6.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BroadcastExample(stringResource(R.string.hide), ActionReceiver.ACTION_HIDE, api.key)
            BroadcastExample(stringResource(R.string.unhide), ActionReceiver.ACTION_UNHIDE, api.key)
            BroadcastExample(
              stringResource(R.string.intent_api_toggle),
              ActionReceiver.ACTION_TOGGLE,
              api.key,
            )
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    dismissButton = {
      TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(docsUrl))) }) {
        Text(stringResource(R.string.intent_api_docs))
        Spacer(Modifier.width(6.dp))
        Icon(
          Icons.AutoMirrored.Outlined.OpenInNew,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
      }
    },
  )
}

@Composable
private fun ApiAccess(api: IntentApiSettings, actions: AutomationActions) {
  var confirmReset by rememberSaveable { mutableStateOf(false) }
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.padding(bottom = if (api.enabled) 18.dp else 0.dp),
  ) {
    Column {
      ApiSwitch(
        title = stringResource(R.string.intent_api_enable),
        checked = api.enabled,
        onChange = actions.setIntentApiEnabled,
        summary = stringResource(R.string.intent_api_description),
      )
      if (api.enabled) {
        ApiSwitch(
          stringResource(R.string.intent_api_require_key),
          api.key != null,
          actions.setIntentApiKeyRequired,
        )
        if (api.key != null) {
          Surface(
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = api.key,
                modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
              )
              val copyKey = stringResource(R.string.intent_api_copy_key)
              IconButton(onClick = rememberCopyAction(copyKey, api.key, sensitive = true)) {
                Icon(Icons.Outlined.ContentCopy, copyKey, modifier = Modifier.size(18.dp))
              }
              IconButton(onClick = { confirmReset = true }) {
                Icon(
                  Icons.Outlined.Refresh,
                  contentDescription = stringResource(R.string.intent_api_reset_key),
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      }
    }
  }
  if (confirmReset) {
    AlertDialog(
      onDismissRequest = { confirmReset = false },
      title = { Text(stringResource(R.string.intent_api_reset_key)) },
      text = { Text(stringResource(R.string.intent_api_reset_warning)) },
      confirmButton = {
        TextButton(onClick = {
          actions.setIntentApiKeyRequired(true)
          confirmReset = false
        }) { Text(stringResource(R.string.intent_api_reset_key)) }
      },
      dismissButton = {
        TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) }
      },
    )
  }
}

@Composable
private fun ApiSwitch(
  title: String,
  checked: Boolean,
  onChange: (Boolean) -> Unit,
  summary: String? = null,
) {
  Row(
    modifier =
      Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
        .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(
      modifier = Modifier.weight(1f).padding(end = 8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      if (summary != null) {
        Text(
          summary,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Switch(checked = checked, onCheckedChange = null)
  }
}

@Composable
private fun RowScope.BroadcastExample(label: String, action: String, apiKey: String?) {
  val example = "adb shell am broadcast -a $action -p ${LocalContext.current.packageName}"
  val command = if (apiKey == null) example else "$example --es ${ActionReceiver.EXTRA_API_KEY} $apiKey"
  val description = stringResource(R.string.intent_api_copy, label)
  FilledTonalButton(
    onClick = rememberCopyAction(label, command, sensitive = apiKey != null),
    modifier = Modifier.weight(1f).semantics { contentDescription = description },
    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
  ) {
    Icon(
      imageVector = Icons.Outlined.ContentCopy,
      contentDescription = null,
      modifier = Modifier.size(16.dp),
      tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f),
    )
    Spacer(Modifier.width(4.dp))
    Text(label, style = MaterialTheme.typography.labelMedium)
  }
}

@Composable
private fun rememberCopyAction(label: String, text: String, sensitive: Boolean): () -> Unit {
  val context = LocalContext.current
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  return {
    scope.launch {
      val clip = ClipData.newPlainText(label, text)
      if (sensitive) {
        clip.description.extras = PersistableBundle().apply {
          putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
      }
      clipboard.setClipEntry(ClipEntry(clip))
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, R.string.intent_api_copied, Toast.LENGTH_SHORT).show()
      }
    }
  }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AutomationSectionPreview() {
  SettingsSectionPreview {
    AutomationSection(state = previewState().automation, actions = previewAutomationActions)
  }
}
