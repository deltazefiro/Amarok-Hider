package deltazero.amarok.ui.settings.sections

import android.content.res.Configuration
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import deltazero.amarok.R
import deltazero.amarok.ui.settings.AutomationActions
import deltazero.amarok.ui.settings.AutomationSettingsState
import deltazero.amarok.ui.settings.ClickPreferenceItem
import deltazero.amarok.ui.settings.PreferenceGroupHeader
import deltazero.amarok.ui.settings.SettingsSectionPreview
import deltazero.amarok.ui.settings.prefIcon
import deltazero.amarok.ui.settings.previewAutomationActions
import deltazero.amarok.ui.settings.previewState

private enum class AutomationDialog {
  INTENT_API,
  SHELL_COMMANDS,
}

@Composable
internal fun AutomationSection(state: AutomationSettingsState, actions: AutomationActions) {
  var dialog by rememberSaveable { mutableStateOf<AutomationDialog?>(null) }

  PreferenceGroupHeader(stringResource(R.string.automation))
  ClickPreferenceItem(
    title = stringResource(R.string.intent_api),
    summary = stringResource(R.string.intent_api_description),
    icon = prefIcon(Icons.Outlined.Sensors),
    onClick = { dialog = AutomationDialog.INTENT_API },
  )
  ClickPreferenceItem(
    title = stringResource(R.string.shell_commands),
    summary = stringResource(R.string.shell_commands_description),
    icon = prefIcon(Icons.Outlined.Terminal),
    onClick = { dialog = AutomationDialog.SHELL_COMMANDS },
  )

  when (dialog) {
    AutomationDialog.INTENT_API -> IntentApiDialog(state.intentApi, actions) { dialog = null }
    AutomationDialog.SHELL_COMMANDS ->
      ShellCommandsDialog(state.shellCommands, actions) { dialog = null }
    null -> Unit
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
