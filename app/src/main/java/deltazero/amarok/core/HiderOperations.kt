package deltazero.amarok.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

// One main-thread queue per scope. Disjoint batches can run concurrently.
internal class HiderOperations(
  private val scope: CoroutineScope,
  private val managed: StateFlow<Set<String>>,
  private val hidden: StateFlow<Set<String>>,
) {
  private data class Batch(
    val keys: Set<String>,
    val action: Hider.Action,
    val job: Deferred<Boolean>,
  )

  private val removing = mutableSetOf<String>()
  private val batches = mutableListOf<Batch>()
  private val _actions = MutableStateFlow<Map<String, Hider.Action>>(emptyMap())
  val actions = _actions.asStateFlow()
  val hasManagedItems
    get() = managed.value.any { it !in removing }

  // A second reversal can restore the original direction before its writer has stopped.
  fun isDraining(key: String) = batches.any { it.job.isCancelled && key in it.keys }

  // First read at controller init, after the repository loads its initial snapshot.
  val states by lazy {
    combine(managed, hidden, actions, ::deriveStates)
      .stateIn(
        scope,
        SharingStarted.Eagerly,
        deriveStates(managed.value, hidden.value, actions.value),
      )
  }

  private fun deriveStates(
    managed: Set<String>,
    hidden: Set<String>,
    running: Map<String, Hider.Action>,
  ) =
    managed.associateWith { key ->
      when (key) {
        in running -> Hider.State.PROCESSING
        in hidden -> Hider.State.HIDDEN
        else -> Hider.State.VISIBLE
      }
    }

  // Reserve on the same dispatcher as target selection, before the DataStore edit suspends.
  fun removeVisible(key: String, remove: suspend (String) -> Unit) {
    scope.launch {
      if (key in actions.value || !removing.add(key)) return@launch
      try {
        remove(key)
      } finally {
        removing.remove(key)
      }
    }
  }

  fun start(
    action: Hider.Action,
    items: Set<String>?,
    force: Boolean,
    process: suspend (Set<String>) -> Set<String>,
  ): List<Deferred<Boolean>> {
    val bulk = items == null
    val candidates = items?.intersect(managed.value) ?: managed.value
    val targets =
      targetsForAction(candidates, hidden.value, actions.value, action, bulk, force, removing)
    val continuing =
      if (bulk) batches.filter { it.action == action && it.job.isActive }.map { it.job }
      else emptyList()
    if (targets.isEmpty()) return continuing

    // Keep draining jobs until completion: a second reversal may cancel the first
    // replacement while it is still waiting for the original writer.
    val previous = batches.filter { batch -> batch.keys.any { it in targets } }.map { it.job }
    val job =
      scope.async(start = CoroutineStart.LAZY) {
        previous.joinAll()
        val completed = process(targets)
        // Keep these keys reserved until an immediate inverse can see their committed state.
        val hide = action == Hider.Action.HIDE
        hidden.first { snapshot ->
          completed.all { it !in managed.value || (it in snapshot) == hide }
        }
        completed == targets
      }
    val batch = Batch(targets, action, job)
    batches += batch
    job.invokeOnCompletion {
      scope.launch {
        batches.remove(batch)
        publishActions()
      }
    }
    previous.forEach { it.cancel() }
    publishActions()
    job.start()
    return continuing + job
  }

  private fun publishActions() {
    _actions.value = buildMap {
      for (batch in batches) {
        if (!batch.job.isCancelled) batch.keys.forEach { put(it, batch.action) }
      }
    }
  }

  companion object {
    internal fun targetsForAction(
      managed: Set<String>,
      hidden: Set<String>,
      running: Map<String, Hider.Action>,
      action: Hider.Action,
      bulk: Boolean,
      force: Boolean = false,
      removing: Set<String> = emptySet(),
    ): Set<String> =
      managed.filterTo(mutableSetOf()) { key ->
        val current = running[key]
        when {
          key in removing -> false
          current != null -> bulk && current != action
          force -> true
          action == Hider.Action.HIDE -> key !in hidden
          else -> key in hidden
        }
      }
  }
}
