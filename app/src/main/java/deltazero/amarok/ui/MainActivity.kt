package deltazero.amarok.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hjq.permissions.OnPermissionCallback
import dagger.hilt.android.AndroidEntryPoint
import deltazero.amarok.AmarokActivity
import deltazero.amarok.R
import deltazero.amarok.core.Hider
import deltazero.amarok.core.HiderStateRepository
import deltazero.amarok.receivers.DialerReceiver
import deltazero.amarok.ui.settings.DialerTestDialog
import deltazero.amarok.ui.settings.SettingsScreen
import deltazero.amarok.ui.settings.SettingsViewModel
import deltazero.amarok.ui.theme.AmarokTheme
import deltazero.amarok.utils.LauncherIconController
import deltazero.amarok.utils.PermissionUtil
import deltazero.amarok.utils.UpdateUtil
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal class DialerLaunchState : ViewModel() {
  var awaitingUnlock = false
}

@AndroidEntryPoint
class MainActivity : AmarokActivity() {

  @Inject lateinit var hiderStateRepo: HiderStateRepository
  private val settingsViewModel: SettingsViewModel by viewModels()
  private lateinit var navController: NavHostController
  private val dialerLaunch by viewModels<DialerLaunchState>()
  private var showDialerTest by mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    setContent {
      val settings by settingsRepo.settings.collectAsState()

      AmarokTheme(dynamicColor = settings.dynamicColor) {
        if (showDialerTest) {
          DialerTestDialog(
            onDismiss = { showDialerTest = false },
            onCloseAmarok = { finishAndRemoveTask() },
          )
        }
        navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        val showBottomBar =
          currentRoute in AmarokRoute.tabRoutes || currentRoute == AmarokRoutes.APP_PICKER

        Scaffold(
          bottomBar = { if (showBottomBar) AmarokNavigationBar(navController) },
          floatingActionButton = {
            MainHideRevealBar(backStackEntry, hiderStateRepo, ::processAll)
          },
          // Let each screen's top app bar own the status-bar area so it draws
          // edge-to-edge behind it; only the bottom/horizontal insets are consumed here.
          contentWindowInsets =
            WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        ) { padding ->
          NavHost(
            navController = navController,
            startDestination = AmarokRoute.DASHBOARD.route,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            enterTransition = {
              tabSlideDirection()?.let { slideIntoContainer(it, tween(300)) }
                ?: fadeIn(tween(durationMillis = 210, delayMillis = 90))
            },
            exitTransition = {
              tabSlideDirection()?.let { slideOutOfContainer(it, tween(300)) }
                ?: fadeOut(tween(durationMillis = 90))
            },
          ) {
            composable(AmarokRoute.DASHBOARD.route) { DashboardScreen() }
            composable(AmarokRoute.APPS.route) {
              AppsScreen(onOpenEditor = { navController.navigate(AmarokRoutes.APP_PICKER) })
            }
            composable(AmarokRoute.FILES.route) { FilesScreen() }
            composable(AmarokRoutes.APP_PICKER) {
              AppPickerScreen(onBack = { navController.popBackStack() })
            }
            composable(AmarokRoute.SETTINGS.route) {
              SettingsScreen(
                onSetPassword = { callback ->
                  SetPasswordFragment()
                    .setCallback { password -> callback(password) }
                    .show(supportFragmentManager, null)
                },
                onRequestHideIcon = ::requestHideIcon,
                onRequestNotificationPermission = { onGranted, onDenied ->
                  PermissionUtil.requestNotificationPermission(
                    this@MainActivity,
                    object : OnPermissionCallback {
                      override fun onGranted(permissions: MutableList<String>, all: Boolean) {
                        onGranted()
                      }

                      override fun onDenied(permissions: MutableList<String>, never: Boolean) {
                        onDenied()
                      }
                    },
                  )
                },
                onRequestSystemAlertPermission = { onGranted, onDenied ->
                  PermissionUtil.requestSystemAlertPermission(
                    this@MainActivity,
                    object : OnPermissionCallback {
                      override fun onGranted(permissions: MutableList<String>, all: Boolean) {
                        onGranted()
                      }

                      override fun onDenied(permissions: MutableList<String>, never: Boolean) {
                        onDenied()
                      }
                    },
                  )
                },
                viewModel = settingsViewModel,
              )
            }
          }
        }
      }
    }

