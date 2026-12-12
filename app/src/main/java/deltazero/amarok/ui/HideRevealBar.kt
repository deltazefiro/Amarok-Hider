package deltazero.amarok.ui

import android.content.res.Configuration
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import deltazero.amarok.R
import deltazero.amarok.core.Hider
import deltazero.amarok.ui.theme.AmarokTheme
import kotlinx.coroutines.delay

private const val PROCESSING_SHOW_DELAY_MS = 200L
private const val PROCESSING_MIN_SHOW_MS = 400L

private val ButtonSize = 44.dp
private val ButtonSpacing = 4.dp

internal val HideRevealBarClearance = 128.dp

@Composable
private fun rememberProcessingIndicator(isProcessing: Boolean): Boolean {
  var shownAt by remember { mutableStateOf<Long?>(null) }
  LaunchedEffect(isProcessing) {
    val start = shownAt
    if (isProcessing && start == null) {
      delay(PROCESSING_SHOW_DELAY_MS)
      shownAt = SystemClock.uptimeMillis()
    } else if (!isProcessing && start != null) {
      delay(PROCESSING_MIN_SHOW_MS - (SystemClock.uptimeMillis() - start))
      shownAt = null
    }
  }
  return shownAt != null
}

@Composable
internal fun HideRevealBar(
  counts: VisibilityCounts,
  scope: AmarokRoute,
  isProcessing: Boolean,
  enabled: Boolean,
  onAction: (Hider.Action) -> Unit,
  modifier: Modifier = Modifier,
) {
  val showProcessing = rememberProcessingIndicator(isProcessing)

  // Apps and folders may commit separately. Hold the highlight until both settle.
  var settled by remember(scope) { mutableStateOf(counts) }
  if (!isProcessing) SideEffect { settled = counts }

  HideRevealPill(
    counts = if (isProcessing) settled else counts,
    showProcessing = showProcessing,
    enabled = enabled && !isProcessing && !showProcessing,
    onAction = onAction,
    modifier = modifier,
  )
}

@Composable
private fun HideRevealPill(
  counts: VisibilityCounts,
  showProcessing: Boolean,
  enabled: Boolean,
  onAction: (Hider.Action) -> Unit,
  modifier: Modifier = Modifier,
) {
  val scheme = MaterialTheme.colorScheme
  Surface(
    modifier = modifier,
    shape = CircleShape,
    color = scheme.surfaceContainerHigh,
    shadowElevation = 3.dp,
  ) {
    AnimatedContent(
      targetState = showProcessing,
      transitionSpec = {
        (fadeIn(tween(180, delayMillis = 60)) togetherWith fadeOut(tween(120))).using(
          SizeTransform(
            clip = false,
            sizeAnimationSpec = { _, _ ->
              spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
            },
          )
        )
      },
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(6.dp),
      label = "hide-reveal-toolbar",
    ) { processing ->
      if (processing) {
        Box(modifier = Modifier.size(ButtonSize), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
            color = scheme.primary,
          )
        }
      } else {
        HideRevealActions(counts, enabled, onAction)
      }
    }
  }
}

@Composable
private fun HideRevealActions(
  counts: VisibilityCounts,
  enabled: Boolean,
  onAction: (Hider.Action) -> Unit,
) {
  val prominent =
    when {
      counts.canHide -> Hider.Action.HIDE
      counts.canReveal -> Hider.Action.UNHIDE
      else -> null
    }
  val targetOffset = if (prominent == Hider.Action.UNHIDE) ButtonSize + ButtonSpacing else 0.dp
  val offset = remember { Animatable(targetOffset, Dp.VectorConverter) }
  LaunchedEffect(prominent) {
    if (prominent != null) {
      offset.animateTo(
        targetOffset,
        spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
      )
    }
  }
  val emphasis by
    animateFloatAsState(
      targetValue = if (prominent != null) 1f else 0f,
      animationSpec = tween(180),
      label = "indicator-emphasis",
    )

  Box(modifier = Modifier.width(ButtonSize)) {
    Box(
      modifier =
        Modifier.size(ButtonSize)
          .graphicsLayer {
            translationY = offset.value.toPx()
            alpha = emphasis
            scaleX = 0.75f + 0.25f * emphasis
            scaleY = scaleX
          }
          .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      ToolbarIconAction(
        icon = Icons.Outlined.VisibilityOff,
        labelRes = R.string.hide_all,
        available = counts.canHide,
        enabled = enabled,
        prominent = prominent == Hider.Action.HIDE,
        onClick = { onAction(Hider.Action.HIDE) },
      )
      Spacer(Modifier.height(ButtonSpacing))
      ToolbarIconAction(
        icon = Icons.Outlined.Visibility,
        labelRes = R.string.reveal_all,
        available = counts.canReveal,
        enabled = enabled,
        prominent = prominent == Hider.Action.UNHIDE,
        onClick = { onAction(Hider.Action.UNHIDE) },
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolbarIconAction(
  icon: ImageVector,
  @StringRes labelRes: Int,
  available: Boolean,
  enabled: Boolean,
  prominent: Boolean,
  onClick: () -> Unit,
) {
  val scheme = MaterialTheme.colorScheme
  val label = stringResource(labelRes)
  val contentColor by
    animateColorAsState(
      targetValue =
        when {
          !available -> scheme.onSurface.copy(alpha = 0.32f)
          prominent -> scheme.onPrimaryContainer
          else -> scheme.onSurfaceVariant
        },
      animationSpec = tween(220),
      label = "toolbar-icon-content",
    )

  TooltipBox(
    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Start),
    tooltip = { PlainTooltip { Text(label) } },
    state = rememberTooltipState(),
  ) {
    IconButton(
      onClick = onClick,
      enabled = enabled && available,
      modifier = Modifier.size(ButtonSize),
      colors =
        IconButtonDefaults.iconButtonColors(
          containerColor = Color.Transparent,
          contentColor = contentColor,
          disabledContainerColor = Color.Transparent,
          disabledContentColor = contentColor,
        ),
    ) {
      Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
    }
  }
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HideRevealBarStatesPreview() {
  AmarokTheme(dynamicColor = false) {
    Surface {
      Row(
        modifier = Modifier.padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        for (hidden in 0..2) {
          HideRevealPill(
            counts = VisibilityCounts(total = 2, hidden = hidden),
            showProcessing = false,
            enabled = true,
            onAction = {},
          )
        }
        HideRevealPill(
          counts = VisibilityCounts(),
          showProcessing = true,
          enabled = false,
          onAction = {},
        )
      }
    }
  }
}
