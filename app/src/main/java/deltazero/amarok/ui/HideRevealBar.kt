package deltazero.amarok.ui

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import deltazero.amarok.R
import deltazero.amarok.core.Hider
import deltazero.amarok.ui.theme.AmarokTheme
import kotlinx.coroutines.delay

private const val PROCESSING_SHOW_DELAY_MS = 200L

private val ButtonSize = 44.dp
private val ButtonSpacing = 4.dp

internal val HideRevealBarClearance = 128.dp

@Composable
internal fun rememberProcessingVisible(busy: Boolean, scopeKey: Any? = null): Boolean {
  var visible by remember(scopeKey) { mutableStateOf(busy) }
  LaunchedEffect(scopeKey, busy) {
    if (busy && !visible) delay(PROCESSING_SHOW_DELAY_MS)
    visible = busy
  }
  return busy && visible
}

@Composable
internal fun HideRevealBar(
  counts: VisibilityCounts,
  scope: Hider.Scope,
  isProcessing: Boolean,
  enabled: Boolean,
  onAction: (Hider.Action) -> Unit,
  modifier: Modifier = Modifier,
) {
  val processing =
    when {
      !isProcessing -> null
      !counts.canHide -> Hider.Action.HIDE
      !counts.canReveal -> Hider.Action.UNHIDE
      else -> null
    }
  val showSpinner = rememberProcessingVisible(processing != null, scope)
  Surface(
    modifier = modifier,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shadowElevation = 3.dp,
  ) {
    Box(Modifier.padding(6.dp)) {
      HideRevealActions(counts, scope, processing, showSpinner, enabled, onAction)
    }
  }
}

@Composable
private fun HideRevealActions(
  counts: VisibilityCounts,
  scope: Hider.Scope,
  processing: Hider.Action?,
  showSpinner: Boolean,
  enabled: Boolean,
  onAction: (Hider.Action) -> Unit,
) {
  val prominent =
    when {
      processing != null -> processing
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
        labelRes =
          when (scope) {
            Hider.Scope.ALL -> R.string.hide_all
            Hider.Scope.APPS -> R.string.hide_apps
            Hider.Scope.FILES -> R.string.hide_files
          },
        processing = showSpinner && processing == Hider.Action.HIDE,
        available = counts.canHide,
        enabled = enabled,
        prominent = prominent == Hider.Action.HIDE,
        onClick = { onAction(Hider.Action.HIDE) },
      )
      Spacer(Modifier.height(ButtonSpacing))
      ToolbarIconAction(
        icon = Icons.Outlined.Visibility,
        labelRes =
          when (scope) {
            Hider.Scope.ALL -> R.string.reveal_all
            Hider.Scope.APPS -> R.string.unhide_apps
            Hider.Scope.FILES -> R.string.unhide_files
          },
        processing = showSpinner && processing == Hider.Action.UNHIDE,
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
  processing: Boolean,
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
      if (processing) {
        CircularProgressIndicator(
          modifier = Modifier.size(20.dp).semantics { contentDescription = label },
          strokeWidth = 2.dp,
          color = scheme.onPrimaryContainer,
        )
      } else {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
      }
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
          HideRevealBar(VisibilityCounts(2, hidden), Hider.Scope.ALL, false, true, {})
        }
        HideRevealBar(VisibilityCounts(2, 2), Hider.Scope.ALL, true, true, {})
        HideRevealBar(VisibilityCounts(2, 0), Hider.Scope.ALL, true, true, {})
      }
    }
  }
}
