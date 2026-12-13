package deltazero.amarok.ui

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import dagger.hilt.android.AndroidEntryPoint
import deltazero.amarok.R
import deltazero.amarok.core.SettingsRepository
import deltazero.amarok.ui.theme.AmarokTheme
import javax.inject.Inject

@AndroidEntryPoint
class SetPasswordFragment : BottomSheetDialogFragment() {
  @Inject lateinit var settingsRepo: SettingsRepository

  fun interface OnSetPasswordCallback {
    fun onSetPassword(password: String?)
  }

  private var callback: OnSetPasswordCallback? = null

  override fun onCreateView(
    inflater: LayoutInflater,
    container: ViewGroup?,
    savedInstanceState: Bundle?,
  ): View =
    ComposeView(requireContext()).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
      setContent {
        val settings by settingsRepo.settings.collectAsState()
        AmarokTheme(dynamicColor = settings.dynamicColor) {
          SetPasswordSheet(
            onConfirm = { password ->
              callback?.onSetPassword(password)
              dismiss()
            },
            onCancel = {
              callback?.onSetPassword(null)
              dismiss()
            },
          )
        }
      }
    }

  fun setCallback(callback: OnSetPasswordCallback?): SetPasswordFragment {
    this.callback = callback
    return this
  }

  override fun onCancel(dialog: DialogInterface) {
    callback?.onSetPassword(null)
    super.onCancel(dialog)
  }
}

@Composable
private fun SetPasswordSheet(onConfirm: (String) -> Unit, onCancel: () -> Unit) {
  var password by remember { mutableStateOf("") }
  var confirmPassword by remember { mutableStateOf("") }
  var showError by remember { mutableStateOf(false) }
  fun hasValidLength() = password.length in 3..15

  PasswordSheet(
    title = stringResource(R.string.set_password),
    confirmLabel = stringResource(R.string.ok),
    onConfirm = {
      if (hasValidLength() && password == confirmPassword) onConfirm(password) else showError = true
    },
    onCancel = onCancel,
  ) {
    PasswordField(
      label = stringResource(R.string.password),
      value = password,
      error =
        if (showError && !hasValidLength()) stringResource(R.string.password_length_error) else null,
    ) {
      password = it
      showError = false
    }
    PasswordField(
      label = stringResource(R.string.confirm_password),
      value = confirmPassword,
      error =
        if (showError && hasValidLength()) stringResource(R.string.password_mismatch_error)
        else null,
    ) {
      confirmPassword = it
      showError = false
    }
  }
}
