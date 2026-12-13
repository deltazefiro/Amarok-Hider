package deltazero.amarok.utils

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager.GET_META_DATA
import android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS
import android.content.pm.PackageManager.MATCH_UNINSTALLED_PACKAGES
import android.content.pm.PackageManager.NameNotFoundException
import android.content.res.Resources
import deltazero.amarok.R
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class AppInfoUtil(context: Context) {
  private val pkgMgr = context.packageManager
  private val refreshSequence = AtomicLong()
  private val predefinedRootApps =
    context.resources.getStringArray(R.array.root_app_packages).toSet()

  suspend fun resolveManagedApps(packages: Set<String>): List<AppInfo> {
    val iconRefreshKey = refreshSequence.incrementAndGet()
    return packages
      .mapNotNull { name ->
        currentCoroutineContext().ensureActive()
        resolveApp(name, iconRefreshKey) { pkgMgr.getApplicationInfo(name, APP_FLAGS) }
      }
      .sortedBy { it.label() }
  }

  fun loadInstalledApps(managed: Set<String>): List<AppInfo> {
    val iconRefreshKey = refreshSequence.incrementAndGet()
    return pkgMgr
      .getInstalledApplications(APP_FLAGS)
      .mapNotNull { info -> resolveApp(info.packageName, iconRefreshKey) { info } }
      .sortedWith(compareBy({ it.packageName() !in managed }, { it.label() }))
  }

  private inline fun resolveApp(
    packageName: String,
    iconRefreshKey: Long,
    lookup: () -> ApplicationInfo,
  ): AppInfo? {
    if (packageName.contains("deltazero.amarok")) return null
    return try {
      val info = lookup()
      AppInfo(
        info.packageName,
        pkgMgr.getApplicationLabel(info).toString(),
        isSystemApp = info.flags and ApplicationInfo.FLAG_SYSTEM != 0,
        isRootApp =
          info.metaData?.containsKey("xposedmodule") == true ||
            info.packageName in predefinedRootApps,
        iconRefreshKey = iconRefreshKey,
      )
    } catch (_: NameNotFoundException) {
      null
    } catch (_: Resources.NotFoundException) {
      null
    } catch (_: SecurityException) {
      null
    }
  }

  data class AppInfo(
    private val packageName: String,
    private val label: String,
    val isSystemApp: Boolean,
    val isRootApp: Boolean,
    val iconRefreshKey: Long = 0,
  ) {
    fun packageName(): String = packageName

    fun label(): String = label

    fun matches(query: String): Boolean =
      query.isEmpty() || containsIgnoreCase(label, query) || containsIgnoreCase(packageName, query)
  }

  companion object {
    private const val APP_FLAGS =
      GET_META_DATA or MATCH_DISABLED_COMPONENTS or MATCH_UNINSTALLED_PACKAGES

    @JvmStatic
    private fun containsIgnoreCase(str: String?, searchStr: String?): Boolean {
      if (str == null || searchStr == null) return false
      if (searchStr.isEmpty()) return true
      return str.lowercase(Locale.getDefault()).contains(searchStr.lowercase(Locale.getDefault()))
    }
  }
}
