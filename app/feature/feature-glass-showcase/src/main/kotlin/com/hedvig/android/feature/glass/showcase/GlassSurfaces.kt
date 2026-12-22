package com.hedvig.android.feature.glass.showcase

import android.os.Build
import androidx.compose.animation.core.EaseInOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.hedvig.android.design.system.hedvig.HedvigTheme
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.CupertinoMaterials
import dev.chrisbanes.haze.blur.materials.FluentMaterials
import dev.chrisbanes.haze.blur.materials.HazeMaterials
import dev.chrisbanes.haze.glass.GlassOptics
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.RefractionProfile
import dev.chrisbanes.haze.glass.hazeGlass

/** The Haze source holding a frame's scrolling content, which its glass samples. */
internal val LocalFrameHazeState = staticCompositionLocalOf<HazeState> {
  error("No frame HazeState: glass surfaces must be drawn inside a ChatFrame")
}

internal val LocalGlassTuning = staticCompositionLocalOf<GlassTuning> {
  error("No GlassTuning provided")
}

/**
 * Whether blur effects should draw. False below API 31, where `RenderEffect` does not exist, and while the
 * showcase simulates such a device.
 */
@Composable
internal fun blurAvailable(tuning: GlassTuning): Boolean =
  !tuning.simulateLegacyApi && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Whether runtime shaders, and with them refraction, are available. */
@Composable
internal fun refractionAvailable(tuning: GlassTuning): Boolean =
  !tuning.simulateLegacyApi && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

/** Whether [this] variant's scroll edges blur here: it blurs them and the device has blur. */
@Composable
private fun GlassVariant.edgesBlur(tuning: GlassTuning): Boolean = usesHaze && blurAvailable(tuning)

/**
 * Draws a floating control's material (the close and attach buttons, the input capsule) the way [variant]
 * does. Every variant that needs blur draws the same tinted fill on a device without it. Put it before any
 * `clickable` so the ripple draws on top.
 */
@Composable
internal fun Modifier.glassControl(variant: GlassVariant, shape: RoundedCornerShape): Modifier {
  val tuning = LocalGlassTuning.current
  if (variant.needsBlur && !blurAvailable(tuning)) {
    return this.tintFallback(shape, tuning)
  }
  val hazeState = LocalFrameHazeState.current
  return when (variant) {
    GlassVariant.Opaque -> {
      this.background(HedvigTheme.colorScheme.surfacePrimary, shape)
    }

    GlassVariant.HazeMaterial -> {
      this
        .clip(shape)
        .hazeBlur(input = HazeInput.Sources(hazeState), style = hazePresetStyle(tuning.hazePreset))
    }

    GlassVariant.HazeHybrid -> {
      val tint = glassTintBase
      val style = remember(tint, tuning) {
        HazeBlurStyle {
          blurRadius(tuning.blurRadius.dp)
          noiseFactor(tuning.noise)
          backgroundColor(tint)
          colorEffects(listOf(HazeColorEffect.tint(tint.copy(alpha = tuning.tintAlpha))))
        }
      }
      this
        .rimDropShadow(shape, tuning)
        .clip(shape)
        .hazeBlur(input = HazeInput.Sources(hazeState), style = style)
        .rimShading(shape, tuning)
    }

    GlassVariant.HazeGlass -> {
      if (!refractionAvailable(tuning)) {
        return this
          .clip(shape)
          .hazeBlur(input = HazeInput.Sources(hazeState), style = hazePresetStyle(tuning.hazePreset))
      }
      val tint = glassTintBase
      val style = remember(shape, tint, tuning) {
        GlassStyle.regular then GlassStyle {
          shape(shape)
          optics(
            GlassOptics(
              refractionStrength = tuning.refractionStrength,
              refractionHeightFraction = GlassOptics.regular.refractionHeightFraction,
              refractionDisplacement = tuning.refractionDisplacement.dp,
              depth = OpticalSizeValue.Fixed(tuning.glassDepth),
              blurRadius = OpticalSizeValue.Fixed(tuning.blurRadius.dp),
              refractionProfile = RefractionProfile.Edge(tuning.refractionEdge.dp),
              refractionDetailIntensity = GlassOptics.regular.refractionDetailIntensity,
            ),
          )
          chromaticAberrationStrength(tuning.chromaticAberration)
          tint(tint.copy(alpha = tuning.tintAlpha))
        }
      }
      this.hazeGlass(input = HazeInput.Sources(hazeState), style = style)
    }
  }
}

