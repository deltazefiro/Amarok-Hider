package deltazero.amarok.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.LayoutRes
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import deltazero.amarok.R

class CountdownConfirmDialog private constructor(builder: Builder) {
  private val context: Context = builder.context
  private val title: String = builder.title
  private val message: CharSequence = builder.message
  private val contentLayout = builder.contentLayout
  private val countdownSeconds: Int = builder.countdownSeconds
  private val onConfirmAction: Runnable? = builder.onConfirmAction
  private val onCancelAction: Runnable? = builder.onCancelAction

  fun show() {
    val dialog =
      MaterialAlertDialogBuilder(context)
        .setTitle(title)
        .apply { if (contentLayout != null) setView(contentLayout) else setMessage(message) }
        .setPositiveButton(R.string.confirm) { _, _ -> onConfirmAction?.run() }
        .setNegativeButton(android.R.string.cancel) { _, _ -> onCancelAction?.run() }
        .show()

    val button = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
    val handler = Handler(Looper.getMainLooper())
    val countdown =
      object : Runnable, DefaultLifecycleObserver {
        private var remaining = countdownSeconds

        override fun onDestroy(owner: LifecycleOwner) {
          dialog.dismiss()
        }

        override fun run() {
          button.isEnabled = remaining <= 0
          if (remaining > 0) {
            button.text = context.getString(R.string.confirm_with_countdown, remaining)
            remaining--
            handler.postDelayed(this, 1000)
          } else {
            button.setText(R.string.confirm)
          }
        }
      }
    val lifecycle = (context as? LifecycleOwner)?.lifecycle
    lifecycle?.addObserver(countdown)
    dialog.setOnDismissListener {
      handler.removeCallbacks(countdown)
      lifecycle?.removeObserver(countdown)
    }
    countdown.run()
  }

  class Builder internal constructor(internal val context: Context) {
    internal var title: String = ""
    internal var message: CharSequence = ""
    @LayoutRes internal var contentLayout: Int? = null
    internal var countdownSeconds: Int = 5
    internal var onConfirmAction: Runnable? = null
    internal var onCancelAction: Runnable? = null

    fun setTitle(title: String): Builder {
      this.title = title
      return this
    }

    fun setTitle(titleResId: Int): Builder {
      title = context.getString(titleResId)
      return this
    }

    fun setMessage(message: CharSequence): Builder {
      this.message = message
      return this
    }

    fun setMessage(messageResId: Int): Builder {
      message = context.getText(messageResId)
      return this
    }

    fun setContentLayout(@LayoutRes layout: Int): Builder {
      contentLayout = layout
      return this
    }

    fun setCountdownSeconds(seconds: Int): Builder {
      countdownSeconds = seconds
      return this
    }

    fun setOnConfirmAction(action: Runnable?): Builder {
      onConfirmAction = action
      return this
    }

    fun setOnCancelAction(action: Runnable?): Builder {
      onCancelAction = action
      return this
    }

    fun build(): CountdownConfirmDialog = CountdownConfirmDialog(this)

    fun show() {
      build().show()
    }
  }
}