    // Show welcome dialog
    if (settingsRepo.settings.value.showWelcome) {
      MaterialAlertDialogBuilder(this)
        .setTitle(R.string.welcome_title)
        .setMessage(R.string.welcome_msg)
        .setPositiveButton(R.string.ok) { _, _ -> PermissionUtil.requestStoragePermission(this) }
        .setNegativeButton(R.string.view_github_repo) { _, _ ->
          startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/deltazefiro/Amarok-Hider"))
          )
          PermissionUtil.requestStoragePermission(this)
        }
        .setOnCancelListener { PermissionUtil.requestStoragePermission(this) }
        .show()
      lifecycleScope.launch(Dispatchers.IO) { settingsRepo.setShowWelcome(false) }
    } else {
      PermissionUtil.requestStoragePermission(this)
    }
    if (settingsRepo.settings.value.autoUpdate) {
      UpdateUtil.checkAndNotify(this, true)
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    dialerLaunch.awaitingUnlock = false
    setIntent(intent)
  }

  override fun onResume() {
    // Check freshness now; returning from the calendar or app lock can take longer.
    if (DialerReceiver.consumeLaunch(intent)) dialerLaunch.awaitingUnlock = true
    super.onResume()
  }

  override fun onUnlockedResume() {
    if (!dialerLaunch.awaitingUnlock) return
    dialerLaunch.awaitingUnlock = false
    lifecycleScope.launch {
      if (
        LauncherIconController.recordDialerLaunch(this@MainActivity) &&
          !settingsRepo.settings.value.hideAmarokIcon
      ) {
        MaterialAlertDialogBuilder(this@MainActivity)
          .setTitle(R.string.dialer_test_success_title)
          .setMessage(R.string.dialer_test_success_message)
          .setPositiveButton(R.string.more_settings) { _, _ ->
            navController.navigateToTab(AmarokRoute.SETTINGS)
          }
          .setNegativeButton(R.string.ok, null)
          .show()
      }
    }
  }

  private fun requestHideIcon() {
    lifecycleScope.launch {
      if (!settingsViewModel.isDialerVerified()) {
        showDialerTest = true
        return@launch
      }

      CountdownConfirmDialog.Builder(this@MainActivity)
        .setTitle(R.string.hide_amarok_icon_dialog_title)
        .setMessage(
          TextUtils.expandTemplate(
            getText(R.string.hide_amarok_icon_dialog_message),
            DialerReceiver.DIAL_SEQUENCE,
          )
        )
        .setOnConfirmAction(settingsViewModel::confirmHideIcon)
        .show()
    }
  }

  private fun processAll(action: Hider.Action, target: Hider.Scope) {
    if (
      target == Hider.Scope.ALL &&
        Hider.appActions.value.isEmpty() &&
        Hider.folderActions.value.isEmpty()
    ) {
      val error = Hider.appHiderError.value.takeIf { it != 0 } ?: Hider.fileHiderError.value
      if (error != 0) {
        showNoHiderDialog(error)
        return
      }
    }
    Hider.processAll(this, action, target)
  }

  private fun showNoHiderDialog(msgResID: Int) {
    MaterialAlertDialogBuilder(this)
      .setTitle(R.string.apphider_not_ava_title)
      .setMessage(msgResID)
      .setPositiveButton(R.string.more_settings) { _, _ ->
        navController.navigateToTab(AmarokRoute.SETTINGS)
      }
      .setNegativeButton(getString(R.string.ok), null)
      .show()
  }
}

// Tabs slide in bottom-bar order; anything else (e.g. the app picker) returns null and fades.
private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabSlideDirection(): SlideDirection? {
  val from = AmarokRoute.entries.indexOfFirst { it.route == initialState.destination.route }
  val to = AmarokRoute.entries.indexOfFirst { it.route == targetState.destination.route }
  if (from < 0 || to < 0) return null
  return if (to > from) SlideDirection.Start else SlideDirection.End
}
