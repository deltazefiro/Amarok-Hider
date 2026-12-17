package deltazero.amarok.core

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35])
class HiderStateRepositoryProfileTest {
  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun freshInstallStartsWithOneDefaultEmptyProfileThatIsActive() = runBlocking {
    val repo = HiderStateRepository(context)
    repo.load()

    val profiles = repo.profiles.value
    assertEquals(1, profiles.size)
    val profile = profiles.single()
    assertEquals(AppProfile.DEFAULT_NAME, profile.name)
    assertTrue(profile.apps.isEmpty())
    assertEquals(profile.id, repo.activeProfileId.value)
  }

  @Test
  fun creatingProfileIsEmptyAndDeletingLastProfileRecreatesDefaultEmptyProfile() = runBlocking {
    val repo = HiderStateRepository(context)
    repo.load()

    // Put something in the managed list, then create a new empty profile.
    repo.addManagedApp("0:com.tencent.mm")
    val created = repo.createEmptyProfile("Work")
    assertTrue(created.apps.isEmpty())

    // Delete every profile: the last deletion must leave one default empty profile, active.
    val ids = repo.profiles.value.map { it.id }
    ids.forEach { repo.deleteProfile(it) }
    repo.load()

    val remaining = repo.profiles.value
    assertEquals(1, remaining.size)
    assertEquals(AppProfile.DEFAULT_NAME, remaining.single().name)
    assertTrue(remaining.single().apps.isEmpty())
    assertEquals(remaining.single().id, repo.activeProfileId.value)
    assertTrue(repo.managedApps.value.isEmpty())
  }

  @Test
  fun deletingActiveProfileHandsOverToRemainingProfile() = runBlocking {
    val repo = HiderStateRepository(context)
    repo.load()
    val work = repo.createEmptyProfile("Work")
    repo.saveProfile(work.copy(apps = setOf("0:com.a")))
    repo.activateProfile(work)

    repo.deleteProfile(work.id)

    val remaining = repo.profiles.value
    assertEquals(1, remaining.size)
    assertEquals(remaining.first().id, repo.activeProfileId.value)
    assertNotNull(remaining.first())
  }
}
