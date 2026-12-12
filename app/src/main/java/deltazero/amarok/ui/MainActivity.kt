package deltazero.amarok.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hjq.permissions.OnPermissionCallback
import com.skydoves.colorpickerview.ColorPickerDialog
import com.skydoves.colorpickerview.listeners.ColorEnvelopeListener
import dagger.hilt.android.AndroidEntryPoint
import deltazero.amarok.AmarokActivity
import deltazero.amarok.R
import deltazero.amarok.core.Hider
import deltazero.amarok.core.HiderStateRepository
import deltazero.amarok.ui.settings.SettingsScreen
import deltazero.amarok.ui.settings.SettingsViewModel
import deltazero.amarok.ui.theme.AmarokTheme
import deltazero.amarok.utils.PermissionUtil
import deltazero.amarok.utils.UpdateUtil
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : AmarokActivity() {

  @Inject lateinit var hiderStateRepo: HiderStateRepository
  private val settingsViewModel: SettingsViewModel by viewModels()
  private lateinit var navController: NavHostController

  private data class FloatingBarState(
    val route: String,
    val canHide: Boolean,
    val canReveal: Boolean,
    val isProcessing: Boolean,
    val onHide: () -> Unit,
    val onReveal: () -> Unit,
  )

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    setContent {
      val settings by settingsRepo.settings.collectAsState()
      val hiderState by Hider.state.collectAsState()
      val appStates by Hider.appStates.collectAsState()
      val folderStates by Hider.folderStates.collectAsState()
      val managedApps by hiderStateRepo.managedApps.collectAsState()
      val managedFolders by hiderStateRepo.managedFolders.collectAsState()
      val hiddenApps by hiderStateRepo.hiddenApps.collectAsState()
      val hiddenFolders by hiderStateRepo.hiddenFolders.collectAsState()

      AmarokTheme(dynamicColor = settings.dynamicColor) {
        navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        val showBottomBar =
          currentRoute in AmarokRoute.tabRoutes || currentRoute == AmarokRoutes.APP_PICKER

        val barState =
          when (currentRoute) {
            AmarokRoute.DASHBOARD.route -> {
              val itemCount = managedApps.size + managedFolders.size
              val hiddenCount = hiddenApps.size + hiddenFolders.size
              FloatingBarState(
                route = currentRoute,
                canHide = hiddenCount < itemCount,
                canReveal = hiddenCount > 0,
                isProcessing = hiderState == Hider.State.PROCESSING,
                onHide = { processAll(Hider.Action.HIDE) },
                onReveal = { processAll(Hider.Action.UNHIDE) },
              )
            }
            AmarokRoute.APPS.route ->
              if (managedApps.isNotEmpty()) {
                val hiddenCount = managedApps.count { it in hiddenApps }
                FloatingBarState(
                  route = currentRoute,
                  canHide = hiddenCount < managedApps.size,
                  canReveal = hiddenCount > 0,
                  isProcessing = appStates.values.any { it == Hider.State.PROCESSING },
                  onHide = { Hider.processApps(this, managedApps, Hider.Action.HIDE) },
                  onReveal = { Hider.processApps(this, managedApps, Hider.Action.UNHIDE) },
                )
              } else null
            AmarokRoute.FILES.route ->
              if (managedFolders.isNotEmpty()) {
                val hiddenCount = managedFolders.count { it in hiddenFolders }
                FloatingBarState(
                  route = currentRoute,
                  canHide = hiddenCount < managedFolders.size,
                  canReveal = hiddenCount > 0,
                  isProcessing = folderStates.values.any { it == Hider.State.PROCESSING },
                  onHide = { Hider.processFolders(this, managedFolders, Hider.Action.HIDE) },
                  onReveal = { Hider.processFolders(this, managedFolders, Hider.Action.UNHIDE) },
                )
              } else null
            else -> null
          }
        var lastBarState by remember { mutableStateOf(barState) }
        if (barState != null) lastBarState = barState

        Scaffold(
          bottomBar = { if (showBottomBar) AmarokNavigationBar(navController) },
          floatingActionButton = {
            AnimatedVisibility(
              visible = barState != null,
              enter =
                fadeIn(tween(180)) +
                  scaleIn(
                    initialScale = 0.8f,
                    animationSpec =
                      spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                      ),
                  ),
              exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.8f, animationSpec = tween(140)),
            ) {
              lastBarState?.let { state ->
                HideRevealBar(
                  canHide = state.canHide,
                  canReveal = state.canReveal,
                  isProcessing = state.isProcessing,
                  onHide = state.onHide,
                  onReveal = state.onReveal,
                  scopeKey = state.route,
                )
              }
            }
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
              AppsScreen(
                managedAppCount = managedApps.size,
                onOpenEditor = { navController.navigate(AmarokRoutes.APP_PICKER) },
              )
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
                onShowCountdownConfirm = { onConfirm, onCancel ->
                  CountdownConfirmDialog.Builder(this@MainActivity)
                    .setTitle(R.string.hide_amarok_icon_dialog_title)
                    .setMessage(R.string.hide_amarok_icon_dialog_message)
                    .setCountdownSeconds(10)
                    .setOnConfirmAction(onConfirm)
                    .setOnCancelAction(onCancel)
                    .show()
                },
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
                onShowColorPicker = {
                  val builder =
                    ColorPickerDialog.Builder(this@MainActivity)
                      .setTitle(R.string.panic_button_color)
                      .setPreferenceName("PanicButtonColorPicker")
                      .setPositiveButton(
                        getString(android.R.string.ok),
                        ColorEnvelopeListener { envelope, _ ->
                          lifecycleScope.launch(Dispatchers.IO) {
                            settingsRepo.setPanicButtonColor(envelope.color)
                          }
                        },
                      )
                      .setNegativeButton(getString(android.R.string.cancel)) { dialog, _ ->
                        dialog.dismiss()
                      }
                      .attachAlphaSlideBar(true)
                      .attachBrightnessSlideBar(true)
                      .setBottomSpace(12)
                  builder.colorPickerView.setInitialColor(
                    settingsRepo.settings.value.panicButtonColor
                  )
                  builder.show()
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

  private fun processAll(action: Hider.Action) {
    val appErr = Hider.appHiderError.value
    if (appErr != 0) {
      showNoHiderDialog(appErr)
      return
    }
    val fileErr = Hider.fileHiderError.value
    if (fileErr != 0) {
      showNoHiderDialog(fileErr)
      return
    }
    Hider.processAll(this, action)
  }

  private fun navigateToSettings() {
    navController.navigate(AmarokRoute.SETTINGS.route) {
      popUpTo(navController.graph.startDestinationId) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  private fun showNoHiderDialog(msgResID: Int) {
    MaterialAlertDialogBuilder(this)
      .setTitle(R.string.apphider_not_ava_title)
      .setMessage(msgResID)
      .setPositiveButton(R.string.more_settings) { _, _ -> navigateToSettings() }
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
