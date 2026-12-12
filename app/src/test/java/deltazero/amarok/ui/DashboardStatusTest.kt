package deltazero.amarok.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardStatusTest {
  @Test
  fun hiddenRequiresEveryManagedItemHidden() {
    assertEquals(DashboardStatus.HIDDEN, VisibilityCounts(total = 4, hidden = 4).dashboardStatus)
    assertEquals(
      DashboardStatus.PARTIALLY_HIDDEN,
      VisibilityCounts(total = 4, hidden = 3).dashboardStatus,
    )
  }

  @Test
  fun visibleAndPartiallyHiddenComeFromHiddenItemCounts() {
    assertEquals(DashboardStatus.VISIBLE, VisibilityCounts(total = 4, hidden = 0).dashboardStatus)
    assertEquals(
      DashboardStatus.PARTIALLY_HIDDEN,
      VisibilityCounts(total = 4, hidden = 1).dashboardStatus,
    )
    assertEquals(DashboardStatus.VISIBLE, VisibilityCounts(total = 0, hidden = 0).dashboardStatus)
  }
}
