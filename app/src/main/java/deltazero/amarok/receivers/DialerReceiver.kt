package deltazero.amarok.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import deltazero.amarok.ui.MainActivity

class DialerReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (!isDialCode(intent)) return

    dispatch(context)
  }

  companion object {
    internal const val ACTION = "android.provider.Telephony.SECRET_CODE"
    internal const val CODE = "262765"
    internal const val DIAL_SEQUENCE = "*#*#$CODE#*#*"

    internal fun isDialCode(intent: Intent): Boolean {
      val code = intent.data
      return intent.action == ACTION && code?.scheme == "android_secret_code" && code.host == CODE
    }

    internal fun dispatch(context: Context) {
      context.startActivity(
        Intent(context, MainActivity::class.java)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
      )
    }
  }
}
