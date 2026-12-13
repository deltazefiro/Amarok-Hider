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
  var passwordError by remember { mutableStateOf<String?>(null) }
  var confirmError by remember { mutableStateOf<String?>(null) }
  val lengthError = stringResource(R.string.password_length_error)
  val mismatchError = stringResource(R.string.password_mismatch_error)

  PasswordSheet(
    title = stringResource(R.string.set_password),
    confirmLabel = stringResource(R.string.ok),
    onConfirm = {
      when {
        password.length !in 3..15 -> passwordError = lengthError
        password != confirmPassword -> confirmError = mismatchError
        else -> onConfirm(password)
      }
    },
    onCancel = onCancel,
  ) {
    PasswordField(stringResource(R.string.password), password, passwordError) {
      password = it
      passwordError = null
      confirmError = null
    }
    PasswordField(stringResource(R.string.confirm_password), confirmPassword, confirmError) {
      confirmPassword = it
      passwordError = null
      confirmError = null
    }
  }
}
