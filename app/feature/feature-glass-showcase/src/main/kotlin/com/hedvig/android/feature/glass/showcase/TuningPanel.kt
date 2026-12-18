package com.hedvig.android.feature.glass.showcase

import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import com.hedvig.android.design.system.hedvig.HedvigText
import com.hedvig.android.design.system.hedvig.HedvigTheme
import kotlinx.coroutines.launch

/**
 * Sliders for every value the variants read. A scrim covers the rest of the screen; tapping it closes the panel.
 *
 * @param darkTheme the focus mode's theme, with a toggle for it; null on the canvas, which shows both.
 */
@Composable
internal fun TuningPanel(
  darkTheme: Boolean?,
  onDarkThemeChange: (Boolean) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tuning = LocalGlassTuning.current
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  Box(modifier.fillMaxSize()) {
    Box(
      Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = 0.2f))
        .clickable(onClick = onDismiss),
    )
    FrameTheme(darkTheme = false) {
      Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .fillMaxHeight(0.55f)
          .background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
          .verticalScroll(rememberScrollState())
          .windowInsetsPadding(WindowInsets.navigationBars)
          .padding(20.dp),
      ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          if (darkTheme != null) {
            ToolbarChip(if (darkTheme) "Dark" else "Light", selected = darkTheme) { onDarkThemeChange(!darkTheme) }
          }
          ToolbarChip(
            text = if (tuning.simulateLegacyApi) "API < 31: on" else "API < 31: off",
            selected = tuning.simulateLegacyApi,
          ) { tuning.simulateLegacyApi = !tuning.simulateLegacyApi }
          ToolbarChip(tuning.background.label) {
            tuning.background = ShowcaseBackground.entries[
              (tuning.background.ordinal + 1) % ShowcaseBackground.entries.size,
            ]
          }
          ToolbarChip("Reset") { tuning.reset() }
          ToolbarChip("Copy values") {
            scope.launch {
              clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Glass values", tuning.describe())))
            }
          }
        }
        Section("Shared")
        TuningSlider("Blur radius", tuning.blurRadius, 0f..60f, "dp") { tuning.blurRadius = it }
        TuningSlider("Tint alpha", tuning.tintAlpha, 0f..1f) { tuning.tintAlpha = it }
        TuningSlider("Edge height", tuning.edgeHeight, 40f..240f, "dp") { tuning.edgeHeight = it }
        TuningSlider("Wash alpha", tuning.washAlpha, 0f..1f) { tuning.washAlpha = it }
        TuningSlider("Wash alpha without blur", tuning.fallbackWashAlpha, 0f..1f) { tuning.fallbackWashAlpha = it }
        Section("4 · Haze blur preset")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          for (preset in HazePreset.entries) {
            ToolbarChip(preset.label, selected = preset == tuning.hazePreset) { tuning.hazePreset = preset }
          }
        }
        Section("5 · Haze blur + rim")
        TuningSlider("Noise", tuning.noise, 0f..0.3f) { tuning.noise = it }
        TuningSlider("Rim strength", tuning.rimStrength, 0f..2f) { tuning.rimStrength = it }
        Section("6 · Haze glass and 7 · backdrop lens")
        TuningSlider("Refraction strength (6)", tuning.refractionStrength, 0f..1f) { tuning.refractionStrength = it }
        TuningSlider("Depth: sharp to frosted (6)", tuning.glassDepth, 0f..1f) { tuning.glassDepth = it }
        TuningSlider("Displacement", tuning.refractionDisplacement, 0f..96f, "dp") {
          tuning.refractionDisplacement = it
        }
        TuningSlider("Refracting edge", tuning.refractionEdge, 1f..40f, "dp") { tuning.refractionEdge = it }
        TuningSlider("Chromatic aberration", tuning.chromaticAberration, 0f..0.3f) {
          tuning.chromaticAberration = it
        }
      }
    }
  }
}

@Composable
private fun Section(title: String) {
  HedvigText(title, style = HedvigTheme.typography.bodySmall, modifier = Modifier.padding(top = 16.dp))
}

@Composable
private fun TuningSlider(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  unit: String = "",
  onChange: (Float) -> Unit,
) {
  Column {
    Row {
      HedvigText(label, style = HedvigTheme.typography.label, modifier = Modifier.weight(1f))
      HedvigText("${value.format()}$unit", style = HedvigTheme.typography.label)
    }
    Slider(
      value = value,
      onValueChange = onChange,
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = Color.Black,
        activeTrackColor = Color.Black,
        inactiveTrackColor = Color.Black.copy(alpha = 0.15f),
      ),
    )
  }
}
