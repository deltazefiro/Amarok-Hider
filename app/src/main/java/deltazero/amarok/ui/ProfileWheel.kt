package deltazero.amarok.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import deltazero.amarok.core.AppProfile
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/**
 * Nearest profile index for a continuous position measured in item widths, or null when there are
 * none.
 */
internal fun wheelCenteredIndex(position: Float?, count: Int): Int? {
  if (count <= 0) return null
  return (position ?: 0f).roundToInt().coerceIn(0, count - 1)
}

/** Wraps any index into `0 until count` (correct for negative indexes). */
internal fun wrapIndex(index: Int, count: Int): Int {
  if (count <= 0) return 0
  return ((index % count) + count) % count
}

/**
 * Horizontal iOS-timer-style infinite wheel for switching app profiles, embedded in the dashboard
 * hero card.
 * - The wheel loops: profiles repeat in both directions (a LazyRow over a large virtual index
 *   range, recently scrolled by whole-profile amounts when it approaches an edge), so there is no
 *   first or last item. The profile on the anchor line is the active one.
 * - Each label scales, fades and tilts around the Y axis by its distance from the anchor line; the
 *   centered label is full size, opaque and bold, neighbours shrink to ~0.78x with reduced alpha
 *   and a slight ±22° rotationY.
 * - Releasing snaps to the nearest profile; tapping a side profile animates it to the anchor.
 * - Crossing a new item through the anchor gives a light tick haptic; [onItemSelected] fires once
 *   the list settles on a different profile.
 * - When idle only the centered label is fully opaque; neighbours fade smoothly back out after
 *   release instead of disappearing abruptly.
 */
