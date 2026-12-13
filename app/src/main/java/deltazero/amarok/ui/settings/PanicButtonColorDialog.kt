package deltazero.amarok.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import deltazero.amarok.R
import deltazero.amarok.core.DEFAULT_PANIC_BUTTON_COLOR
import kotlin.math.roundToInt

private val presets =
  listOf(
    Color(DEFAULT_PANIC_BUTTON_COLOR) to R.string.panic_color_default,
    Color(0xFFEF6C65) to R.string.panic_color_coral,
    Color(0xFFF5B73B) to R.string.panic_color_amber,
    Color(0xFF41B99A) to R.string.panic_color_mint,
    Color(0xFF5989E8) to R.string.panic_color_blue,
    Color(0xFF9872DB) to R.string.panic_color_violet,
  )

private val spectrum = (0..6).map { Color.hsv(it * 60f, 1f, 1f) }

private fun hsv(color: Int) = FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }

@Composable
internal fun PanicButtonColorDialog(
  initialColor: Int,
  onConfirm: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val initial = remember(initialColor) { hsv(initialColor) }
  var hue by rememberSaveable { mutableFloatStateOf(initial[0]) }
  var saturation by rememberSaveable { mutableFloatStateOf(initial[1]) }
  var brightness by rememberSaveable { mutableFloatStateOf(initial[2]) }
  var opacity by rememberSaveable { mutableFloatStateOf(Color(initialColor).alpha) }
  val color = Color.hsv(hue, saturation, brightness)
  val previewColor = color.copy(alpha = opacity)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.panic_button_color)) },
    text = {
      Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PawPreview(previewColor)
        ColorPresets(color) { preset ->
          val (h, s, v) = hsv(preset.toArgb())
          hue = h
          saturation = s
          brightness = v
        }
        ColorSlider(
          stringResource(R.string.panic_color_hue),
          hue / 360f,
          spectrum,
          "${hue.roundToInt()}°",
        ) {
          hue = it * 360f
        }
        ColorSlider(
          stringResource(R.string.panic_color_saturation),
          saturation,
          listOf(Color.hsv(hue, 0f, brightness), Color.hsv(hue, 1f, brightness)),
        ) {
          saturation = it
        }
        ColorSlider(
          stringResource(R.string.panic_color_brightness),
          brightness,
          listOf(Color.Black, Color.hsv(hue, saturation, 1f)),
        ) {
          brightness = it
        }
        ColorSlider(
          stringResource(R.string.panic_color_opacity),
          opacity,
          listOf(color.copy(alpha = 0f), color),
        ) {
          opacity = it
        }
      }
    },
    confirmButton = {
      TextButton(onClick = { onConfirm(previewColor.toArgb()) }) {
        Text(stringResource(R.string.ok))
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}

@Composable
private fun ColorPresets(selected: Color, onSelect: (Color) -> Unit) {
  Row(Modifier.fillMaxWidth()) {
    presets.forEach { (preset, label) ->
      val name = stringResource(label)
      IconButton(
        modifier = Modifier.weight(1f).semantics { contentDescription = name },
        onClick = { onSelect(preset) },
      ) {
        Box(
          Modifier.size(32.dp).background(preset, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          if (selected == preset) {
            Icon(
              Icons.Rounded.Check,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
              tint = if (preset.luminance() > 0.4f) Color.Black else Color.White,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PawPreview(color: Color) {
  Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)) {
    for (background in listOf(Color(0xFFFAF9FC), Color(0xFF242329))) {
      Box(
        Modifier.weight(1f).height(72.dp).background(background),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          painterResource(R.drawable.ic_paw),
          contentDescription = null,
          modifier = Modifier.size(40.dp).alpha(0.8f),
          tint = color,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorSlider(
  label: String,
  value: Float,
  colors: List<Color>,
  display: String = "${(value * 100).roundToInt()}%",
  onChange: (Float) -> Unit,
) {
  Column {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, style = MaterialTheme.typography.labelLarge)
      Text(
        display,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
    }
    Slider(
      value = value,
      onValueChange = onChange,
      modifier = Modifier.semantics { contentDescription = label },
      thumb = {
        Box(Modifier.size(24.dp).shadow(2.dp, CircleShape).border(3.dp, Color.White, CircleShape))
      },
      track = {
        val direction = LocalLayoutDirection.current
        val gradient =
          remember(colors, direction) {
            Brush.horizontalGradient(
              if (direction == LayoutDirection.Rtl) colors.reversed() else colors
            )
          }
        Box(
          Modifier.fillMaxWidth()
            .height(16.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .background(gradient)
        )
      },
    )
  }
}
