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
import kotlinx.coroutines.flow.StateFlow

private data class BarState(
  val scope: Hider.Scope,
  val counts: VisibilityCounts,
  val running: Set<Hider.Action>,
) {
  operator fun plus(other: BarState) =
    BarState(Hider.Scope.ALL, counts + other.counts, running + other.running)
}

@Composable
internal fun MainHideRevealBar(
  entry: NavBackStackEntry?,
  repository: HiderStateRepository,
  onProcessAll: (Hider.Action, Hider.Scope) -> Unit,
) {
  val state =
    when (entry?.destination?.route) {
      AmarokRoute.DASHBOARD.route -> repository.appBarState() + repository.folderBarState()
      AmarokRoute.APPS.route -> {
        val apps by hiltViewModel<AppsViewModel>(entry).managedApps.collectAsState()
        if (apps?.isEmpty() == true) null else repository.appBarState()
      }
      AmarokRoute.FILES.route -> repository.folderBarState()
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
      processing = display.running.singleOrNull(),
      enabled = state != null,
      onAction = { action -> if (state != null) onProcessAll(action, state.scope) },
    )
  }
}

@Composable
private fun HiderStateRepository.appBarState() =
  barState(Hider.Scope.APPS, managedApps, hiddenApps, Hider.appActions)

@Composable
private fun HiderStateRepository.folderBarState() =
  barState(Hider.Scope.FILES, managedFolders, hiddenFolders, Hider.folderActions)

@Composable
private fun barState(
  scope: Hider.Scope,
  managed: StateFlow<Set<String>>,
  hidden: StateFlow<Set<String>>,
  actions: StateFlow<Map<String, Hider.Action>>,
): BarState {
  val items by managed.collectAsState()
  val persisted by hidden.collectAsState()
  val active by actions.collectAsState()
  return remember(items, persisted, active) {
    // Project only changes not yet reflected in the persisted count.
    var count = persisted.size
    val running = mutableSetOf<Hider.Action>()
    for ((key, action) in active) {
      running += action
      when (action) {
        Hider.Action.HIDE -> if (key !in persisted) count++
        Hider.Action.UNHIDE -> if (key in persisted) count--
      }
    }
    BarState(scope, VisibilityCounts(items.size, count), running)
  }
}
