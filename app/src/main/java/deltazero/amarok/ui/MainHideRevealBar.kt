package deltazero.amarok.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavBackStackEntry
import deltazero.amarok.core.Hider
import deltazero.amarok.core.HiderStateRepository

private data class BarState(
  val scope: AmarokRoute,
  val counts: VisibilityCounts,
  val isProcessing: Boolean,
)

@Composable
internal fun MainHideRevealBar(
  entry: NavBackStackEntry?,
  repository: HiderStateRepository,
  onProcessAll: (Hider.Action) -> Unit,
) {
  val context = LocalContext.current
  val state =
    when (entry?.destination?.route) {
      AmarokRoute.DASHBOARD.route ->
        BarState(
          AmarokRoute.DASHBOARD,
          repository.appCounts() + repository.folderCounts(),
          Hider.state.collectAsState().value == Hider.State.PROCESSING,
        )
      AmarokRoute.APPS.route -> {
        val apps by hiltViewModel<AppsViewModel>(entry).managedApps.collectAsState()
        if (apps?.isEmpty() == true) null
        else
          BarState(
            AmarokRoute.APPS,
            repository.appCounts(),
            Hider.appStates.collectAsState().value.containsValue(Hider.State.PROCESSING),
          )
      }
      AmarokRoute.FILES.route ->
        BarState(
          AmarokRoute.FILES,
          repository.folderCounts(),
          Hider.folderStates.collectAsState().value.containsValue(Hider.State.PROCESSING),
        )
      else -> null
    }?.takeIf { it.scope == AmarokRoute.DASHBOARD || it.counts.total > 0 }

  // Keep only the visuals during exit, never the previous tab's actions.
  var lastVisible by remember { mutableStateOf<BarState?>(null) }
  if (state != null) SideEffect { lastVisible = state }

  AnimatedVisibility(
    visible = state != null,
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
    val display = state ?: lastVisible ?: return@AnimatedVisibility
    HideRevealBar(
      counts = display.counts,
      scope = display.scope,
      isProcessing = display.isProcessing,
      enabled = state != null,
      onAction = { action ->
        when (state?.scope) {
          AmarokRoute.DASHBOARD -> onProcessAll(action)
          AmarokRoute.APPS -> Hider.processApps(context, repository.managedApps.value, action)
          AmarokRoute.FILES ->
            Hider.processFolders(context, repository.managedFolders.value, action)
          else -> Unit
        }
      },
    )
  }
}

@Composable
private fun HiderStateRepository.appCounts() =
  VisibilityCounts(managedApps.collectAsState().value, hiddenApps.collectAsState().value)

@Composable
private fun HiderStateRepository.folderCounts() =
  VisibilityCounts(managedFolders.collectAsState().value, hiddenFolders.collectAsState().value)
