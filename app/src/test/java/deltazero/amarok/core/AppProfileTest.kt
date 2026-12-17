package deltazero.amarok.core

import deltazero.amarok.ui.ProfileUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppProfileTest {
  @Test
  fun profileRoundTripsThroughJsonAndCanonicalizesLegacyKeys() {
    val profile =
      AppProfile(id = "p1", name = "Work", apps = setOf("0:com.tencent.mm", "999:com.tencent.mm"))
    val encoded =
      AppProfile.encode(
        listOf(profile, AppProfile(id = "p2", name = "Home", apps = setOf("com.android.browser")))
      )

    val decoded = AppProfile.decode(encoded)

    assertEquals(2, decoded.size)
    assertEquals("Work", decoded[0].name)
    assertEquals(setOf("0:com.tencent.mm", "999:com.tencent.mm"), decoded[0].apps)
    assertEquals(setOf("0:com.android.browser"), decoded[1].apps)
  }

  @Test
  fun malformedJsonDecodesToEmptyList() {
    assertTrue(AppProfile.decode(null).isEmpty())
    assertTrue(AppProfile.decode("").isEmpty())
    assertTrue(AppProfile.decode("not json").isEmpty())
    assertTrue(AppProfile.decode("""[{"id":"","name":"x","apps":[]}]""").isEmpty())
  }

  @Test
  fun dirtyFlagDetectsEditsSinceProfileWasSaved() {
    val profile = AppProfile(id = "p1", name = "Work", apps = setOf("0:com.a"))
    val state = ProfileUiState(listOf(profile), "p1", setOf("0:com.a", "0:com.b"))
    assertTrue(state.dirty)

    val clean = state.copy(managedApps = setOf("0:com.a"))
    assertFalse(clean.dirty)
  }

  @Test
  fun newProfileDefaultsToEmptyAndDoesNotInheritManagedApps() {
    val profile = AppProfile(name = "Work", apps = emptySet())
    assertTrue(profile.apps.isEmpty())

    val uiState =
      ProfileUiState(
        profiles = listOf(profile),
        activeProfileId = profile.id,
        managedApps = setOf("0:com.tencent.mm"),
      )
    assertTrue(uiState.dirty)
    assertEquals(setOf("0:com.tencent.mm"), uiState.managedApps)
  }
}
