package deltazero.amarok.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardStatusTest {
  @Test
  fun hiddenRequiresEveryManagedItemHidden() {
    assertEquals(DashboardStatus.HIDDEN, dashboardStatus(4, 4))
    assertEquals(DashboardStatus.PARTIALLY_HIDDEN, dashboardStatus(3, 4))
  }

  @Test
  fun visibleAndPartiallyHiddenComeFromHiddenItemCounts() {
    assertEquals(DashboardStatus.VISIBLE, dashboardStatus(0, 4))
    assertEquals(DashboardStatus.PARTIALLY_HIDDEN, dashboardStatus(1, 4))
    assertEquals(DashboardStatus.VISIBLE, dashboardStatus(0, 0))
  }
}
