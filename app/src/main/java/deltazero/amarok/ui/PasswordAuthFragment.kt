package deltazero.amarok.ui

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
import deltazero.amarok.utils.HashUtil
import javax.inject.Inject

@AndroidEntryPoint
class PasswordAuthFragment : BottomSheetDialogFragment() {
  @Inject lateinit var settingsRepo: SettingsRepository

  private var onVerifiedCallback: OnVerifiedCallback? = null

  fun interface OnVerifiedCallback {
    fun onVerified(succeed: Boolean)
  }

  override fun onCreateView(
    inflater: LayoutInflater,
    container: ViewGroup?,
    savedInstanceState: Bundle?,
  ): View {
    isCancelable = false
    return ComposeView(requireContext()).apply {
      setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
      setContent {
        val settings by settingsRepo.settings.collectAsState()
        AmarokTheme(dynamicColor = settings.dynamicColor) {
          PasswordAuthSheet(
            isCorrect = { input ->
              val password = settingsRepo.settings.value.password
              password == null || HashUtil.calculateHash(input) == password
            },
            onCancel = { onVerifiedCallback?.onVerified(false) },
            onVerified = {
              onVerifiedCallback?.onVerified(true)
              dismiss()
            },
          )
        }
      }
    }
  }

  fun setOnVerifiedCallback(onVerifiedCallback: OnVerifiedCallback?): PasswordAuthFragment {
    this.onVerifiedCallback = onVerifiedCallback
    return this
  }
}

@Composable
private fun PasswordAuthSheet(
  isCorrect: (String) -> Boolean,
  onCancel: () -> Unit,
  onVerified: () -> Unit,
) {
  var password by remember { mutableStateOf("") }
  var showError by remember { mutableStateOf(false) }

  PasswordSheet(
    title = stringResource(R.string.unlock_required),
    confirmLabel = stringResource(R.string.unlock),
    onConfirm = { if (isCorrect(password)) onVerified() else showError = true },
    onCancel = onCancel,
  ) {
    PasswordField(
      label = stringResource(R.string.password),
      value = password,
      error = if (showError) stringResource(R.string.password_incorrect) else null,
    ) {
      password = it
      showError = false
    }
  }
}
