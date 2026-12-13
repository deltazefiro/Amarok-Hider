package deltazero.amarok.ui.settings.sections

import android.content.ClipData
import android.content.res.Configuration
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import deltazero.amarok.R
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

  if (showGuide) IntentGuideDialog { showGuide = false }
  if (showCommands) {
    ShellCommandsDialog(state.shellCommands, actions, onDismiss = { showCommands = false })
  }
}

@Composable
private fun IntentGuideDialog(onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.intent_api)) },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.intent_api_guide))
        BroadcastExample(stringResource(R.string.hide), ActionReceiver.ACTION_HIDE)
        BroadcastExample(stringResource(R.string.unhide), ActionReceiver.ACTION_UNHIDE)
        BroadcastExample(stringResource(R.string.intent_api_toggle), ActionReceiver.ACTION_TOGGLE)
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
  )
}

@Composable
private fun BroadcastExample(label: String, action: String) {
  val context = LocalContext.current
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  val example = "adb shell am broadcast -a $action -p ${context.packageName}"
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
    IconButton(
      onClick = {
        scope.launch {
          clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(label, example)))
          if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(context, R.string.intent_api_copied, Toast.LENGTH_SHORT).show()
          }
        }
      }
    ) {
      Icon(Icons.Outlined.ContentCopy, stringResource(R.string.intent_api_copy, label))
    }
  }
  Text(example, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AutomationSectionPreview() {
  SettingsSectionPreview {
    AutomationSection(state = previewState().automation, actions = previewAutomationActions)
  }
}
