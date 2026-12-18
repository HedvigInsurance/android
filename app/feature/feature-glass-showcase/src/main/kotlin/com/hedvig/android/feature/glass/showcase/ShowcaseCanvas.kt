package com.hedvig.android.feature.glass.showcase

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hedvig.android.design.system.hedvig.HedvigText
import com.hedvig.android.design.system.hedvig.HedvigTheme

internal val FrameWidth = 360.dp
internal val FrameHeight = 760.dp

/** Where the canvas is panned and zoomed to. Kept outside the canvas so it survives a trip to focus mode. */
@Stable
internal class CanvasTransform {
  var offset by mutableStateOf(Offset.Zero)
  var scale by mutableFloatStateOf(0f)
  var viewport by mutableStateOf(IntSize.Zero)
  var content by mutableStateOf(IntSize.Zero)

  /** True until the user pans or zooms, so the opening fit can follow late layout changes such as the toolbar's. */
  var isAutoFitted by mutableStateOf(true)
    private set

  fun panBy(delta: Offset) {
    isAutoFitted = false
    offset += delta
  }

  fun autoFit() {
    if (isAutoFitted) fit(all = false)
  }

  fun zoomBy(zoom: Float, centroid: Offset) {
    isAutoFitted = false
    val newScale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
    offset = centroid - (centroid - offset) * (newScale / scale)
    scale = newScale
  }

  /** Space the toolbar takes at the top of the viewport, which fitting keeps the canvas out of. */
  var topReserved by mutableFloatStateOf(0f)

  /** Fits the whole canvas when [all], otherwise fits its height so the first columns fill the screen. */
  fun fit(all: Boolean) {
    if (viewport == IntSize.Zero || content == IntSize.Zero) return
    val height = viewport.height - topReserved
    val byHeight = height / content.height
    val byWidth = viewport.width.toFloat() / content.width
    scale = if (all) minOf(byHeight, byWidth) else byHeight
    offset = Offset(
      x = if (all) (viewport.width - content.width * scale) / 2 else 0f,
      y = topReserved + (height - content.height * scale) / 2,
    )
  }

  fun actualSize() {
    zoomBy(1f / scale, Offset.Zero)
  }

  private companion object {
    const val MIN_SCALE = 0.05f
    const val MAX_SCALE = 2f
  }
}

/**
 * Every variant side by side, light above dark, on a pannable and zoomable grid. A single finger scrolls the
 * screen under it, or pans when it lands on the grid; two fingers always pan and zoom.
 */
@Composable
internal fun ShowcaseCanvas(
  transform: CanvasTransform,
  onFocus: (GlassVariant, darkTheme: Boolean) -> Unit,
  onTune: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tuning = LocalGlassTuning.current
  Box(
    modifier
      .fillMaxSize()
      .background(CanvasBackground)
      .onSizeChanged {
        transform.viewport = it
        transform.autoFit()
      }
      .dotGrid(transform)
      .twoFingerTransform(transform)
      .pointerInput(transform) {
        detectDragGestures { change, dragAmount ->
          change.consume()
          transform.panBy(dragAmount)
        }
      },
  ) {
    Box(
      Modifier
        .wrapContentSize(Alignment.TopStart, unbounded = true)
        .graphicsLayer {
          transformOrigin = TransformOrigin(0f, 0f)
          translationX = transform.offset.x
          translationY = transform.offset.y
          scaleX = transform.scale
          scaleY = transform.scale
        }
        .onSizeChanged {
          transform.content = it
          transform.autoFit()
        },
    ) {
      CanvasContent(onFocus = onFocus)
    }
    CanvasToolbar(
      tuning = tuning,
      transform = transform,
      onTune = onTune,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(top = 8.dp)
        .onGloballyPositioned {
          transform.topReserved = it.boundsInParent().bottom
          transform.autoFit()
        },
    )
  }
}

