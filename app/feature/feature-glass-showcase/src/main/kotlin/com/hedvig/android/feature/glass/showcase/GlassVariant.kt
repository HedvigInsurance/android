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
  HazeMaterial(
    title = "2 · Haze blur preset",
    description = "hazeBlur on the controls, with one of Haze's stock material presets.",
    fullFromApi = 31,
  ),
  HazeHybrid(
    title = "3 · Haze blur + rim",
    description = "hazeBlur tuned by hand, with the design system's glass rim shading on top.",
    fullFromApi = 31,
  ),
  HazeGlass(
    title = "4 · Haze glass",
    description = "hazeGlass: refraction, specular rim, chromatic aberration. The blur preset on 31-32.",
    fullFromApi = 33,
  ),
  ;

  /** Whether the variant blurs what is behind it, so it draws the tinted fallback on devices without blur. */
  val needsBlur: Boolean
    get() = fullFromApi >= 31

  /** Whether the scroll edges blur, which captures the frame's content as a Haze source. */
  val usesHaze: Boolean
    get() = this != Opaque

  /** Whether the top scroll edge is drawn translucent, so content scrolls under the header. */
  val scrollsUnderChrome: Boolean
    get() = this != Opaque
}
