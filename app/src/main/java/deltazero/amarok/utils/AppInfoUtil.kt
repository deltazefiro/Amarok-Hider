package deltazero.amarok.utils

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import android.util.Log
import deltazero.amarok.R
import deltazero.amarok.core.AppKey
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Resolves installed apps, including apps that live in the current user's clone profile (MIUI /
 * HyperOS "dual apps", OEM clones). Clone apps share the package name of the primary-user app but
 * are identified by [AppInfo.key] (`"<userId>:<pkg>"`), so both copies can be managed separately.
 *
 * The app process itself cannot see clone users (listing users needs MANAGE_USERS), so clone
 * profiles are discovered through the root shell that also performs the hiding.
 */
class AppInfoUtil(context: Context) {
  private val pkgMgr = context.packageManager
  private val refreshSequence = AtomicLong()
  private val predefinedRootApps =
    context.resources.getStringArray(R.array.root_app_packages).toSet()

  private val currentUserId: Int = Process.myUid() / PER_USER_RANGE

  suspend fun resolveManagedApps(keys: Set<String>): List<AppInfo> {
    val iconRefreshKey = refreshSequence.incrementAndGet()
    return keys
      .mapNotNull { raw ->
        currentCoroutineContext().ensureActive()
        val key = AppKey.parse(raw)
        if (key.userId == currentUserId) {
          resolvePrimaryApp(key.packageName, iconRefreshKey) {
            pkgMgr.getApplicationInfo(key.packageName, APP_FLAGS)
          }
        } else {
          resolveCloneApp(key.packageName, key.userId, iconRefreshKey)
        }
      }
      .distinctBy { it.key }
      .sortedBy { it.label() }
  }

  fun loadInstalledApps(managed: Set<String>): List<AppInfo> {
    val iconRefreshKey = refreshSequence.incrementAndGet()
    val apps = buildList {
      addAll(loadPrimaryApps(iconRefreshKey))
      for (userId in cloneUserIds()) {
        if (userId != currentUserId) addAll(loadCloneApps(userId, iconRefreshKey))
      }
    }
    val managedKeys = managed.mapTo(mutableSetOf(), AppKey::canonicalize)
    return apps.sortedWith(compareBy({ it.key !in managedKeys }, { it.label() }))
  }

  private fun loadPrimaryApps(iconRefreshKey: Long): List<AppInfo> =
    pkgMgr.getInstalledApplications(APP_FLAGS).mapNotNull { info ->
      // Only apps with a launcher entry are selectable; this also excludes invisible system
      // components and the apps of the clone profile that are not exposed to this user.
      val launchable = pkgMgr.getLaunchIntentForPackage(info.packageName) != null
      resolvePrimaryApp(info.packageName, iconRefreshKey, launchable) { info }
    }

  private inline fun resolvePrimaryApp(
    packageName: String,
    iconRefreshKey: Long,
    launchable: Boolean? = null,
    lookup: () -> ApplicationInfo,
  ): AppInfo? {
    if (packageName.contains("deltazero.amarok")) return null
    return try {
      val info = lookup()
      if (launchable == false) return null
      AppInfo(
        packageName = packageName,
        label = pkgMgr.getApplicationLabel(info).toString(),
        isSystemApp = info.flags and ApplicationInfo.FLAG_SYSTEM != 0,
        isRootApp =
          info.metaData?.containsKey("xposedmodule") == true || packageName in predefinedRootApps,
        iconRefreshKey = iconRefreshKey,
        userId = currentUserId,
      )
    } catch (_: PackageManager.NameNotFoundException) {
      null
    } catch (_: android.content.res.Resources.NotFoundException) {
      null
    } catch (_: SecurityException) {
      null
    }
  }

  private fun resolveCloneApp(packageName: String, userId: Int, iconRefreshKey: Long): AppInfo? {
    if (packageName.contains("deltazero.amarok")) return null
    val info = runCatching { clonePackageInfo(packageName, userId) }.getOrNull()
    return AppInfo(
      packageName = packageName,
      label = cloneLabel(info) ?: packageName.substringAfterLast('.'),
      isSystemApp = info?.applicationInfo?.flags?.and(ApplicationInfo.FLAG_SYSTEM) != 0,
      isRootApp = false,
      iconRefreshKey = iconRefreshKey,
      userId = userId,
    )
  }

