package deltazero.amarok.ui

import android.content.Context
import android.content.Intent
import deltazero.amarok.core.Hider

class SecurityAuthForQSActivity : SecurityAuthActivity() {
  override fun onSuccess() {
    val external = intent.getBooleanExtra(EXTRA_EXTERNAL, false)
    Hider.processAll(this, Hider.Action.UNHIDE, external = external)
    super.onSuccess()
  }

  companion object {
    private const val EXTRA_EXTERNAL = "deltazero.amarok.extra.EXTERNAL"

    fun start(context: Context, external: Boolean) {
      context.startActivity(
        Intent(context, SecurityAuthForQSActivity::class.java)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          .putExtra(EXTRA_EXTERNAL, external)
      )
    }
  }
}
