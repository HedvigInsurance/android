package com.hedvig.android.feature.home.yearinreview.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Plays the video at [url] muted, on a loop when [loop] is true, cropped to fill its bounds, and holds it while [isPaused].
 * Reports the video's width / height to [onAspectRatioKnown] once its size is known, and calls
 * [onFirstFrameRendered] once the first frame is on screen.
 */
@Composable
internal expect fun YearInReviewVideo(
  url: String,
  loop: Boolean,
  isPaused: Boolean,
  onAspectRatioKnown: (Float) -> Unit,
  onFirstFrameRendered: () -> Unit,
  modifier: Modifier = Modifier,
)
