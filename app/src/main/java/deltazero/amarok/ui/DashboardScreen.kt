package deltazero.amarok.ui

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import deltazero.amarok.R
import deltazero.amarok.core.Hider
import deltazero.amarok.ui.theme.AmarokPurpleLight
import deltazero.amarok.ui.theme.AmarokTheme
import deltazero.amarok.ui.theme.AmarokYellow
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields

/** A single item shown in a stat card's preview row. */
sealed interface PreviewItem {
  data class App(val packageName: String, val label: String) : PreviewItem

  /** A hidden folder, shown by its [name] (basename). */
  data class Folder(val name: String) : PreviewItem
}

/** Everything the dashboard renders. Defaults make it usable as a loading/preview placeholder. */
data class DashboardUiState(
  val state: Hider.State = Hider.State.VISIBLE,
  val appCount: Int = 0,
  val folderCount: Int = 0,
  val hiddenAppCount: Int = 0,
  val hiddenFolderCount: Int = 0,
  val appHiderName: String = "",
  val fileHiderName: String = "",
  val appHiderEnabled: Boolean = true,
  val fileHiderEnabled: Boolean = true,
  val appHiderError: Boolean = false,
  val fileHiderError: Boolean = false,
  val appPreviews: List<PreviewItem> = emptyList(),
  val folderPreviews: List<PreviewItem> = emptyList(),
  val lastActionLabel: String = "",
  val revealRateLabel: String = "",
  val revealDays: Set<LocalDate> = emptySet(),
  val today: LocalDate = LocalDate.now(),
)

internal enum class DashboardStatus {
  HIDDEN,
  PARTIALLY_HIDDEN,
  VISIBLE,
}

internal fun dashboardStatus(hiddenItemCount: Int, itemCount: Int): DashboardStatus =
  when {
    itemCount > 0 && hiddenItemCount >= itemCount -> DashboardStatus.HIDDEN
    hiddenItemCount > 0 -> DashboardStatus.PARTIALLY_HIDDEN
    else -> DashboardStatus.VISIBLE
  }

