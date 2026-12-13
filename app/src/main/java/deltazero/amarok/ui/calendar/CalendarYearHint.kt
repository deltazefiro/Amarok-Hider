package deltazero.amarok.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

internal class YearAnchor {
  var titleLeft by mutableFloatStateOf(0f)
  var bounds by mutableStateOf(Rect.Zero)

  val centerInRoot: Float
    get() = titleLeft + bounds.center.x
}

@Composable
internal fun CalendarTitle(
  label: String,
  year: String,
  anchor: YearAnchor?,
  modifier: Modifier = Modifier,
) {
  val start = label.indexOf(year)
  if (anchor == null || start < 0) {
    Text(label, modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
    return
  }

  val color = MaterialTheme.colorScheme.primaryContainer
  Text(
    label,
    modifier =
      modifier
        .onGloballyPositioned { anchor.titleLeft = it.positionInRoot().x }
        .drawBehind {
          val rect = anchor.bounds.inflate(3.dp.toPx())
          drawRoundRect(color, rect.topLeft, rect.size, CornerRadius(8.dp.toPx()))
        },
    onTextLayout = { layout ->
      anchor.bounds = layout.getPathForRange(start, start + year.length).getBounds()
    },
    maxLines = 1,
    softWrap = false,
    // Keep the year visible whether the locale puts it before or after the month.
    overflow = if (start == 0) TextOverflow.Ellipsis else TextOverflow.StartEllipsis,
  )
}

@Composable
internal fun CalendarYearHint(
  anchor: YearAnchor,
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
    Surface(
      shape = MaterialTheme.shapes.large,
      color = color,
      modifier =
        Modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
          )
          .padding(horizontal = 16.dp)
          .padding(top = 12.dp)
          .widthIn(max = 360.dp)
          .fillMaxWidth()
          .onGloballyPositioned { left = it.positionInRoot().x }
          .drawBehind {
            val margin = 24.dp.toPx().coerceAtMost(size.width / 2)
            val x = (anchor.centerInRoot - left).coerceIn(margin, size.width - margin)
            val radius = 12.dp.toPx()
            val tip =
              Path().apply {
                moveTo(x - radius, 0f)
                lineTo(x, -radius)
                lineTo(x + radius, 0f)
                close()
              }
            drawPath(tip, color)
          },
    ) {
      Column(
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(start = 20.dp, top = 18.dp, end = 12.dp, bottom = 8.dp)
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
