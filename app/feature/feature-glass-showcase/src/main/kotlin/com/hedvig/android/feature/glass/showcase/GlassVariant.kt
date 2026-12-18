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
  Opaque(
    title = "1 · Opaque",
    description = "Today's chat. Solid header and input bar, nothing scrolls under them.",
    fullFromApi = 24,
  ),
  TintOnly(
    title = "2 · Tint only",
    description = "Translucent fill and gradient wash, no blur. Works on every API level.",
    fullFromApi = 24,
  ),
  LiquidGlassToday(
    title = "3 · liquidGlass()",
    description = "Our design-system modifier: fill, rim shading and highlight. Does not sample what is behind.",
    fullFromApi = 24,
  ),
  HazeMaterial(
    title = "4 · Haze blur preset",
    description = "hazeBlur with a stock material preset, plus a progressive top edge.",
    fullFromApi = 31,
  ),
  HazeHybrid(
    title = "5 · Haze blur + rim",
    description = "hazeBlur tuned by hand, with our liquidGlass rim shading on top.",
    fullFromApi = 31,
  ),
  HazeGlass(
    title = "6 · Haze glass",
    description = "hazeGlass: refraction, specular rim, chromatic aberration. Plain blur on 31-32.",
    fullFromApi = 33,
  ),
  KyantLens(
    title = "7 · backdrop lens",
    description = "Kyant's backdrop library: vibrancy, blur and a lens shader.",
    fullFromApi = 33,
  ),
  ;

  /** Whether the frame's content has to be captured as a Haze source. */
  val usesHaze: Boolean
    get() = this == HazeMaterial || this == HazeHybrid || this == HazeGlass || this == KyantLens

  /** Whether the top scroll edge is drawn translucent, so content scrolls under the header. */
  val scrollsUnderChrome: Boolean
    get() = this != Opaque
}