@Composable
fun DashboardScreen(viewModel: MainViewModel = hiltViewModel()) {
  val uiState by viewModel.uiState.collectAsState()
  DashboardScreen(uiState = uiState)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(uiState: DashboardUiState) {
  val itemCount = uiState.appCount + uiState.folderCount
  val hiddenItemCount = uiState.hiddenAppCount + uiState.hiddenFolderCount
  val status = dashboardStatus(hiddenItemCount, itemCount)

  val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
  Scaffold(
    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    topBar = {
      MediumTopAppBar(
        title = { Text(stringResource(R.string.dashboard)) },
        scrollBehavior = scrollBehavior,
      )
    },
  ) { padding ->
    Column(
      modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
    ) {
      val pad = Modifier.padding(horizontal = 16.dp)

      HeroStatusCard(
        status = status,
        hiddenItemCount = hiddenItemCount,
        itemCount = itemCount,
        lastActionLabel = uiState.lastActionLabel,
        modifier = pad.fillMaxWidth(),
      )

      Spacer(Modifier.height(12.dp))

      Row(
        modifier = pad.fillMaxWidth().height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        StatCard(
          icon = Icons.Default.Apps,
          title = stringResource(R.string.apps),
          mode = uiState.appHiderName,
          enabled = uiState.appHiderEnabled,
          hasError = uiState.appHiderError,
          count = uiState.appCount,
          unit = pluralStringResource(R.plurals.dashboard_apps_unit, uiState.appCount),
          previews = uiState.appPreviews,
          modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        StatCard(
          icon = Icons.Outlined.Folder,
          title = stringResource(R.string.files),
          mode = uiState.fileHiderName,
          enabled = uiState.fileHiderEnabled,
          hasError = uiState.fileHiderError,
          count = uiState.folderCount,
          unit = pluralStringResource(R.plurals.dashboard_folders, uiState.folderCount),
          previews = uiState.folderPreviews,
          modifier = Modifier.weight(1f).fillMaxHeight(),
        )
      }

      Spacer(Modifier.height(12.dp))

      RevealActivityCard(data = uiState, modifier = pad.fillMaxWidth())

      // Bottom space so the scrolling content clears the floating bar.
      Spacer(Modifier.height(128.dp))
    }
  }
}

@Composable
private fun HeroStatusCard(
  status: DashboardStatus,
  hiddenItemCount: Int,
  itemCount: Int,
  lastActionLabel: String,
  modifier: Modifier = Modifier,
) {
  val scheme = MaterialTheme.colorScheme
  val containerColor by
    animateColorAsState(
      targetValue =
        when (status) {
          DashboardStatus.HIDDEN -> scheme.primaryContainer
          DashboardStatus.PARTIALLY_HIDDEN -> scheme.secondaryContainer
          DashboardStatus.VISIBLE -> scheme.surfaceContainerHigh
        },
      animationSpec = tween(260),
      label = "hero-bg",
    )
  val contentColor by
    animateColorAsState(
      targetValue =
        when (status) {
          DashboardStatus.HIDDEN -> scheme.onPrimaryContainer
          DashboardStatus.PARTIALLY_HIDDEN -> scheme.onSecondaryContainer
          DashboardStatus.VISIBLE -> scheme.onSurface
        },
      animationSpec = tween(260),
      label = "hero-fg",
    )
  val wolfAlpha by
    animateFloatAsState(
      targetValue = if (status == DashboardStatus.HIDDEN) 0.82f else 1f,
      animationSpec = tween(260),
      label = "wolf-alpha",
    )
  val progress by
    animateFloatAsState(
      targetValue = if (itemCount > 0) hiddenItemCount.toFloat() / itemCount else 0f,
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "hero-progress",
    )

  Card(
    modifier = modifier,
    shape = RoundedCornerShape(20.dp),
    colors =
      CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor),
  ) {
    Box(modifier = Modifier.fillMaxWidth().clipToBounds()) {
      Image(
        painter = painterResource(R.drawable.img_status_visible),
        contentDescription = null,
        modifier =
          Modifier.align(Alignment.BottomEnd)
            .requiredSize(132.dp)
            .offset(y = 38.dp)
            .alpha(wolfAlpha),
      )

      Column(modifier = Modifier.padding(start = 20.dp, top = 22.dp, end = 144.dp, bottom = 22.dp)) {
        Text(
          text = stringResource(status.labelRes),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            Icons.Default.Schedule,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = contentColor.copy(alpha = 0.72f),
          )
          Spacer(Modifier.width(6.dp))
          val countText =
            if (status == DashboardStatus.PARTIALLY_HIDDEN) {
              stringResource(R.string.dashboard_partial_count, hiddenItemCount, itemCount)
            } else {
              pluralStringResource(R.plurals.dashboard_item_count, itemCount, itemCount)
            }
          Text(
            text = if (lastActionLabel.isBlank()) countText else "$countText · $lastActionLabel",
            style = MaterialTheme.typography.bodySmall,
            color = contentColor.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Column(Modifier.padding(top = 12.dp).width(112.dp).height(4.dp)) {
          AnimatedVisibility(
            visible = status == DashboardStatus.PARTIALLY_HIDDEN,
            enter = fadeIn(),
            exit = fadeOut(),
          ) {
            LinearProgressIndicator(
              progress = { progress },
              modifier = Modifier.fillMaxSize().clip(CircleShape),
              color = scheme.primary,
              trackColor = contentColor.copy(alpha = 0.14f),
              gapSize = 0.dp,
              drawStopIndicator = {},
            )
          }
        }
      }
    }
  }
}

private val DashboardStatus.labelRes: Int
  get() =
    when (this) {
      DashboardStatus.HIDDEN -> R.string.hidden_status
      DashboardStatus.PARTIALLY_HIDDEN -> R.string.partial_hidden_status
      DashboardStatus.VISIBLE -> R.string.visible_status
    }

@Composable
private fun StatCard(
  icon: ImageVector,
  title: String,
  mode: String,
  enabled: Boolean,
  hasError: Boolean,
  count: Int,
  unit: String,
  previews: List<PreviewItem>,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier,
    colors =
      CardDefaults.cardColors(
        // An activation error tints the whole card red; otherwise it uses the neutral surface.
        containerColor =
          if (hasError) MaterialTheme.colorScheme.errorContainer
          else MaterialTheme.colorScheme.surfaceContainer,
        contentColor =
          if (hasError) MaterialTheme.colorScheme.onErrorContainer
          else MaterialTheme.colorScheme.onSurface,
      ),
  ) {
    // When the corresponding hider is disabled (mode NONE) the card has nothing to act on, so mute
    // it to signal that hiding won't happen for this category. An error takes precedence over the
    // muted look so the red stays at full strength.
    Column(
      modifier =
        Modifier.fillMaxHeight().padding(16.dp).alpha(if (enabled || hasError) 1f else 0.38f)
    ) {
      CardHeader(icon = icon, title = title) { if (hasError) ErrorChip() else ModeChip(mode) }

      Spacer(Modifier.height(12.dp))

      Row(modifier = Modifier.padding(start = 6.dp), verticalAlignment = Alignment.Bottom) {
        Text(
          text = count.toString(),
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.width(6.dp))
        Text(
          text = unit,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(bottom = 4.dp),
        )
      }

      // Push the preview row to the bottom so both cards align regardless of height.
      Spacer(Modifier.weight(1f).height(12.dp))

      // Show as many previews as fit; the rest collapse into a "+N" chip (width-measured).
      AdaptiveChipRow(
        totalCount = count,
        keepFirstChip = previews.firstOrNull() is PreviewItem.Folder,
        spacing = 6.dp,
        overflow = { remaining -> OverflowChip(remaining) },
        modifier = Modifier.fillMaxWidth(),
        chips =
          previews.mapIndexed { index, item ->
            {
              when (item) {
                is PreviewItem.App -> AvatarChip(item, index)
                is PreviewItem.Folder -> FolderChip(item.name)
              }
            }
          },
      )
    }
  }
}

@Composable
private fun ModeChip(text: String) {
  Surface(
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surface,
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
  ) {
    Text(
      text = text.uppercase(),
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun ErrorChip() {
  Surface(
    shape = CircleShape,
    color = MaterialTheme.colorScheme.error,
    contentColor = MaterialTheme.colorScheme.onError,
  ) {
    Text(
      text = stringResource(R.string.dashboard_error).uppercase(),
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

private val avatarColors = listOf(AmarokYellow, Color(0xFF89C4F4), AmarokPurpleLight)

@Composable
private fun AvatarChip(app: PreviewItem.App, index: Int) {
  val shape = RoundedCornerShape(8.dp)
  PackageAppIcon(app.packageName, modifier = Modifier.size(28.dp).clip(shape)) {
    Surface(
      shape = shape,
      color = avatarColors[index % avatarColors.size].copy(alpha = 0.7f),
      modifier = Modifier.size(28.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(
          text = app.label.take(1).uppercase(),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = Color(0xFF333333),
        )
      }
    }
  }
}

@Composable
private fun FolderChip(label: String) {
  Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun AdaptiveChipRow(
  totalCount: Int,
  keepFirstChip: Boolean,
  spacing: Dp,
  overflow: @Composable (Int) -> Unit,
  modifier: Modifier = Modifier,
  chips: List<@Composable () -> Unit>,
) {
  val visibleCapacity = minOf(totalCount.coerceAtLeast(0), chips.size)
  val overflowCounts = (visibleCapacity downTo 0).map { totalCount - it }.filter { it > 0 }

  Layout(
    modifier = modifier,
    content = {
      repeat(visibleCapacity) { index -> chips[index]() }
      overflowCounts.forEach { remaining -> overflow(remaining) }
    },
  ) { measurables, constraints ->
    val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
    val spacingPx = spacing.roundToPx()
    val overflowPlaceables =
      overflowCounts.zip(measurables.drop(visibleCapacity)) { remaining, measurable ->
        remaining to measurable.measure(childConstraints)
      }.toMap()
    // Reserve room for +N unless that leaves too little space for a readable folder name.
    val firstOverflow = overflowPlaceables[totalCount - 1]
    val firstConstraints =
      if (keepFirstChip && firstOverflow != null) {
        val available = constraints.maxWidth - spacingPx - firstOverflow.width
        if (available >= 56.dp.roundToPx()) childConstraints.copy(maxWidth = available)
        else childConstraints
      } else childConstraints
    val chipPlaceables =
      List(visibleCapacity) { index ->
        measurables[index].measure(if (index == 0) firstConstraints else childConstraints)
      }

    var visibleCount = visibleCapacity
    var overflowPlaceable: Placeable? = null
    var rowWidth = 0
    var rowHeight = 0

    while (visibleCount >= 0) {
      val remaining = totalCount - visibleCount
      val candidateOverflow =
        overflowPlaceables[remaining]?.takeUnless {
          keepFirstChip &&
            visibleCount == 1 &&
            chipPlaceables.first().width + spacingPx + it.width > constraints.maxWidth
        }
      val itemCount = visibleCount + if (candidateOverflow != null) 1 else 0
      val contentSpacing = spacingPx * (itemCount - 1).coerceAtLeast(0)
      val contentWidth =
        chipPlaceables.take(visibleCount).sumOf { it.width } +
          (candidateOverflow?.width ?: 0) +
          contentSpacing

      if (contentWidth <= constraints.maxWidth || visibleCount == 0) {
        overflowPlaceable = candidateOverflow
        rowWidth = contentWidth
        rowHeight =
          (chipPlaceables.take(visibleCount) + listOfNotNull(candidateOverflow)).maxOfOrNull {
            it.height
          } ?: 0
        break
      }

      visibleCount--
    }

    layout(
      width = rowWidth.coerceIn(constraints.minWidth, constraints.maxWidth),
      height = rowHeight.coerceIn(constraints.minHeight, constraints.maxHeight),
    ) {
      var x = 0
      repeat(visibleCount) { index ->
        val placeable = chipPlaceables[index]
        placeable.placeRelative(x, (rowHeight - placeable.height) / 2)
        x += placeable.width + spacingPx
      }
      overflowPlaceable?.let { placeable ->
        placeable.placeRelative(x, (rowHeight - placeable.height) / 2)
      }
    }
  }
}

@Composable
private fun OverflowChip(count: Int) {
  val color = MaterialTheme.colorScheme.outline
  Box(
    modifier = Modifier.dashedBorder(color).padding(horizontal = 10.dp, vertical = 4.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = "+$count",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      softWrap = false,
    )
  }
}

@Composable
private fun RevealActivityCard(data: DashboardUiState, modifier: Modifier = Modifier) {
  Card(
    modifier = modifier,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
  ) {
    Column(modifier = Modifier.padding(16.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(
          text = stringResource(R.string.dashboard_history),
          style = MaterialTheme.typography.titleSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = data.revealRateLabel,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          softWrap = false,
        )
      }
      Spacer(Modifier.height(12.dp))
      RevealHeatmap(revealDays = data.revealDays, today = data.today)
    }
  }
}

// Header stays on one line: the title keeps its width and the trailing content is pushed to the
// end, where it may ellipsize ("OBFUS…") when space runs out.
@Composable
private fun CardHeader(
  icon: ImageVector,
  title: String,
  trailing: (@Composable () -> Unit)? = null,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(8.dp))
    Text(text = title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
    if (trailing != null) {
      Spacer(Modifier.width(8.dp))
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { trailing() }
    }
  }
}

private const val heatmapMaxWeeks = 53
private val heatmapCellSize = 10.dp
private val heatmapGap = 3.dp
private val heatmapCellShape = RoundedCornerShape(2.dp)

@Composable
private fun RevealHeatmap(revealDays: Set<LocalDate>, today: LocalDate) {
  val locale = LocalConfiguration.current.locales[0]
  val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek
  val scheme = MaterialTheme.colorScheme

  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val weekCount =
      ((maxWidth + heatmapGap) / (heatmapCellSize + heatmapGap))
        .toInt()
        .coerceIn(1, heatmapMaxWeeks)
    val weeks =
      remember(today, firstDayOfWeek, weekCount) {
        val firstWeekStart =
          today.with(TemporalAdjusters.previousOrSame(firstDayOfWeek)).minusWeeks(weekCount - 1L)
        List(weekCount) { w ->
          val weekStart = firstWeekStart.plusWeeks(w.toLong())
          List(7) { d -> weekStart.plusDays(d.toLong()) }
        }
      }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      weeks.forEach { week ->
        Column(Modifier.width(heatmapCellSize)) {
          Column(verticalArrangement = Arrangement.spacedBy(heatmapGap)) {
            week.forEach { date ->
              val color =
                when {
                  date.isAfter(today) -> Color.Transparent
                  date in revealDays -> scheme.primary
                  else -> scheme.onSurface.copy(alpha = 0.07f)
                }
              Box(
                Modifier.size(heatmapCellSize).clip(heatmapCellShape).drawBehind { drawRect(color) }
              )
            }
          }
          Spacer(Modifier.height(4.dp))
          val monthStart = week.firstOrNull { it.dayOfMonth == 1 }
          if (monthStart != null) {
            Text(
              text = monthStart.month.getDisplayName(TextStyle.SHORT, locale),
              style = MaterialTheme.typography.labelSmall,
              color = scheme.onSurfaceVariant,
              softWrap = false,
              modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
            )
          }
        }
      }
    }
  }
}

/** Draws a dashed pill-shaped border around the content. */
private fun Modifier.dashedBorder(color: Color): Modifier =
  this.drawBehind {
    drawRoundRect(
      color = color,
      cornerRadius = CornerRadius(size.height / 2f),
      style =
        Stroke(
          width = 1.5.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f),
        ),
    )
  }

private fun sampleUiState(state: Hider.State) =
  DashboardUiState(
    state = state,
    appCount = 14,
    folderCount = 3,
    hiddenAppCount = if (state == Hider.State.HIDDEN) 14 else 0,
    hiddenFolderCount = if (state == Hider.State.HIDDEN) 3 else 0,
    appHiderName = "Root",
    fileHiderName = "Obfuscate",
    appPreviews =
      listOf(
        PreviewItem.App(packageName = "com.yelp.android", label = "Yelp"),
        PreviewItem.App(packageName = "com.wire", label = "Wire"),
        PreviewItem.App(packageName = "org.telegram.messenger", label = "Telegram"),
      ),
    folderPreviews = listOf(PreviewItem.Folder("Vacation photos and videos")),
    lastActionLabel = "3 min ago",
    revealRateLabel = "Revealed ~1 day/week",
    revealDays =
      listOf(3L, 9, 17, 26, 40, 52, 71, 98, 120, 133)
        .map { LocalDate.of(2026, 6, 18).minusDays(it) }
        .toSet(),
    today = LocalDate.of(2026, 6, 18),
  )

@Preview(showBackground = true, heightDp = 900)
@Preview(showBackground = true, heightDp = 900, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DashboardScreenHiddenPreview() {
  AmarokTheme(dynamicColor = false) { DashboardScreen(uiState = sampleUiState(Hider.State.HIDDEN)) }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun DashboardScreenVisiblePreview() {
  AmarokTheme(dynamicColor = false) {
    DashboardScreen(uiState = sampleUiState(Hider.State.VISIBLE))
  }
}
