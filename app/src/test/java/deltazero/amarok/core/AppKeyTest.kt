package deltazero.amarok.core

import deltazero.amarok.core.Hider.Action
import deltazero.amarok.core.HiderStateRepository.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppKeyTest {
  @Test
  fun keyRoundTripsUserIdAndPackageName() {
    val key = AppKey.of(999, "com.tencent.mm")
    assertEquals("999:com.tencent.mm", key)

    val parsed = AppKey.parse(key)
    assertEquals(999, parsed.userId)
    assertEquals("com.tencent.mm", parsed.packageName)
    assertEquals(999, AppKey.userIdOf(key))
    assertEquals("com.tencent.mm", AppKey.packageNameOf(key))
  }

  @Test
  fun legacyBarePackageNameIsTreatedAsPrimaryUser() {
    val parsed = AppKey.parse("com.tencent.mm")
    assertEquals(0, parsed.userId)
    assertEquals("com.tencent.mm", parsed.packageName)
    assertEquals("0:com.tencent.mm", AppKey.canonicalize("com.tencent.mm"))
  }

  @Test
  fun primaryUserKeyKeepsZeroPrefix() {
    assertEquals("0:com.tencent.mm", AppKey.canonicalize("0:com.tencent.mm"))
    assertTrue(AppKey.parse("0:com.tencent.mm").userId == 0)
  }

  @Test
  fun malformedPrefixesFallBackToPrimaryUserEntry() {
    assertEquals(AppKey(0, "1a:pkg"), AppKey.parse("1a:pkg"))
    assertEquals(AppKey(0, ":pkg"), AppKey.parse(":pkg"))
    assertEquals(AppKey(0, "5:"), AppKey.parse("5:"))
  }

  @Test
  fun cloneAndPrimaryEntriesOfSamePackageAreDistinctKeys() {
    val primary = AppKey.of(0, "com.tencent.mm")
    val clone = AppKey.of(999, "com.tencent.mm")
    assertFalse(primary == clone)
    assertEquals("0:com.tencent.mm", primary)
    assertEquals("999:com.tencent.mm", clone)
  }

  @Test
  fun targetsForActionTreatsCloneKeysAsOrdinaryKeys() {
    val managed = setOf("0:com.tencent.mm", "999:com.tencent.mm")
    val hidden = setOf("999:com.tencent.mm")

    val toHide = HiderOperations.targetsForAction(managed, hidden, emptyMap(), Action.HIDE, true)
    val toUnhide =
      HiderOperations.targetsForAction(managed, hidden, emptyMap(), Action.UNHIDE, true)

    assertEquals(setOf("0:com.tencent.mm"), toHide)
    assertEquals(setOf("999:com.tencent.mm"), toUnhide)
  }

  @Test
  fun targetEnumStillCoversAppsAndFolders() {
    assertEquals(setOf(Target.APP, Target.FOLDER), Target.entries.toSet())
  }
}
