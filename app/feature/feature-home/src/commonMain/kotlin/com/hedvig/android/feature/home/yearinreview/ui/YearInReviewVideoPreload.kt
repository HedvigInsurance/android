package com.hedvig.android.feature.home.yearinreview.ui

import coil3.PlatformContext

/** A video already on the device, so its story can start it without waiting on the network. */
internal data class PreloadedYearInReviewVideo(
  val uri: String,
  /** Width / height as displayed, or null when the file does not say. */
  val aspectRatio: Float?,
  /** An image of the video's first frame, shown until playback draws one, or null when it could not be made. */
  val firstFrameUri: String?,
)

/**
 * Downloads the video at [url] to the device and saves its first frame as an image, once per URL, so later
 * visits reuse the files.
 * Returns null when the download fails or the platform does not play video.
 */
internal expect suspend fun preloadYearInReviewVideo(context: PlatformContext, url: String): PreloadedYearInReviewVideo?
