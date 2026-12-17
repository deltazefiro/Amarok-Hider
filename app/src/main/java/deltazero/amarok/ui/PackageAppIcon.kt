package deltazero.amarok.ui

import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@Composable
fun PackageAppIcon(
  packageName: String,
  modifier: Modifier = Modifier,
  refreshKey: Long = 0,
  userId: Int = 0,
  placeholder: @Composable () -> Unit = {
    Icon(Icons.Default.Android, contentDescription = null, modifier = Modifier.fillMaxSize())
  },
) {
  val context = LocalContext.current
  val configuration = LocalConfiguration.current
  key(packageName, userId, configuration) {
    var icon by remember { mutableStateOf<Drawable?>(null) }

    // The previous icon stays visible while a refresh reloads it.
    LaunchedEffect(context, refreshKey) {
      icon =
        withContext(Dispatchers.IO) {
          try {
            val pm = context.packageManager
            // Clone-profile apps share the package name with the primary-user copy, so the same
            // icon resolves for both; the userId key only forces a reload per entry.
            val info =
              pm.getApplicationInfo(
                packageName,
                PackageManager.MATCH_DISABLED_COMPONENTS or
                  PackageManager.MATCH_UNINSTALLED_PACKAGES,
              )
            currentCoroutineContext().ensureActive()
            pm.getApplicationIcon(info)
          } catch (_: PackageManager.NameNotFoundException) {
            null
          } catch (_: Resources.NotFoundException) {
            null
          } catch (_: SecurityException) {
            null
          }
        }
    }

    Box(modifier) {
      if (icon == null) {
        placeholder()
      } else {
        AndroidView(
          factory = { ImageView(it) },
          update = { it.setImageDrawable(icon) },
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}