/**
 * The top scroll edge behind a header [height] tall, which sizes itself. The blur eases out across
 * [GlassTuning.edgeFade], centred on the header's bottom edge, so it is at full strength behind the header's
 * text and gone a short way below it. Without blur, the wash covers the whole header and fades out over
 * [FallbackFade] below it.
 */
@Composable
internal fun Modifier.topScrollEdge(variant: GlassVariant, height: Dp): Modifier {
  val tuning = LocalGlassTuning.current
  val halfFade = (tuning.edgeFade.dp / 2).coerceAtMost(height)
  val edgeHeight = if (variant.edgesBlur(tuning)) height + halfFade else height
  return this
    .height(edgeHeight)
    .scrollEdge(
      variant = variant,
      wash = AiGradient.washTop(tuning.background),
      fromTop = true,
      fullBlurAt = height - halfFade,
      noBlurAt = height + halfFade,
    ) { solidThenFadeBelow(it, FallbackFade) }
}

/**
 * The bottom scroll edge behind the banner and input. Nothing is blurred above [blurStart], and the blur eases
 * in across [GlassTuning.edgeFade] below it.
 */
@Composable
internal fun Modifier.bottomScrollEdge(variant: GlassVariant, blurStart: Dp): Modifier {
  val fade = LocalGlassTuning.current.edgeFade.dp
  return scrollEdge(
    variant = variant,
    wash = AiGradient.washBottom(LocalGlassTuning.current.background),
    fromTop = false,
    fullBlurAt = blurStart + fade,
    noBlurAt = blurStart,
  ) { solidThenFade(it, solidFromTop = blurStart, solidHeight = Dp.Infinity) }
}

/** How far the wash fades out past the header where nothing blurs. */
private val FallbackFade = 24.dp

/**
 * The blur is at full strength at [fullBlurAt] and gone at [noBlurAt], both measured from the edge's top, and
 * eases between them so neither end shows a visible step. The wash fades evenly across the whole edge, from
 * the screen's edge inwards.
 */
@Composable
private fun Modifier.scrollEdge(
  variant: GlassVariant,
  wash: Color,
  fromTop: Boolean,
  fullBlurAt: Dp,
  noBlurAt: Dp,
  fallbackWash: Modifier.(Color) -> Modifier,
): Modifier {
  val tuning = LocalGlassTuning.current
  if (!variant.edgesBlur(tuning)) {
    return this.fallbackWash(wash.copy(alpha = tuning.fallbackWashAlpha))
  }
  val hazeState = LocalFrameHazeState.current
  val density = LocalDensity.current
  val fullBlurPx = with(density) { fullBlurAt.toPx() }
  val noBlurPx = with(density) { noBlurAt.toPx() }
  val style = remember(tuning, fullBlurPx, noBlurPx) {
    HazeBlurStyle {
      blurRadius(tuning.blurRadius.dp)
      noiseFactor(0f)
      backgroundColor(Color.Transparent)
      colorEffects(emptyList())
      progressive(
        HazeProgressive.verticalGradient(
          easing = EaseInOut,
          startY = fullBlurPx,
          startIntensity = 1f,
          endY = noBlurPx,
          endIntensity = 0f,
        ),
      )
    }
  }
  val tinted = wash.copy(alpha = tuning.washAlpha)
  val clear = wash.copy(alpha = 0f)
  return this
    .hazeBlur(input = HazeInput.Sources(hazeState), style = style)
    .background(Brush.verticalGradient(if (fromTop) listOf(tinted, clear) else listOf(clear, tinted)))
}

/** Fills [color] over the whole element, then fades it out across [fade] below the element's bottom edge. */
private fun Modifier.solidThenFadeBelow(color: Color, fade: Dp): Modifier = drawBehind {
  drawRect(color)
  val fadePx = fade.toPx()
  if (fadePx > 0f) {
    drawRect(
      Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), startY = size.height, endY = size.height + fadePx),
      topLeft = Offset(0f, size.height),
      size = Size(size.width, fadePx),
    )
  }
}

