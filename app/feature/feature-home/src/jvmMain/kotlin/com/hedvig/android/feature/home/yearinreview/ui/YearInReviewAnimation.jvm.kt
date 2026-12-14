package com.hedvig.android.feature.home.yearinreview.ui

import coil3.request.ImageRequest

/** The desktop image loader decodes only the first frame of an animated image, so there is nothing to repeat. */
internal actual fun ImageRequest.Builder.animationLoop(loop: Boolean): ImageRequest.Builder = this
