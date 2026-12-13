package deltazero.amarok.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import deltazero.amarok.R

@Composable
internal fun CalendarTitle(
  label: String,
  year: String,
  highlight: Boolean,
  onYearCenter: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val start = label.indexOf(year)
  var bounds by remember(label) { mutableStateOf<Rect?>(null) }
  val color = MaterialTheme.colorScheme.primaryContainer
  Text(
    label,
    modifier =
      if (!highlight) modifier
      else
        modifier
          .onGloballyPositioned { coordinates ->
            val center = bounds?.center?.x ?: (coordinates.size.width / 2f)
            onYearCenter(coordinates.positionInRoot().x + center)
          }
          .drawBehind {
            bounds?.inflate(3.dp.toPx())?.let {
              drawRoundRect(color, it.topLeft, it.size, CornerRadius(8.dp.toPx()))
            }
          },
    onTextLayout = { layout ->
      if (highlight && start >= 0) {
        bounds =
          if (start + year.length <= layout.getLineEnd(0, visibleEnd = true))
            layout.getPathForRange(start, start + year.length).getBounds()
          else null
      }
    },
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
}

@Composable
internal fun CalendarYearHint(
  yearCenter: Float,
  onDismiss: () -> Unit,
  onDontShowAgain: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val color = MaterialTheme.colorScheme.primaryContainer
  var left by remember { mutableFloatStateOf(0f) }
  Box(modifier.fillMaxSize()) {
    Box(
      Modifier.matchParentSize()
        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
        .clickable(interactionSource = null, indication = null, onClick = onDismiss)
    )
    Box(
      Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
        .padding(horizontal = 16.dp)
        .padding(top = 12.dp)
        .widthIn(max = 360.dp)
        .fillMaxWidth()
        .onGloballyPositioned { left = it.positionInRoot().x }
        .drawBehind {
          val margin = 24.dp.toPx().coerceAtMost(size.width / 2)
          val x = (yearCenter - left).coerceIn(margin, size.width - margin)
          val tip = Path().apply {
            moveTo(x - 12.dp.toPx(), 0f)
            lineTo(x, -12.dp.toPx())
            lineTo(x + 12.dp.toPx(), 0f)
            close()
          }
          drawPath(tip, color)
        }
    ) {
      Surface(shape = MaterialTheme.shapes.large, color = color) {
        Column(
          Modifier.fillMaxWidth().padding(start = 20.dp, top = 18.dp, end = 12.dp, bottom = 8.dp)
        ) {
          Text(
            stringResource(R.string.close_disguise_spotlight_tip),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(end = 8.dp),
          )
          FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.End,
          ) {
            TextButton(onClick = onDontShowAgain) {
              Text(stringResource(R.string.spotlight_do_not_show_again))
            }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) }
          }
        }
      }
    }
  }
}
