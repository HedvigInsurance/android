package com.hedvig.android.feature.home.yearinreview.ui

import coil3.PlatformContext

/** The desktop app does not play video, so there is nothing to download. */
internal actual suspend fun preloadYearInReviewVideo(
  context: PlatformContext,
  url: String,
): PreloadedYearInReviewVideo? = null
