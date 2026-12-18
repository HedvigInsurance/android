package com.hedvig.android.feature.glass.showcase

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.hedvig.android.design.system.hedvig.HedvigTheme
import com.hedvig.android.design.system.hedvig.liquidGlass
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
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

/** What a frame's glass samples: the Haze source and the backdrop layer its scrolling content is recorded into. */
@Immutable
internal class FrameBackdrops(
  val hazeState: HazeState,
  val layerBackdrop: LayerBackdrop,
)

internal val LocalFrameBackdrops = staticCompositionLocalOf<FrameBackdrops> {
  error("No FrameBackdrops: glass surfaces must be drawn inside a ChatFrame")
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

/**
 * Draws a floating control's material (the close and attach buttons, the input capsule) the way [variant]
 * does. Put it before any `clickable` so the ripple draws on top.
 */
@Composable
internal fun Modifier.glassControl(variant: GlassVariant, shape: RoundedCornerShape): Modifier {
  val tuning = LocalGlassTuning.current
  val backdrops = LocalFrameBackdrops.current
  val colors = HedvigTheme.colorScheme
  return when (variant) {
    GlassVariant.Opaque -> {
      this
        .background(colors.surfacePrimary, shape)
    }

    GlassVariant.TintOnly -> {
      this.tintFallback(shape, tuning, rim = false)
    }

    GlassVariant.LiquidGlassToday -> {
      this.liquidGlass(shape)
    }

    GlassVariant.HazeMaterial -> {
      val preset = hazePresetStyle(tuning.hazePreset)
      val enabled = blurAvailable(tuning)
      val style = remember(preset, enabled) {
        preset.then {
          blurEnabled(enabled)
        }
      }
      this
        .clip(shape)
        .hazeBlur(input = HazeInput.Sources(backdrops.hazeState), style = style)
    }

    GlassVariant.HazeHybrid -> {
      val tint = glassTintBase
      val enabled = blurAvailable(tuning)
      val style = remember(tint, enabled, tuning) {
        HazeBlurStyle {
          blurEnabled(enabled)
          blurRadius(tuning.blurRadius.dp)
          noiseFactor(tuning.noise)
          backgroundColor(tint)
          colorEffects(listOf(HazeColorEffect.tint(tint.copy(alpha = tuning.tintAlpha))))
          fallbackColorEffect(HazeColorEffect.tint(tint.copy(alpha = (tuning.tintAlpha + 0.4f).coerceAtMost(0.95f))))
        }
      }
      this
        .rimDropShadow(shape, tuning)
        .clip(shape)
        .hazeBlur(input = HazeInput.Sources(backdrops.hazeState), style = style)
        .rimShading(shape, tuning)
    }

    GlassVariant.HazeGlass -> {
      if (!blurAvailable(tuning)) {
        this.tintFallback(shape, tuning, rim = true)
      } else {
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
        this.hazeGlass(input = HazeInput.Sources(backdrops.hazeState), style = style)
      }
    }

    GlassVariant.KyantLens -> {
      if (!blurAvailable(tuning)) {
        this.tintFallback(shape, tuning, rim = true)
      } else {
        val tint = glassTintBase
        val refraction = refractionAvailable(tuning)
        this.drawBackdrop(
          backdrop = backdrops.layerBackdrop,
          shape = { shape },
          effects = {
            vibrancy()
            blur(tuning.blurRadius.dp.toPx())
            if (refraction) {
              lens(
                refractionHeight = tuning.refractionEdge.dp.toPx(),
                refractionAmount = tuning.refractionDisplacement.dp.toPx(),
                depthEffect = true,
                chromaticAberration = tuning.chromaticAberration > 0.01f,
              )
            }
          },
          onDrawSurface = { drawRect(tint.copy(alpha = tuning.tintAlpha)) },
        )
      }
    }
  }
}

/**
 * The top scroll edge: a progressive blur where the variant has one, under a wash fading from the AI gradient.
 * The header's content draws on top of it.
 */
@Composable
internal fun Modifier.topScrollEdge(variant: GlassVariant): Modifier {
  val tuning = LocalGlassTuning.current
  val backdrops = LocalFrameBackdrops.current
  val wash = AiGradient.washTop(tuning.background)
  val washBrush = Brush.verticalGradient(
    0f to wash.copy(alpha = tuning.washAlpha),
    0.55f to wash.copy(alpha = tuning.washAlpha * 0.6f),
    1f to wash.copy(alpha = 0f),
  )
  val blurred = if (variant.usesHaze) {
    val enabled = blurAvailable(tuning)
    val style = remember(enabled, tuning) {
      HazeBlurStyle {
        blurEnabled(enabled)
        blurRadius(tuning.blurRadius.dp)
        noiseFactor(0f)
        backgroundColor(Color.Transparent)
        colorEffects(emptyList())
        fallbackColorEffect(null)
        progressive(HazeProgressive.verticalGradient(startIntensity = 1f, endIntensity = 0f))
      }
    }
    this.hazeBlur(input = HazeInput.Sources(backdrops.hazeState), style = style)
  } else {
    this
  }
  return blurred.background(washBrush)
}

/** The bottom scroll edge behind the banner and input: a wash fading into the AI gradient's bottom. */
@Composable
internal fun Modifier.bottomScrollEdge(): Modifier {
  val tuning = LocalGlassTuning.current
  val wash = AiGradient.washBottom(tuning.background)
  return this.background(
    Brush.verticalGradient(
      0f to wash.copy(alpha = 0f),
      0.45f to wash.copy(alpha = tuning.washAlpha * 0.7f),
      1f to wash.copy(alpha = tuning.washAlpha),
    ),
  )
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

/** A tinted fill, optionally with the rim shading: what every translucent variant draws without blur. */
@Composable
private fun Modifier.tintFallback(shape: RoundedCornerShape, tuning: GlassTuning, rim: Boolean): Modifier {
  val tint = glassTintBase
  // With nothing blurred behind it, the fill has to carry legibility alone, so it is more opaque.
  val fill = tint.copy(alpha = (tuning.tintAlpha + 0.4f).coerceAtMost(0.95f))
  return if (rim) {
    this
      .rimDropShadow(shape, tuning)
      .background(fill, shape)
      .rimShading(shape, tuning)
  } else {
    this
      .background(fill, shape)
      .border(1.dp, HedvigTheme.colorScheme.borderPrimary, shape)
  }
}

/**
 * The outer half of the design system's `liquidGlass` rim, scaled by [GlassTuning.rimStrength], so it can sit
 * around a blurred fill.
 */
@Composable
private fun Modifier.rimDropShadow(shape: RoundedCornerShape, tuning: GlassTuning): Modifier = this.dropShadow(
  shape,
  Shadow(radius = 40.dp, color = Color.Black, offset = DpOffset(0.dp, 8.dp), alpha = 0.12f * tuning.rimStrength),
)

/** The inner half of the design system's `liquidGlass` rim: shade, sheen and top highlight. */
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
