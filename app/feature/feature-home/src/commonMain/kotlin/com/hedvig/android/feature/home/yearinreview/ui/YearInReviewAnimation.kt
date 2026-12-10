package com.hedvig.android.feature.home.yearinreview.ui

import coil3.request.ImageRequest

/**
 * Makes an animated image, such as a GIF, play once and stop on its last frame unless [loop] is true.
 * The decoded image is memory cached under its URL alone, so every request for the same URL must pass the same [loop].
 */
internal expect fun ImageRequest.Builder.animationLoop(loop: Boolean): ImageRequest.Builder
