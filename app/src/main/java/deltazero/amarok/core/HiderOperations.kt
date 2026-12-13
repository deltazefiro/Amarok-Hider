package deltazero.amarok.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

// One main-thread queue per scope. Disjoint batches can run concurrently.
internal class HiderOperations(private val scope: CoroutineScope) {
  private data class Batch(
    val keys: Set<String>,
    val action: Hider.Action,
    val job: Deferred<Boolean>,
  )

  private val batches = mutableListOf<Batch>()
  private val _actions = MutableStateFlow<Map<String, Hider.Action>>(emptyMap())
  val actions = _actions.asStateFlow()

  fun start(
    managed: Set<String>,
    hidden: Set<String>,
    action: Hider.Action,
    bulk: Boolean,
    force: Boolean,
    process: suspend (Set<String>) -> Boolean,
  ): List<Deferred<Boolean>> {
    val targets = targetsForAction(managed, hidden, _actions.value, action, bulk, force)
    val continuing =
      batches.filter { bulk && it.action == action && it.job.isActive }.map { it.job }
    if (targets.isEmpty()) return continuing

    // Keep draining jobs until completion: a second reversal may cancel the first
    // replacement while it is still waiting for the original writer.
    val previous = batches.filter { batch -> batch.keys.any { it in targets } }.map { it.job }
    val job =
      scope.async(start = CoroutineStart.LAZY) {
        previous.joinAll()
        process(targets)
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
    ): Set<String> =
      managed.filterTo(mutableSetOf()) { key ->
        val current = running[key]
        when {
          current != null -> bulk && current != action
          force -> true
          action == Hider.Action.HIDE -> key !in hidden
          else -> key in hidden
        }
      }
  }
}
