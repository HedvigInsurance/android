package com.hedvig.android.feature.home.yearinreview.ui

import coil3.gif.MovieDrawable
import coil3.gif.repeatCount
import coil3.request.ImageRequest

internal actual fun ImageRequest.Builder.animationLoop(loop: Boolean): ImageRequest.Builder =
  repeatCount(if (loop) MovieDrawable.REPEAT_INFINITE else 0)