@Composable
internal fun ProfileWheel(
  profiles: List<AppProfile>,
  activeProfileId: String?,
  color: Color,
  onItemSelected: (index: Int, profile: AppProfile) -> Unit,
  modifier: Modifier = Modifier,
  anchorOffset: Dp = 36.dp,
) {
  if (profiles.isEmpty()) return
  val count = profiles.size
  val itemWidth = 68.dp
  val itemWidthPx = with(LocalDensity.current) { itemWidth.toPx() }
  val scope = rememberCoroutineScope()
  val scrollMutex = remember { Mutex() }
  val haptics = LocalHapticFeedback.current

  // Virtual index space: enough copies of the list that the wheel never shows an edge before the
  // recentring effect scrolls it back; while one profile exists there is nothing to loop.
  val copies = if (count == 1) 1 else maxOf(7, (300 / count) + 2)
  val window = copies * count
  val centerBase = if (count == 1) 0 else (copies / 2) * count
  val initialVirtual =
    centerBase + profiles.indexOfFirst { it.id == activeProfileId }.coerceAtLeast(0)
  val state = rememberLazyListState(initialFirstVisibleItemIndex = initialVirtual)

  BoxWithConstraints(modifier = modifier.fillMaxWidth().height(44.dp)) {
    val localDensity = LocalDensity.current
    // Anchor line: the centered label's middle sits at [anchorOffset] from the wheel start (the
    // midline of the hero title). Enough trailing space lets any profile pass the anchor.
    val startPadding = (anchorOffset - itemWidth / 2).coerceAtLeast(0.dp)
    val startPaddingPx = with(localDensity) { startPadding.toPx() }
    val endPadding = (maxWidth - anchorOffset - itemWidth / 2).coerceAtLeast(anchorOffset)

    // Continuous position in virtual-item units: position N means virtual item N is on the anchor.
    val position by
      remember(itemWidthPx, startPaddingPx) {
        derivedStateOf {
          val scrolled =
            state.firstVisibleItemIndex * itemWidthPx + state.firstVisibleItemScrollOffset
          (scrolled - startPaddingPx) / itemWidthPx
        }
      }

    // Profile currently on the anchor line (wraps around).
    val centeredProfile by
      remember(count) { derivedStateOf { wrapIndex(position.roundToInt(), count) } }
    // True while the user is dragging or the wheel is animating to its snap target. Reliable
    // unlike LazyListState.isScrollInProgress, which toggles per scrollBy call.
    var interacting by remember { mutableStateOf(false) }
    // Last released profile, so a swipe that lands on the same profile still fires nothing.
    var lastCommitted by remember { mutableIntStateOf(-1) }

    // Smooth neighbour visibility: 1 while interacting, eases back to 0 once settled so side
    // labels fade out after release instead of popping off.
    val neighboursVisible = remember { Animatable(0f) }
    LaunchedEffect(interacting) {
      neighboursVisible.animateTo(
        targetValue = if (interacting) 1f else 0f,
        animationSpec =
          tween(durationMillis = if (interacting) 100 else 260, easing = FastOutSlowInEasing),
      )
    }

    // Tick haptic whenever a different profile crosses the anchor line (a light tick per item,
    // like turning a dial). The settle confirmation lives in settleToNearest().
    LaunchedEffect(count) {
      var last = centeredProfile
      snapshotFlow { centeredProfile }
        .distinctUntilChanged()
        .collect { index ->
          if (index != last) {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            last = index
          }
        }
    }

    // Keep the wheel on the active profile when it changes from elsewhere (e.g. Intent API).
    LaunchedEffect(activeProfileId, count) {
      if (activeProfileId == null || interacting) return@LaunchedEffect
      val targetIndex = profiles.indexOfFirst { it.id == activeProfileId }
      if (targetIndex < 0 || targetIndex == centeredProfile) return@LaunchedEffect
      val now = position.roundToInt()
      val targetVirtual = nearestVirtual(targetIndex, now, count, window)
      if (targetVirtual != now) {
        val steps = targetVirtual - now
        state.animateScrollBy(steps * itemWidthPx)
      }
    }

    // Commits the profile on the anchor after an interaction settles.
    suspend fun commitSettled() {
      val idx = wrapIndex(position.roundToInt(), count)
      val profile = profiles.getOrNull(idx) ?: return
      if (idx != lastCommitted && profile.id != activeProfileId) {
        lastCommitted = idx
        onItemSelected(idx, profile)
      }
    }

    // Snap the wheel so the nearest profile sits on the anchor, then fade neighbours out.
    suspend fun settleToNearest() {
      val target = position.roundToInt()
      val diff = target - position
      if (abs(diff) > 0.001f) state.animateScrollBy(diff * itemWidthPx)
      interacting = false
      val settled = wrapIndex(position.roundToInt(), count)
      if (settled != lastCommitted && profiles.getOrNull(settled)?.id != activeProfileId) {
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
      }
      commitSettled()
    }

    // Recentre the virtual window while idle and close to an edge (invisible: same profile on
    // the anchor).
    LaunchedEffect(state, count, window) {
      if (count == 1) return@LaunchedEffect
      snapshotFlow { interacting to position.roundToInt() }
        .distinctUntilChanged()
        .filter { (isInteracting, idx) ->
          !isInteracting && (idx < count * 2 || idx > window - count * 2)
        }
        .collect { (_, idx) ->
          val recentred = centerBase + wrapIndex(idx, count)
          state.scrollToItem(recentred)
        }
    }

    // Drag / tap layer: horizontal drags scroll the list (LazyRow's own scroll is disabled so
    // this is the single input path); a tap on a side profile animates it to the anchor.
    Box(
      modifier =
        Modifier.fillMaxWidth().height(44.dp).pointerInput(count, window) {
          detectHorizontalDragGestures(
            onDragStart = { interacting = true },
            onHorizontalDrag = { change, dragAmount ->
              change.consume()
              scope.launch {
                scrollMutex.lock()
                try {
                  state.scrollBy(-dragAmount)
                } finally {
                  scrollMutex.unlock()
                }
              }
            },
            onDragEnd = { scope.launch { settleToNearest() } },
            onDragCancel = { scope.launch { settleToNearest() } },
          )
        }
    ) {
      // Center anchor: small dot under the locked label.
      Box(
        modifier =
          Modifier.align(Alignment.BottomStart)
            .padding(start = (anchorOffset - 2.dp).coerceAtLeast(0.dp), bottom = 2.dp)
            .size(4.dp)
            .clip(CircleShape)
            .graphicsLayer { alpha = 0.7f }
            .then(Modifier.background(color))
      )

      Box(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
          state = state,
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          flingBehavior =
            rememberSnapFlingBehavior(lazyListState = state, snapPosition = SnapPosition.Center),
          contentPadding = PaddingValues(start = startPadding, end = endPadding),
          userScrollEnabled = false,
        ) {
          items(count = window, key = { it }) { virtualIndex ->
            val profileIndex = wrapIndex(virtualIndex, count)
            val profile = profiles[profileIndex]
            val delta: Float = position - virtualIndex
            // Only a narrow rolling window around the anchor is drawn: the next copy of the list
            // (virtual index +/- count) must never show, so the wheel reads as a single loop.
            // Beyond WINDOW_ITEMS the item fades to zero.
            val distance = abs(delta)
            val withinWindow = (1f - ((distance - (WINDOW_ITEMS - 1f)) / 1f)).coerceIn(0f, 1f)
            val fraction = distance.coerceAtMost(1f)
            val focus = 1f - fraction
            val centered = distance < 0.5f
            val rotY: Float = delta.coerceIn(-1f, 1f) * -22f
            val sideAlpha =
              (0.35f + 0.65f * focus) * neighborsVisibility(neighboursVisible.value) * withinWindow
            Box(
              modifier =
                Modifier.width(itemWidth)
                  .padding(vertical = 4.dp)
                  .then(
                    if (centered) {
                      Modifier
                    } else {
                      Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                      ) {
                        val now = position.roundToInt()
                        val diff = virtualIndex - now
                        if (abs(diff) > 0.001f) {
                          interacting = true
                          scope.launch { settleToNearest() }
                        }
                      }
                    }
                  )
                  .graphicsLayer {
                    val scale = 0.78f + 0.22f * focus
                    scaleX = scale
                    scaleY = scale
                    alpha = if (centered) withinWindow else sideAlpha
                    rotationY = rotY
                    cameraDistance = 8f * this.density
                  },
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = profile.name,
                color = color,
                fontWeight = if (centered) FontWeight.SemiBold else FontWeight.Normal,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp),
              )
            }
          }
        }
      }
    }
  }
}

private fun neighborsVisibility(v: Float): Float = v.coerceIn(0f, 1f)

/** How many items on each side of the anchor are visible while rolling (rest fade over 1 item). */
private const val WINDOW_ITEMS = 2f

/**
 * Virtual index within [0, window) nearest to [current] whose wrapped profile index is
 * [profileIndex].
 */
private fun nearestVirtual(profileIndex: Int, current: Int, count: Int, window: Int): Int {
  val currentWrapped = wrapIndex(current, count)
  val forward = wrapIndex(profileIndex - currentWrapped, count)
  val backward = if (forward == 0) 0 else forward - count
  val candidate = current + if (abs(backward) < abs(forward)) backward else forward
  return candidate.coerceIn(0, window - 1)
}
