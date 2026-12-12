package deltazero.amarok.ui

import android.content.res.Configuration
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.dp
import deltazero.amarok.R
import deltazero.amarok.ui.theme.AmarokTheme
import kotlinx.coroutines.delay

private const val PROCESSING_SHOW_DELAY_MS = 200L
private const val PROCESSING_MIN_SHOW_MS = 400L

private val ButtonSize = 44.dp
private val ButtonSpacing = 4.dp

@Composable
fun HideRevealBar(
  canHide: Boolean,
  canReveal: Boolean,
  isProcessing: Boolean,
  onHide: () -> Unit,
  onReveal: () -> Unit,
  modifier: Modifier = Modifier,
  scopeKey: Any? = null,
) {
  val scheme = MaterialTheme.colorScheme

  // Delay showing the spinner so fast operations (like app hiding) transition cleanly without
  // flickering, and keep it visible briefly once shown so it doesn't flash for a single frame.
  var showProcessing by remember(scopeKey) { mutableStateOf(isProcessing) }
  var processingShownAt by
    remember(scopeKey) {
      mutableLongStateOf(if (isProcessing) SystemClock.uptimeMillis() else 0L)
    }
  LaunchedEffect(scopeKey, isProcessing) {
    if (isProcessing && !showProcessing) {
      delay(PROCESSING_SHOW_DELAY_MS)
      processingShownAt = SystemClock.uptimeMillis()
      showProcessing = true
    } else if (!isProcessing && showProcessing) {
      val remaining = PROCESSING_MIN_SHOW_MS - (SystemClock.uptimeMillis() - processingShownAt)
      if (remaining > 0) delay(remaining)
      showProcessing = false
    }
  }

  // Hold the last settled button state while processing so intermediate PROCESSING item states
  // don't flip button highlights during the debounce window.
  var displayCanHide by remember(scopeKey) { mutableStateOf(canHide) }
  var displayCanReveal by remember(scopeKey) { mutableStateOf(canReveal) }
  if (!isProcessing) {
    displayCanHide = canHide
    displayCanReveal = canReveal
  }

  Surface(
    modifier = modifier,
    shape = CircleShape,
    color = scheme.surfaceContainerHigh,
    shadowElevation = 3.dp,
  ) {
    AnimatedContent(
      targetState = showProcessing,
      transitionSpec = {
        (fadeIn(tween(180, delayMillis = 60)) togetherWith fadeOut(tween(120)))
          .using(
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
        val activeSlot =
          when {
            displayCanHide -> 0
            displayCanReveal -> 1
            else -> null
          }
        var lastSlot by remember { mutableIntStateOf(activeSlot ?: 0) }
        if (activeSlot != null) lastSlot = activeSlot

        val indicatorOffsetY by
          animateDpAsState(
            targetValue = if (lastSlot == 0) 0.dp else ButtonSize + ButtonSpacing,
            animationSpec =
              spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMediumLow,
              ),
            label = "indicator-offset",
          )
        val indicatorAlpha by
          animateFloatAsState(
            targetValue = if (activeSlot != null) 1f else 0f,
            animationSpec = tween(180),
            label = "indicator-alpha",
          )
        val indicatorScale by
          animateFloatAsState(
            targetValue = if (activeSlot != null) 1f else 0.75f,
            animationSpec = tween(180),
            label = "indicator-scale",
          )

        Box(modifier = Modifier.width(ButtonSize)) {
          Box(
            modifier =
              Modifier.offset(y = indicatorOffsetY)
                .size(ButtonSize)
                .graphicsLayer {
                  alpha = indicatorAlpha
                  scaleX = indicatorScale
                  scaleY = indicatorScale
                }
                .background(scheme.primaryContainer, CircleShape)
          )
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ToolbarIconAction(
              icon = Icons.Outlined.VisibilityOff,
              labelRes = R.string.hide_all,
              enabled = displayCanHide,
              prominent = activeSlot == 0,
              onClick = { if (!isProcessing) onHide() },
            )
            Spacer(Modifier.height(ButtonSpacing))
            ToolbarIconAction(
              icon = Icons.Outlined.Visibility,
              labelRes = R.string.reveal_all,
              enabled = displayCanReveal,
              prominent = activeSlot == 1,
              onClick = { if (!isProcessing) onReveal() },
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolbarIconAction(
  icon: ImageVector,
  @StringRes labelRes: Int,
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
          !enabled -> scheme.onSurface.copy(alpha = 0.32f)
          prominent -> scheme.onPrimaryContainer
          else -> scheme.onSurfaceVariant
        },
      animationSpec = tween(220),
      label = "toolbar-icon-content",
    )

  TooltipBox(
    positionProvider =
      TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Start),
    tooltip = { PlainTooltip { Text(label) } },
    state = rememberTooltipState(),
  ) {
    IconButton(
      onClick = onClick,
      enabled = enabled,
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
        HideRevealBar(
          canHide = true,
          canReveal = false,
          isProcessing = false,
          onHide = {},
          onReveal = {},
        )
        HideRevealBar(
          canHide = true,
          canReveal = true,
          isProcessing = false,
          onHide = {},
          onReveal = {},
        )
        HideRevealBar(
          canHide = false,
          canReveal = true,
          isProcessing = false,
          onHide = {},
          onReveal = {},
        )
        HideRevealBar(
          canHide = false,
          canReveal = false,
          isProcessing = true,
          onHide = {},
          onReveal = {},
        )
      }
    }
  }
}
