package deltazero.amarok.core

import org.junit.Assert.assertEquals
import org.junit.Test

class HiderControllerTest {
  @Test
  fun targetsForActionSkipsOnlyKeysAlreadyProcessing() {
    val running = mapOf("processing" to Hider.Action.HIDE)
    val managed = setOf("visible", "processing", "hidden")
    val hidden = setOf("hidden")

    val toHide =
      HiderOperations.targetsForAction(managed, hidden, running, Hider.Action.HIDE, bulk = false)
    val toUnhide =
      HiderOperations.targetsForAction(managed, hidden, running, Hider.Action.UNHIDE, bulk = false)

    assertEquals(setOf("visible"), toHide)
    assertEquals(setOf("hidden"), toUnhide)
  }

  @Test
  fun forceUnhideTargetsAllManagedKeysRegardlessOfPersistedHiddenState() {
    val managed = setOf("visible", "hidden")
    val hidden = setOf("hidden")
    val toUnhide =
      HiderOperations.targetsForAction(
        managed,
        hidden,
        emptyMap(),
        Hider.Action.UNHIDE,
        bulk = true,
        force = true,
      )

    assertEquals(managed, toUnhide)
  }

  @Test
  fun aggregateStateUsesPerItemProcessingWithoutGlobalFlag() {
    assertEquals(
      Hider.State.PROCESSING,
      HiderController.computeStateForTest(
        folderStates = mapOf("/folder" to Hider.State.PROCESSING),
        appStates = mapOf("app" to Hider.State.HIDDEN),
      ),
    )
    assertEquals(
      Hider.State.HIDDEN,
      HiderController.computeStateForTest(
        folderStates = mapOf("/folder" to Hider.State.HIDDEN),
        appStates = mapOf("app" to Hider.State.HIDDEN),
      ),
    )
    assertEquals(
      Hider.State.VISIBLE,
      HiderController.computeStateForTest(
        folderStates = mapOf("/folder" to Hider.State.VISIBLE),
        appStates = mapOf("app" to Hider.State.HIDDEN),
      ),
    )
  }
}
