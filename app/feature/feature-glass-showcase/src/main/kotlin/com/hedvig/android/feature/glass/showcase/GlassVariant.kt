package com.hedvig.android.feature.glass.showcase

/**
 * One column of the showcase: a way of drawing the chat's glass elements (the scroll-edge blur under the
 * header, and the floating close, attach and input controls).
 */
internal enum class GlassVariant(
  val title: String,
  val description: String,
  /** The API level from which the variant renders as designed. Below it, it draws its fallback. */
  val fullFromApi: Int,
) {
  HazeMaterial(
    title = "1 · Haze blur preset",
    description = "hazeBlur with one of Haze's stock material presets.",
    fullFromApi = 31,
  ),
  HazeGlass(
    title = "2 · Haze glass",
    description = "hazeGlass: refraction, specular rim, chromatic aberration. Like Haze's default for small " +
      "controls, part of what is behind them stays sharp. The blur preset on 31-32.",
    fullFromApi = 33,
  ),
  HazeGlassFrosted(
    title = "3 · Haze glass, frosted",
    description = "As 2, but everything behind the controls is blurred.",
    fullFromApi = 33,
  ),
}
