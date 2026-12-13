package deltazero.amarok.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import deltazero.amarok.R
import deltazero.amarok.receivers.DialerReceiver

@Composable
internal fun DialerTestDialog(onDismiss: () -> Unit, onCloseAmarok: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.dialer_test_title)) },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Text(stringResource(R.string.dialer_test_message))
        DialerStep(1) { Text(stringResource(R.string.dialer_test_close)) }
        DialerStep(2) {
          Text(stringResource(R.string.dialer_test_enter))
          Text(
            text = DialerReceiver.DIAL_SEQUENCE,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = stringResource(R.string.dialer_test_hint),
            style = MaterialTheme.typography.bodySmall,
          )
        }
        Text(stringResource(R.string.dialer_test_expected_result))
      }
    },
    confirmButton = {
      TextButton(onClick = onCloseAmarok) { Text(stringResource(R.string.close_amarok)) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}

@Composable
private fun DialerStep(number: Int, content: @Composable () -> Unit) {
  Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(
      modifier =
        Modifier.sizeIn(minWidth = 24.dp, minHeight = 24.dp)
          .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = number.toString(),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      content()
    }
  }
}