/**
 * Fills [color] from [solidFromTop] for [solidHeight], fading to transparent across the space outside that
 * band.
 */
private fun Modifier.solidThenFade(color: Color, solidFromTop: Dp, solidHeight: Dp): Modifier = drawBehind {
  val start = solidFromTop.toPx().coerceIn(0f, size.height)
  val end = if (solidHeight == Dp.Infinity) size.height else (start + solidHeight.toPx()).coerceAtMost(size.height)
  val clear = color.copy(alpha = 0f)
  if (start > 0f) {
    drawRect(Brush.verticalGradient(listOf(clear, color), startY = 0f, endY = start), size = Size(size.width, start))
  }
  drawRect(color, topLeft = Offset(0f, start), size = Size(size.width, end - start))
  if (end < size.height) {
    drawRect(
      Brush.verticalGradient(listOf(color, clear), startY = end, endY = size.height),
      topLeft = Offset(0f, end),
      size = Size(size.width, size.height - end),
    )
  }
}

@Composable
private fun hazePresetStyle(preset: HazePreset): HazeBlurStyle {
  val container = HedvigTheme.colorScheme.backgroundPrimary
  return when (preset) {
    HazePreset.UltraThin -> HazeMaterials.ultraThin(containerColor = container)
    HazePreset.Thin -> HazeMaterials.thin(containerColor = container)
    HazePreset.Regular -> HazeMaterials.regular(containerColor = container)
    HazePreset.Thick -> HazeMaterials.thick(containerColor = container)
    HazePreset.CupertinoThin -> CupertinoMaterials.thin(containerColor = container)
    HazePreset.CupertinoRegular -> CupertinoMaterials.regular(containerColor = container)
    HazePreset.FluentAcrylic -> FluentMaterials.acrylicDefault(isDark = !HedvigTheme.colorScheme.isLight)
  }
}

/** A tinted fill with a hairline border: what every translucent variant draws without blur. */
@Composable
private fun Modifier.tintFallback(shape: RoundedCornerShape, tuning: GlassTuning): Modifier {
  // With nothing blurred behind it, the fill has to carry legibility alone, so it is more opaque.
  val fill = glassTintBase.copy(alpha = (tuning.tintAlpha + 0.4f).coerceAtMost(0.95f))
  return this
    .background(fill, shape)
    .border(1.dp, HedvigTheme.colorScheme.borderPrimary, shape)
}

/**
 * The outer half of the design system's glass rim, scaled by [GlassTuning.rimStrength], so it can sit
 * around a blurred fill.
 */
@Composable
private fun Modifier.rimDropShadow(shape: RoundedCornerShape, tuning: GlassTuning): Modifier = this.dropShadow(
  shape,
  Shadow(radius = 40.dp, color = Color.Black, offset = DpOffset(0.dp, 8.dp), alpha = 0.12f * tuning.rimStrength),
)

/** The inner half of the design system's glass rim: shade, sheen and top highlight. */
@Composable
private fun Modifier.rimShading(shape: RoundedCornerShape, tuning: GlassTuning): Modifier {
  val strength = tuning.rimStrength
  val isLight = HedvigTheme.colorScheme.isLight
  val sheen = if (isLight) Color.White else Color(0xFF8A8A8A)
  return this
    .innerShadow(
      shape,
      Shadow(
        radius = 10.dp,
        color = Color.Black,
        offset = DpOffset(4.dp, 4.dp),
        alpha = (if (isLight) 0.06f else 0.20f) * strength,
      ),
    )
    .innerShadow(
      shape,
      Shadow(
        radius = if (isLight) 10.dp else 6.dp,
        color = sheen,
        offset = DpOffset(0.dp, if (isLight) (-4).dp else (-3).dp),
        alpha = ((if (isLight) 0.8f else 0.45f) * strength).coerceAtMost(1f),
      ),
    )
    .border(
      width = 1.dp,
      brush = Brush.verticalGradient(
        0f to sheen.copy(alpha = ((if (isLight) 0.85f else 0.55f) * strength).coerceAtMost(1f)),
        0.6f to sheen.copy(alpha = ((if (isLight) 0.70f else 0.35f) * strength).coerceAtMost(1f)),
        1f to sheen.copy(alpha = 0f),
      ),
      shape = shape,
    )
}
