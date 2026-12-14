package com.hedvig.android.feature.home.yearinreview.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The desktop app does not play video, so the story keeps the empty media slot behind it. */
@Composable
internal actual fun YearInReviewVideo(
  url: String,
  loop: Boolean,
  isPaused: Boolean,
  onAspectRatioKnown: (Float) -> Unit,
  onFirstFrameRendered: () -> Unit,
  modifier: Modifier,
) {
}
