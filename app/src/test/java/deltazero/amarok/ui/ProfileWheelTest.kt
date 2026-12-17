package deltazero.amarok.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileWheelTest {
  @Test
  fun centeredIndexRoundsAndClampsToValidProfiles() {
    assertEquals(0, wheelCenteredIndex(0f, 3))
    assertEquals(1, wheelCenteredIndex(0.6f, 3))
    assertEquals(1, wheelCenteredIndex(1.4f, 3))
    assertEquals(2, wheelCenteredIndex(99f, 3))
    assertEquals(0, wheelCenteredIndex(-5f, 3))
    assertEquals(0, wheelCenteredIndex(null, 3))
    assertNull(wheelCenteredIndex(0f, 0))
  }
}
