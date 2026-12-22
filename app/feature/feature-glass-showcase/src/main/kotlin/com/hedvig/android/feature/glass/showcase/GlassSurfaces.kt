package com.hedvig.android.feature.glass.showcase

import androidx.compose.animation.core.EaseInOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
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
 * Draws a floating control's material (the close and attach buttons, the input capsule) as Haze glass, which
 * picks what each device can draw: refraction on API 33+, blur on 31-32 and a scrim below 31. Put it before
 * any `clickable` so the ripple draws on top.
 */
@Composable
internal fun Modifier.glassControl(variant: GlassVariant, shape: RoundedCornerShape): Modifier {
  val tuning = LocalGlassTuning.current
  val hazeState = LocalFrameHazeState.current
  val tint = glassTintBase
  val style = remember(shape, tint, tuning) {
    GlassStyle {
      shape(shape)
      optics(
        GlassOptics(
          refractionStrength = tuning.refractionStrength,
          refractionHeightFraction = GlassOptics.regular.refractionHeightFraction,
          refractionDisplacement = tuning.refractionDisplacement.dp,
          // How much of the backdrop the glass shows blurred; the rest shows through sharp.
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
  return this.hazeGlass(input = HazeInput.Sources(hazeState), style = style)
}

/**
 * The top scroll edge behind a header [height] tall, which sizes itself. The blur is at full strength behind
 * the whole header and eases out over half of [GlassTuning.edgeFade] below it, so nothing behind the header's
 * text shows through, even where the blur is drawn as a scrim.
 */
@Composable
internal fun Modifier.topScrollEdge(variant: GlassVariant, height: Dp): Modifier {
  val tuning = LocalGlassTuning.current
  val halfFade = tuning.edgeFade.dp / 2
  return this
    .height(height + halfFade)
    .scrollEdge(
      variant = variant,
      wash = AiGradient.washTop(tuning.background),
      fromTop = true,
      fullBlurAt = height,
      noBlurAt = height + halfFade,
    )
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
  )
}

/**
 * The blur is at full strength at [fullBlurAt] and gone at [noBlurAt], both measured from the edge's top, and
 * eases between them so neither end shows a visible step. The wash fades evenly across the whole edge, from
 * the screen's edge inwards. Below API 31 Haze draws the wash as an opaque scrim where the blur would be.
 */
@Composable
private fun Modifier.scrollEdge(
  variant: GlassVariant,
  wash: Color,
  fromTop: Boolean,
  fullBlurAt: Dp,
  noBlurAt: Dp,
): Modifier {
  val tuning = LocalGlassTuning.current
  val hazeState = LocalFrameHazeState.current
  val density = LocalDensity.current
  val fullBlurPx = with(density) { fullBlurAt.toPx() }
  val noBlurPx = with(density) { noBlurAt.toPx() }
  val style = remember(tuning, wash, fullBlurPx, noBlurPx) {
    HazeBlurStyle {
      fallbackColorEffect(HazeColorEffect.tint(wash.copy(alpha = tuning.fallbackWashAlpha)))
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
