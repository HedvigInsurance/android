package com.hedvig.android.feature.glass.showcase

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The values every frame reads while it draws, shared by all frames so a change is compared across
 * variants at once. Styles read these inside their blocks, so a slider redraws without recomposing.
 */
@Stable
internal class GlassTuning {
  var blurRadius by mutableFloatStateOf(DEFAULT_BLUR_RADIUS)
  var tintAlpha by mutableFloatStateOf(DEFAULT_TINT_ALPHA)
  var noise by mutableFloatStateOf(DEFAULT_NOISE)
  var rimStrength by mutableFloatStateOf(DEFAULT_RIM_STRENGTH)
  var refractionStrength by mutableFloatStateOf(DEFAULT_REFRACTION_STRENGTH)
  var refractionDisplacement by mutableFloatStateOf(DEFAULT_REFRACTION_DISPLACEMENT)
  var refractionEdge by mutableFloatStateOf(DEFAULT_REFRACTION_EDGE)
  var chromaticAberration by mutableFloatStateOf(DEFAULT_CHROMATIC_ABERRATION)
  var glassDepth by mutableFloatStateOf(DEFAULT_GLASS_DEPTH)
  var edgeHeight by mutableFloatStateOf(DEFAULT_EDGE_HEIGHT)
  var washAlpha by mutableFloatStateOf(DEFAULT_WASH_ALPHA)

  /**
   * The scroll edges' wash where nothing blurs. It alone keeps the header and input legible: even a few percent
   * of transparency lets the text behind show as a readable ghost.
   */
  var fallbackWashAlpha by mutableFloatStateOf(DEFAULT_FALLBACK_WASH_ALPHA)
  var hazePreset by mutableStateOf(HazePreset.Thin)
  var background by mutableStateOf(ShowcaseBackground.AiGradient)

  /** Draws every frame as a device below API 31 would, whatever this device's API level is. */
  var simulateLegacyApi by mutableStateOf(false)

  fun reset() {
    blurRadius = DEFAULT_BLUR_RADIUS
    tintAlpha = DEFAULT_TINT_ALPHA
    noise = DEFAULT_NOISE
    rimStrength = DEFAULT_RIM_STRENGTH
    refractionStrength = DEFAULT_REFRACTION_STRENGTH
    refractionDisplacement = DEFAULT_REFRACTION_DISPLACEMENT
    refractionEdge = DEFAULT_REFRACTION_EDGE
    chromaticAberration = DEFAULT_CHROMATIC_ABERRATION
    glassDepth = DEFAULT_GLASS_DEPTH
    edgeHeight = DEFAULT_EDGE_HEIGHT
    washAlpha = DEFAULT_WASH_ALPHA
    fallbackWashAlpha = DEFAULT_FALLBACK_WASH_ALPHA
    hazePreset = HazePreset.Thin
  }

  /** The current values as text, ready to paste into a ticket or a token file. */
  fun describe(): String = buildString {
    appendLine("blurRadius = ${blurRadius.format()}dp")
    appendLine("tintAlpha = ${tintAlpha.format()}")
    appendLine("noise = ${noise.format()}")
    appendLine("rimStrength = ${rimStrength.format()}")
    appendLine("refractionStrength = ${refractionStrength.format()}")
    appendLine("refractionDisplacement = ${refractionDisplacement.format()}dp")
    appendLine("refractionEdge = ${refractionEdge.format()}dp")
    appendLine("chromaticAberration = ${chromaticAberration.format()}")
    appendLine("glassDepth = ${glassDepth.format()}")
    appendLine("edgeHeight = ${edgeHeight.format()}dp")
    appendLine("washAlpha = ${washAlpha.format()}")
    appendLine("fallbackWashAlpha = ${fallbackWashAlpha.format()}")
    append("hazePreset = ${hazePreset.label}")
  }

  private companion object {
    const val DEFAULT_BLUR_RADIUS = 20f
    const val DEFAULT_TINT_ALPHA = 0.35f
    const val DEFAULT_NOISE = 0.05f
    const val DEFAULT_RIM_STRENGTH = 1f
    const val DEFAULT_REFRACTION_STRENGTH = 0.7f
    const val DEFAULT_REFRACTION_DISPLACEMENT = 40f
    const val DEFAULT_REFRACTION_EDGE = 16f
    const val DEFAULT_CHROMATIC_ABERRATION = 0.04f

    /** Haze's regular glass at the size of a 48dp control. */
    const val DEFAULT_GLASS_DEPTH = 0.65f
    const val DEFAULT_EDGE_HEIGHT = 130f
    const val DEFAULT_WASH_ALPHA = 0.85f
    const val DEFAULT_FALLBACK_WASH_ALPHA = 1f
  }
}

internal fun Float.format(): String = ((this * 100).toInt() / 100f).toString()

/** The stock Haze material presets offered to the "Haze blur preset" column. */
internal enum class HazePreset(val label: String) {
  UltraThin("HazeMaterials.ultraThin"),
  Thin("HazeMaterials.thin"),
  Regular("HazeMaterials.regular"),
  Thick("HazeMaterials.thick"),
  CupertinoThin("CupertinoMaterials.thin"),
  CupertinoRegular("CupertinoMaterials.regular"),
  FluentAcrylic("FluentMaterials.acrylicDefault"),
}

internal enum class ShowcaseBackground(val label: String) {
  AiGradient("AI gradient"),
  Flat("Flat"),
}
