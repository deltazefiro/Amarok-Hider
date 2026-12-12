package deltazero.amarok.ui

// Repository hidden sets already exclude unmanaged items. Unlike per-item states they
// keep their membership while a hide or reveal is in flight.
data class VisibilityCounts(val total: Int = 0, val hidden: Int = 0) {
  constructor(managed: Set<String>, hidden: Set<String>) : this(managed.size, hidden.size)

  val canHide
    get() = hidden < total

  val canReveal
    get() = hidden > 0

  operator fun plus(other: VisibilityCounts) =
    VisibilityCounts(total + other.total, hidden + other.hidden)
}
