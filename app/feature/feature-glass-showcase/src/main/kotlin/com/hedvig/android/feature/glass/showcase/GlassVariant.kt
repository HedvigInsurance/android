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
  HazeGlass(
    title = "Haze glass",
    description = "hazeGlass: refraction, specular rim, chromatic aberration. Plain blur on 31-32, " +
      "a scrim below 31, all chosen by Haze.",
    fullFromApi = 33,
  ),
}
