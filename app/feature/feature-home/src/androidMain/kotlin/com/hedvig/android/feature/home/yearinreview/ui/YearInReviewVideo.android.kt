package com.hedvig.android.feature.home.yearinreview.ui

import android.graphics.Color
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat

@OptIn(UnstableApi::class)
@Composable
internal actual fun YearInReviewVideo(
  url: String,
  loop: Boolean,
  isPaused: Boolean,
  onAspectRatioKnown: (Float) -> Unit,
  onFirstFrameRendered: () -> Unit,
  modifier: Modifier,
) {
  val context = LocalContext.current
  val player = remember(context, url, loop) {
    ExoPlayer.Builder(context).build().apply {
      setMediaItem(MediaItem.fromUri(url))
      repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
      volume = 0f
      prepare()
    }
  }
  val currentOnAspectRatioKnown by rememberUpdatedState(onAspectRatioKnown)
  val currentOnFirstFrameRendered by rememberUpdatedState(onFirstFrameRendered)
  DisposableEffect(player) {
    val listener = object : Player.Listener {
      override fun onPlayerError(error: PlaybackException) {
        logcat(LogPriority.WARN, error) { "Year in review video failed to play" }
      }

      override fun onRenderedFirstFrame() {
        currentOnFirstFrameRendered()
      }

      override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.width > 0 && videoSize.height > 0) {
          currentOnAspectRatioKnown(videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height)
        }
      }
    }
    player.addListener(listener)
    onDispose {
      player.removeListener(listener)
      player.release()
    }
  }
  val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
  val shouldPlay = !isPaused && lifecycleState.isAtLeast(Lifecycle.State.STARTED)
  LaunchedEffect(player, shouldPlay) {
    player.playWhenReady = shouldPlay
  }
  AndroidView(
    factory = { viewContext ->
      PlayerView(viewContext).apply {
        // Turned off before the player is attached: attaching shows the controller, and turning it off
        // afterwards fades it out, so it would flash on screen.
        useController = false
        controllerAutoShow = false
        this.player = player
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        // Leaves the placeholder behind the player visible until the first frame is drawn.
        setShutterBackgroundColor(Color.TRANSPARENT)
      }
    },
    modifier = modifier,
  )
}