  /**
   * Lists the clone-profile apps that have a launcher entry for [userId]. Only the root shell can
   * query another user's launcher activities (`cmd package query-activities --user <id>`); the
   * system packages present in every clone profile have no launcher entry, so they are excluded.
   */
  private fun loadCloneApps(userId: Int, iconRefreshKey: Long): List<AppInfo> =
    cloneLauncherPackages(userId).mapNotNull { resolveCloneApp(it, userId, iconRefreshKey) }

  private fun cloneLauncherPackages(userId: Int): List<String> {
    val result =
      ShellChannel.exec(
        "/system/bin/cmd package query-activities --user $userId --components " +
          "-a android.intent.action.MAIN -c android.intent.category.LAUNCHER"
      )
    if (!result.isSuccess) {
      Log.w(TAG, "Failed to list clone apps for user $userId: code=${result.code}")
      return emptyList()
    }
    return result.out
      .asSequence()
      .map { it.trim() }
      .map { it.removePrefix("ComponentInfo{").substringBefore("/") }
      .filter { it.isNotEmpty() && !it.contains(' ') && !it.contains('{') }
      .distinct()
      .toList()
  }

  private fun clonePackageInfo(packageName: String, userId: Int): android.content.pm.PackageInfo? =
    runCatching {
        // PackageManager.getPackageInfo as user is a hidden but stable system API.
        val method =
          PackageManager::class
            .java
            .getMethod(
              "getPackageInfoAsUser",
              String::class.java,
              Int::class.javaPrimitiveType,
              Int::class.javaPrimitiveType,
            )
        method.invoke(pkgMgr, packageName, 0, userId) as? android.content.pm.PackageInfo
      }
      .onFailure { Log.d(TAG, "getPackageInfoAsUser failed for $packageName@$userId", it) }
      .getOrNull()

  private fun cloneLabel(info: android.content.pm.PackageInfo?): String? =
    runCatching {
        val appInfo = info?.applicationInfo ?: return@runCatching null
        if (appInfo.labelRes != 0) {
          pkgMgr.getResourcesForApplication(appInfo).getString(appInfo.labelRes)
        } else {
          appInfo.nonLocalizedLabel?.toString()
        }
      }
      .getOrNull()

  /**
   * Non-primary users on this device (MIUI/HyperOS "XSpace" dual apps, OEM clones), as reported by
   * the privileged shell (`cmd package list users`): `UserInfo{999:XSpace:801010} running`. The app
   * process itself has no MANAGE_USERS; [ShellChannel] runs the command with Shizuku's shell
   * identity when available, or the root shell otherwise.
   */
  private fun cloneUserIds(): List<Int> {
    val result = ShellChannel.exec("/system/bin/cmd package list users")
    if (!result.isSuccess) {
      Log.w(TAG, "Failed to list users: code=${result.code}")
      return emptyList()
    }
    return result.out
      .asSequence()
      .mapNotNull { USER_INFO_REGEX.find(it)?.groupValues?.get(1)?.toIntOrNull() }
      .filter { it != 0 }
      .distinct()
      .toList()
  }

  data class AppInfo(
    private val packageName: String,
    private val label: String,
    val isSystemApp: Boolean,
    val isRootApp: Boolean,
    val iconRefreshKey: Long = 0,
    val userId: Int = 0,
  ) {
    /** Stable managed-list key: `"<userId>:<packageName>"`. */
    val key: String
      get() = AppKey.of(userId, packageName)

    fun packageName(): String = packageName

    fun label(): String = label

    fun matches(query: String): Boolean =
      query.isEmpty() || containsIgnoreCase(label, query) || containsIgnoreCase(packageName, query)
  }

  companion object {
    private const val TAG = "AppInfoUtil"
    private const val PER_USER_RANGE = 100000
    private val USER_INFO_REGEX = Regex("""UserInfo\{(\d+):([^:]*):""")
    private const val APP_FLAGS =
      PackageManager.GET_META_DATA or
        PackageManager.MATCH_DISABLED_COMPONENTS or
        PackageManager.MATCH_UNINSTALLED_PACKAGES

    @JvmStatic
    private fun containsIgnoreCase(str: String?, searchStr: String?): Boolean {
      if (str == null || searchStr == null) return false
      if (searchStr.isEmpty()) return true
      return str.lowercase(Locale.getDefault()).contains(searchStr.lowercase(Locale.getDefault()))
    }
  }
}
