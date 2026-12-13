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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavBackStackEntry
import deltazero.amarok.core.Hider
import deltazero.amarok.core.HiderStateRepository

private data class BarState(
  val scope: Hider.Scope,
  val counts: VisibilityCounts,
  val isProcessing: Boolean,
)

@Composable
internal fun MainHideRevealBar(
  entry: NavBackStackEntry?,
  repository: HiderStateRepository,
  onProcessAll: (Hider.Action, Hider.Scope) -> Unit,
) {
  val state =
    when (entry?.destination?.route) {
      AmarokRoute.DASHBOARD.route -> {
        val apps by Hider.appActions.collectAsState()
        val folders by Hider.folderActions.collectAsState()
        BarState(
          Hider.Scope.ALL,
          repository.appCounts(apps) + repository.folderCounts(folders),
          apps.isNotEmpty() || folders.isNotEmpty(),
        )
      }
      AmarokRoute.APPS.route -> {
        val apps by hiltViewModel<AppsViewModel>(entry).managedApps.collectAsState()
        val actions by Hider.appActions.collectAsState()
        if (apps?.isEmpty() == true) null
        else BarState(Hider.Scope.APPS, repository.appCounts(actions), actions.isNotEmpty())
      }
      AmarokRoute.FILES.route -> {
        val actions by Hider.folderActions.collectAsState()
        BarState(Hider.Scope.FILES, repository.folderCounts(actions), actions.isNotEmpty())
      }
      else -> null
    }?.takeIf { it.scope == Hider.Scope.ALL || it.counts.total > 0 }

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
      onAction = { action -> if (state != null) onProcessAll(action, state.scope) },
    )
  }
}

@Composable
private fun HiderStateRepository.appCounts(actions: Map<String, Hider.Action>) =
  projectedCounts(managedApps.collectAsState().value, hiddenApps.collectAsState().value, actions)

@Composable
private fun HiderStateRepository.folderCounts(actions: Map<String, Hider.Action>) =
  projectedCounts(managedFolders.collectAsState().value, hiddenFolders.collectAsState().value, actions)

// Count in-flight items by their destination, so the inverse is available immediately.
private fun projectedCounts(
  managed: Set<String>,
  hidden: Set<String>,
  actions: Map<String, Hider.Action>,
): VisibilityCounts {
  val hiddenCount =
    managed.count { key ->
      when (actions[key]) {
        Hider.Action.HIDE -> true
        Hider.Action.UNHIDE -> false
        null -> key in hidden
      }
    }
  return VisibilityCounts(managed.size, hiddenCount)
}