@Composable
private fun CanvasContent(onFocus: (GlassVariant, darkTheme: Boolean) -> Unit) {
  Column(
    verticalArrangement = Arrangement.spacedBy(32.dp),
    modifier = Modifier.padding(horizontal = 96.dp, vertical = 160.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      HedvigText("Glass lab · chat redesign", style = HedvigTheme.typography.displaySmall)
      HedvigText(
        "This device: API ${Build.VERSION.SDK_INT}, ${Build.MANUFACTURER} ${Build.MODEL}. " +
          "Blur needs API 31, refraction API 33.",
        style = HedvigTheme.typography.headlineSmall,
        color = HedvigTheme.colorScheme.textSecondary,
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(64.dp)) {
      for (variant in GlassVariant.entries) {
        VariantColumn(variant, onFocus)
      }
    }
  }
}

@Composable
private fun VariantColumn(variant: GlassVariant, onFocus: (GlassVariant, darkTheme: Boolean) -> Unit) {
  val tuning = LocalGlassTuning.current
  Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.width(FrameWidth)) {
    HedvigText(variant.title, style = HedvigTheme.typography.headlineMedium)
    HedvigText(
      variant.description,
      style = HedvigTheme.typography.bodySmall,
      color = HedvigTheme.colorScheme.textSecondary,
      minLines = 3,
    )
    HedvigText(
      renderingNote(variant, tuning),
      style = HedvigTheme.typography.finePrint,
      color = HedvigTheme.colorScheme.textSecondary,
    )
    for (darkTheme in listOf(false, true)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        HedvigText(
          if (darkTheme) "Dark" else "Light",
          style = HedvigTheme.typography.bodySmall,
          modifier = Modifier.weight(1f),
        )
        HedvigText(
          "Focus ⤢",
          style = HedvigTheme.typography.bodySmall,
          modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(HedvigTheme.colorScheme.surfacePrimary)
            .clickable { onFocus(variant, darkTheme) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }
      val frameShape = RoundedCornerShape(40.dp)
      FrameTheme(darkTheme = darkTheme) {
        ChatFrame(
          variant = variant,
          systemInsets = PaddingValues(top = 32.dp, bottom = 16.dp),
          subtitle = "Submitted 1 dec 2026",
          onClose = null,
          onTune = null,
          modifier = Modifier
            .size(FrameWidth, FrameHeight)
            .clip(frameShape)
            .border(1.dp, Color.Black.copy(alpha = 0.15f), frameShape),
        )
      }
    }
  }
}

private fun renderingNote(variant: GlassVariant, tuning: GlassTuning): String {
  val api = if (tuning.simulateLegacyApi) 30 else Build.VERSION.SDK_INT
  return when {
    variant == GlassVariant.LiquidGlassToday && api < 31 -> "API $api: scroll edges unblurred, using the wash."
    api >= variant.fullFromApi -> "Renders as designed on this device."
    variant == GlassVariant.HazeGlass && api >= 31 -> "API $api: Haze falls back to a plain blur, no refraction."
    variant == GlassVariant.KyantLens && api >= 31 -> "API $api: blur and vibrancy only, the lens needs API 33."
    else -> "API $api: blur unavailable, showing the tinted fallback."
  }
}

private val CanvasBackground = Color(0xFFE9E9EB)
private val GridDot = Color(0xFFC4C4C8)

private fun Modifier.dotGrid(transform: CanvasTransform): Modifier = drawBehind {
  val spacing = 32.dp.toPx() * transform.scale
  if (spacing < 6f) return@drawBehind
  val startX = transform.offset.x.mod(spacing)
  val startY = transform.offset.y.mod(spacing)
  val radius = (1.5.dp.toPx() * transform.scale).coerceIn(0.75f, 3f)
  var x = startX
  while (x < size.width) {
    var y = startY
    while (y < size.height) {
      drawCircle(GridDot, radius, Offset(x, y))
      y += spacing
    }
    x += spacing
  }
}

/**
 * Takes over any gesture with two or more fingers before the screens see it, so a pinch that starts over a
 * screen zooms the canvas, not scroll that screen.
 */
private fun Modifier.twoFingerTransform(transform: CanvasTransform): Modifier = pointerInput(transform) {
  awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    do {
      val event = awaitPointerEvent(PointerEventPass.Initial)
      if (event.changes.count { it.pressed } >= 2) {
        transform.zoomBy(event.calculateZoom(), event.calculateCentroid(useCurrent = true))
        transform.panBy(event.calculatePan())
        event.changes.forEach { it.consume() }
      }
    } while (event.changes.any { it.pressed })
  }
}

@Composable
private fun CanvasToolbar(
  tuning: GlassTuning,
  transform: CanvasTransform,
  onTune: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = modifier
      .horizontalScroll(rememberScrollState())
      .padding(horizontal = 12.dp),
  ) {
    ToolbarChip("Fit all") { transform.fit(all = true) }
    ToolbarChip("Fit height") { transform.fit(all = false) }
    ToolbarChip("100%") { transform.actualSize() }
    ToolbarChip(
      text = if (tuning.simulateLegacyApi) "API < 31: on" else "API < 31: off",
      selected = tuning.simulateLegacyApi,
    ) { tuning.simulateLegacyApi = !tuning.simulateLegacyApi }
    ToolbarChip(tuning.background.label) {
      tuning.background = ShowcaseBackground.entries[(tuning.background.ordinal + 1) % ShowcaseBackground.entries.size]
    }
    ToolbarChip("Tune", onClick = onTune)
  }
}

@Composable
internal fun ToolbarChip(text: String, selected: Boolean = false, onClick: () -> Unit) {
  val shape = RoundedCornerShape(percent = 50)
  HedvigText(
    text,
    style = HedvigTheme.typography.label,
    color = if (selected) Color.White else Color.Black,
    modifier = Modifier
      .clip(shape)
      .background(if (selected) Color.Black else Color.White, shape)
      .border(1.dp, Color.Black.copy(alpha = 0.1f), shape)
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 8.dp),
  )
}
