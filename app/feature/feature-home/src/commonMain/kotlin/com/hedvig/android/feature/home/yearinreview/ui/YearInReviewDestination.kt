package com.hedvig.android.feature.home.yearinreview.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.datasource.CollectionPreviewParameterProvider
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.hedvig.android.design.system.hedvig.ButtonDefaults
import com.hedvig.android.design.system.hedvig.HedvigButton
import com.hedvig.android.design.system.hedvig.HedvigErrorSection
import com.hedvig.android.design.system.hedvig.HedvigMarkdownText
import com.hedvig.android.design.system.hedvig.HedvigPreview
import com.hedvig.android.design.system.hedvig.HedvigText
import com.hedvig.android.design.system.hedvig.HedvigTheme
import com.hedvig.android.design.system.hedvig.HedvigThreeDotsProgressIndicator
import com.hedvig.android.design.system.hedvig.Icon
import com.hedvig.android.design.system.hedvig.IconButton
import com.hedvig.android.design.system.hedvig.Surface
import com.hedvig.android.design.system.hedvig.icon.Close
import com.hedvig.android.design.system.hedvig.icon.HedvigIcons
import com.hedvig.android.design.system.hedvig.rememberPreviewImageLoader
import com.hedvig.android.feature.home.yearinreview.data.YearInReviewAction
import com.hedvig.android.feature.home.yearinreview.data.YearInReviewMedia
import com.hedvig.android.feature.home.yearinreview.data.YearInReviewStory
import hedvig.resources.A11Y_YEAR_IN_REVIEW_STORY_POSITION
import hedvig.resources.Res
import hedvig.resources.general_close_button
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun YearInReviewDestination(
  viewModel: YearInReviewViewModel,
  imageLoader: ImageLoader,
  openUrl: (String) -> Unit,
  close: () -> Unit,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  YearInReviewScreen(
    uiState = uiState,
    imageLoader = imageLoader,
    openUrl = openUrl,
    close = close,
    onEvent = viewModel::emit,
  )
}

@Composable
private fun YearInReviewScreen(
  uiState: YearInReviewUiState,
  imageLoader: ImageLoader,
  openUrl: (String) -> Unit,
  close: () -> Unit,
  onEvent: (YearInReviewEvent) -> Unit,
) {
  Box(
    Modifier
      .fillMaxSize()
      .background(HedvigTheme.colorScheme.backgroundPrimary),
  ) {
    when (uiState) {
      YearInReviewUiState.Loading -> {
        StoriesLoading()
      }

      YearInReviewUiState.Unavailable -> {
        LaunchedEffect(Unit) { close() }
      }

      YearInReviewUiState.Failure -> {
        HedvigErrorSection(
          onButtonClick = { onEvent(YearInReviewEvent.Retry) },
          modifier = Modifier.fillMaxSize(),
        )
      }

      is YearInReviewUiState.Content -> {
        val preloadedMedia = rememberPreloadedMedia(uiState.stories, imageLoader)
        if (!preloadedMedia.isReady) {
          StoriesLoading()
        } else {
          LifecycleStartEffect(Unit) {
            onEvent(YearInReviewEvent.Resume)
            onStopOrDispose { onEvent(YearInReviewEvent.Pause) }
          }
          val isScreenReaderOn = rememberIsScreenReaderOn()
          val storyDuration = rememberStoryDuration(isScreenReaderOn)
          LaunchedEffect(storyDuration) { onEvent(YearInReviewEvent.SetStoryDuration(storyDuration)) }
          StoriesContent(uiState, preloadedMedia, imageLoader, openUrl, close, onEvent)
        }
      }
    }
  }
}

@Composable
private fun StoriesLoading() {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier.fillMaxSize(),
  ) {
    HedvigThreeDotsProgressIndicator()
  }
}

/** Media fetched before the stories open, so none of it is still loading when its story shows. */
@Stable
private class PreloadedMedia {
  /** Width / height of each loaded image and downloaded video, by its URL. */
  val aspectRatios = mutableStateMapOf<String, Float>()

  /** Each downloaded video, by its URL. */
  val videos = mutableStateMapOf<String, PreloadedYearInReviewVideo>()

  var isReady by mutableStateOf(false)
}

/**
 * Loads every image and downloads every video, with its first frame. Each image then shows from cache already at
 * its final size, and each video plays from the device with its first frame covering the player until playback
 * draws one.
 *
 * The stories open once the images and the videos of the first [VideoStoriesWaitedFor] stories are ready, or after
 * [MaxPreloadWait] on a slow connection. The other videos keep downloading while the member reads, and one that is
 * not done when its story opens streams instead.
 */
@Composable
private fun rememberPreloadedMedia(stories: List<YearInReviewStory>, imageLoader: ImageLoader): PreloadedMedia {
  val context = LocalPlatformContext.current
  val preloadedMedia = remember(stories) { PreloadedMedia() }
  LaunchedEffect(preloadedMedia, imageLoader) {
    preloadedMedia.isReady = false
    val earlyVideoUrls = stories.take(VideoStoriesWaitedFor).mapNotNull { (it.media as? YearInReviewMedia.Video)?.url }
    val images = stories.mapNotNull { it.media as? YearInReviewMedia.Image }.distinctBy { it.url }
    val videos = stories.mapNotNull { it.media as? YearInReviewMedia.Video }.distinctBy { it.url }

    /** Loads the image at [url] into the image loader's cache, returning its width / height. */
    suspend fun loadImage(url: String, loop: Boolean): Float? {
      val request = ImageRequest.Builder(context).data(url).animationLoop(loop).build()
      val image = (imageLoader.execute(request) as? SuccessResult)?.image ?: return null
      return if (image.width > 0 && image.height > 0) image.width.toFloat() / image.height else null
    }

    coroutineScope {
      val imageLoads = images.map { media ->
        async {
          loadImage(media.url, media.loop)?.let { preloadedMedia.aspectRatios[media.url] = it }
        }
      }
      val videoDownloads = videos.map { media ->
        async {
          val video = preloadYearInReviewVideo(context, media.url) ?: return@async
          video.firstFrameUri?.let { loadImage(it, loop = false) }
          video.aspectRatio?.let { preloadedMedia.aspectRatios[media.url] = it }
          preloadedMedia.videos[media.url] = video
        }
      }
      val earlyVideoDownloads = videos.zip(videoDownloads).filter { it.first.url in earlyVideoUrls }.map { it.second }
      withTimeoutOrNull(MaxPreloadWait) { (imageLoads + earlyVideoDownloads).awaitAll() }
      preloadedMedia.isReady = true
    }
  }
  return preloadedMedia
}

/** How many stories from the start must have their video downloaded before the stories open. */
private const val VideoStoriesWaitedFor = 2

private val MaxPreloadWait = 5.seconds

/**
 * How long each story stays up. With a screen reader on, stories wait for the member to move on, since
 * listening to one takes longer than reading it. Otherwise it is [StoryDuration], lengthened when the member
 * asked for more time to act in the system accessibility settings.
 */
@Composable
private fun rememberStoryDuration(isScreenReaderOn: Boolean): Duration {
  val accessibilityManager = LocalAccessibilityManager.current
  return remember(isScreenReaderOn, accessibilityManager) {
    if (isScreenReaderOn) return@remember Duration.INFINITE
    val millis = accessibilityManager?.calculateRecommendedTimeoutMillis(
      originalTimeoutMillis = StoryDuration.inWholeMilliseconds,
      containsIcons = true,
      containsText = true,
      containsControls = true,
    ) ?: StoryDuration.inWholeMilliseconds
    if (millis == Long.MAX_VALUE) Duration.INFINITE else millis.milliseconds
  }
}

@Composable
private fun StoriesContent(
  uiState: YearInReviewUiState.Content,
  preloadedMedia: PreloadedMedia,
  imageLoader: ImageLoader,
  openUrl: (String) -> Unit,
  close: () -> Unit,
  onEvent: (YearInReviewEvent) -> Unit,
) {
  Column(
    Modifier
      .fillMaxSize()
      .safeDrawingPadding(),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(start = 16.dp, end = 4.dp),
    ) {
      StoryProgressBar(
        storyCount = uiState.stories.size,
        currentIndex = uiState.currentIndex,
        progress = uiState.progress,
        onSelectStory = { onEvent(YearInReviewEvent.GoTo(it)) },
        modifier = Modifier.weight(1f),
      )
      IconButton(onClick = close) {
        Icon(
          imageVector = HedvigIcons.Close,
          contentDescription = stringResource(Res.string.general_close_button),
          modifier = Modifier.size(24.dp),
        )
      }
    }
    Box(
      Modifier
        .weight(1f)
        .fillMaxWidth()
        .pointerInput(Unit) {
          // Consuming the drag cancels the tap gesture below, so a swipe never also counts as a tap.
          var dragDistance = 0f
          detectHorizontalDragGestures(
            onDragStart = { dragDistance = 0f },
            onDragEnd = {
              when {
                dragDistance < 0f -> onEvent(YearInReviewEvent.Next)
                dragDistance > 0f -> onEvent(YearInReviewEvent.Previous)
              }
            },
          ) { change, dragAmount ->
            change.consume()
            dragDistance += dragAmount
          }
        }
        .pointerInput(Unit) {
          detectTapGestures(
            onPress = {
              onEvent(YearInReviewEvent.Pause)
              tryAwaitRelease()
              onEvent(YearInReviewEvent.Resume)
            },
            // A long press only pauses; without this handler releasing it would also count as a tap.
            onLongPress = {},
            onTap = { offset ->
              if (offset.x < size.width / 2) {
                onEvent(YearInReviewEvent.Previous)
              } else {
                onEvent(YearInReviewEvent.Next)
              }
            },
          )
        },
    ) {
      val currentStory = uiState.currentStory
      // A fresh page per story, so the previous story's revealed parts are not animated out showing the next
      // story's content.
      key(currentStory.id) {
        StoryPage(
          story = currentStory,
          initialMediaAspectRatio = currentStory.media?.let { preloadedMedia.aspectRatios[it.url] },
          preloadedVideo = currentStory.media?.let { preloadedMedia.videos[it.url] },
          imageLoader = imageLoader,
          isPaused = uiState.isPaused,
          openUrl = openUrl,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

@Composable
private fun StoryProgressBar(
  storyCount: Int,
  currentIndex: Int,
  progress: Float,
  onSelectStory: (index: Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  // The presenter ticks in steps; easing linearly across each step keeps the bar moving smoothly. Each story
  // gets its own animation, so a new segment starts from empty instead of the previous story's progress.
  val animatedProgress by key(currentIndex) {
    animateFloatAsState(
      targetValue = progress,
      animationSpec = if (progress == 0f) tween(0) else tween(durationMillis = 100, easing = LinearEasing),
      label = "storyProgress",
    )
  }
  Row(
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    modifier = modifier,
  ) {
    repeat(storyCount) { index ->
      val fill = when {
        index < currentIndex -> 1f
        index == currentIndex -> animatedProgress
        else -> 0f
      }
      val storyPosition = stringResource(Res.string.A11Y_YEAR_IN_REVIEW_STORY_POSITION, index + 1, storyCount)
      Box(
        Modifier
          .weight(1f)
          .height(4.dp)
          // Each segment is a button for screen readers, the way they move between stories, while touch moves
          // by tapping the sides of the story.
          .clearAndSetSemantics {
            contentDescription = storyPosition
            role = Role.Button
            selected = index == currentIndex
            onClick {
              onSelectStory(index)
              true
            }
          }
          .clip(CircleShape)
          .background(HedvigTheme.colorScheme.fillTertiary),
      ) {
        Box(
          Modifier
            .fillMaxHeight()
            .fillMaxWidth(fill)
            .background(HedvigTheme.colorScheme.fillPrimary),
        )
      }
    }
  }
}

/** One story. [initialMediaAspectRatio] sizes the media in the first frame, so nothing moves when it loads. */
@Composable
private fun StoryPage(
  story: YearInReviewStory,
  initialMediaAspectRatio: Float?,
  preloadedVideo: PreloadedYearInReviewVideo?,
  imageLoader: ImageLoader,
  isPaused: Boolean,
  openUrl: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var mediaAspectRatio by remember(story.id) { mutableFloatStateOf(initialMediaAspectRatio ?: 1f) }

  val title: @Composable () -> Unit = {
    HedvigText(
      text = story.title,
      color = HedvigTheme.colorScheme.textPrimary,
      style = HedvigTheme.typography.bodySmall,
      modifier = Modifier
        .fillMaxWidth()
        .semantics { heading() },
    )
  }
  val media: (@Composable (Modifier) -> Unit)? = story.media?.let { media ->
    { mediaModifier ->
      StoryMedia(
        media = media,
        preloadedVideo = preloadedVideo,
        imageLoader = imageLoader,
        isPaused = isPaused,
        onAspectRatioKnown = { mediaAspectRatio = it },
        modifier = mediaModifier
          .clip(RoundedCornerShape(16.dp)),
      )
    }
  }
  val text: @Composable () -> Unit = {
    StoryText(description = story.description)
  }
  val actionButton: @Composable () -> Unit = {
    story.action?.let { action ->
      StoryActionButton(action = action, openUrl = openUrl)
    }
  }
  BoxWithConstraints(modifier.padding(16.dp)) {
    val isLandscape = maxWidth > maxHeight || maxWidth >= WideLayoutMinWidth
    val mediaMaxWidth = maxWidth / 2
    if (isLandscape) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxSize(),
      ) {
        media?.invoke(
          Modifier
            .widthIn(max = mediaMaxWidth)
            .aspectRatio(mediaAspectRatio, matchHeightConstraintsFirst = true),
        )
        Column(
          Modifier
            .weight(1f)
            .fillMaxHeight(),
        ) {
          Column(
            Modifier
              .weight(1f)
              .fillMaxWidth()
              .verticalScroll(rememberScrollState()),
          ) {
            title()
            text()
          }
          actionButton()
        }
      }
    } else {
      Column(Modifier.fillMaxSize()) {
        Box(
          Modifier
            .weight(1f)
            .fillMaxWidth(),
        ) {
          StoryContentLayout(
            title = title,
            media = media?.let { { it(Modifier.fillMaxSize()) } },
            mediaAspectRatio = mediaAspectRatio,
            text = text,
            modifier = Modifier.verticalScroll(rememberScrollState()),
          )
        }
        actionButton()
      }
    }
  }
}

/** Wide enough to put the media beside the text even in portrait, as on a tablet. */
private val WideLayoutMinWidth = 600.dp

@Composable
private fun StoryActionButton(action: YearInReviewAction, openUrl: (String) -> Unit) {
  HedvigButton(
    text = action.title,
    onClick = { openUrl(action.url) },
    enabled = true,
    buttonStyle = ButtonDefaults.ButtonStyle.PrimaryAlt,
    modifier = Modifier
      .padding(top = 16.dp)
      .fillMaxWidth(),
  )
}

@Composable
private fun StoryText(description: String, modifier: Modifier = Modifier) {
  HedvigMarkdownText(
    content = description,
    style = HedvigTheme.typography.bodySmall.copy(color = HedvigTheme.colorScheme.textSecondary),
    strongStyle = SpanStyle(color = HedvigTheme.colorScheme.textPrimary),
    modifier = modifier,
  )
}

/**
 * Stacks [media], [title] and [text] from the top. The media spans the full width at [mediaAspectRatio]
 * (width / height), and content taller than the screen is scrolled.
 */
@Composable
private fun StoryContentLayout(
  title: @Composable () -> Unit,
  media: (@Composable () -> Unit)?,
  mediaAspectRatio: Float,
  text: @Composable () -> Unit,
  modifier: Modifier = Modifier,
) {
  Layout(
    contents = listOf(title, media ?: {}, text),
    modifier = modifier,
  ) { (titleMeasurables, mediaMeasurables, textMeasurables), constraints ->
    val width = constraints.maxWidth
    val childConstraints = Constraints(maxWidth = width)
    val titlePlaceables = titleMeasurables.map { it.measure(childConstraints) }
    val textPlaceables = textMeasurables.map { it.measure(childConstraints) }
    val titleHeight = titlePlaceables.sumOf { it.height }
    val textHeight = textPlaceables.sumOf { it.height }
    val hasMedia = mediaMeasurables.isNotEmpty()
    val mediaGap = if (hasMedia) 16.dp.roundToPx() else 0
    val mediaHeight = if (hasMedia) (width / mediaAspectRatio).roundToInt() else 0
    val mediaPlaceables = mediaMeasurables.map { it.measure(Constraints.fixed(width, mediaHeight)) }
    val height = mediaHeight + mediaGap + titleHeight + textHeight
    layout(width, height) {
      var y = 0
      mediaPlaceables.forEach { it.place(0, y) }
      y += mediaHeight + mediaGap
      titlePlaceables.forEach {
        it.place(0, y)
        y += it.height
      }
      textPlaceables.forEach {
        it.place(0, y)
        y += it.height
      }
    }
  }
}

@Composable
private fun StoryMedia(
  media: YearInReviewMedia,
  preloadedVideo: PreloadedYearInReviewVideo?,
  imageLoader: ImageLoader,
  isPaused: Boolean,
  onAspectRatioKnown: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  when (media) {
    is YearInReviewMedia.Image -> AsyncImage(
      model = ImageRequest.Builder(LocalPlatformContext.current).data(media.url).animationLoop(media.loop).build(),
      contentDescription = null,
      imageLoader = imageLoader,
      contentScale = ContentScale.Crop,
      onSuccess = { state ->
        val size = state.painter.intrinsicSize
        if (size.isSpecified && size.width > 0f && size.height > 0f) {
          onAspectRatioKnown(size.width / size.height)
        }
      },
      modifier = modifier,
    )

    is YearInReviewMedia.Video -> Box(modifier.background(HedvigTheme.colorScheme.surfacePrimary)) {
      // Kept as the story opened, so a download finishing while it shows does not restart the player.
      val openedVideo = remember(media.url) { preloadedVideo }
      var isFirstFrameRendered by remember(media.url) { mutableStateOf(false) }
      YearInReviewVideo(
        url = openedVideo?.uri ?: media.url,
        loop = media.loop,
        isPaused = isPaused,
        onAspectRatioKnown = onAspectRatioKnown,
        onFirstFrameRendered = { isFirstFrameRendered = true },
        modifier = Modifier.fillMaxSize(),
      )
      val firstFrameUri = openedVideo?.firstFrameUri
      if (firstFrameUri != null && !isFirstFrameRendered) {
        AsyncImage(
          model = firstFrameUri,
          contentDescription = null,
          imageLoader = imageLoader,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

@HedvigPreview
@Preview(name = "Landscape phone", device = "spec:width=891dp,height=411dp")
@Preview(name = "Tablet", device = "spec:width=800dp,height=1280dp,dpi=240")
@Composable
private fun PreviewYearInReviewScreen(
  @PreviewParameter(YearInReviewUiStatePreviewProvider::class) uiState: YearInReviewUiState,
) {
  HedvigTheme {
    Surface(color = HedvigTheme.colorScheme.backgroundPrimary) {
      YearInReviewScreen(
        uiState = uiState,
        imageLoader = rememberPreviewImageLoader(),
        openUrl = {},
        close = {},
        onEvent = {},
      )
    }
  }
}

private val previewStories = listOf(
  YearInReviewStory(
    id = "0",
    title = "Du har varit med oss i 412 dagar",
    description = "Tack för att du är **medlem hos Hedvig**.",
    media = YearInReviewMedia.Image("https://example.com/first.png", loop = false),
    action = null,
  ),
  YearInReviewStory(
    id = "1",
    title = "Antal hanterade skador",
    description = "**Vi hjälpte till med 29 125 skador under året.** Hela 2 000 fler än förra året, och de " +
      "flesta av dem fick sin ersättning samma dag som de anmälde skadan i appen.",
    media = YearInReviewMedia.Image("https://example.com/second.gif", loop = true),
    action = YearInReviewAction(title = "Läs mer", url = "https://example.com"),
  ),
  YearInReviewStory(
    id = "2",
    title = "Djur-vabb",
    description = "Under året har 71 procent fler valt **Djurförsäkring Premium**, där ersättning för djur-vabb ingår.",
    media = null,
    action = YearInReviewAction(title = "Läs mer", url = "https://example.com"),
  ),
)

private class YearInReviewUiStatePreviewProvider : CollectionPreviewParameterProvider<YearInReviewUiState>(
  listOf(
    YearInReviewUiState.Loading,
    YearInReviewUiState.Failure,
    YearInReviewUiState.Content(stories = previewStories, currentIndex = 0, progress = 0.3f, isPaused = false),
    YearInReviewUiState.Content(stories = previewStories, currentIndex = 1, progress = 0.6f, isPaused = false),
    YearInReviewUiState.Content(stories = previewStories, currentIndex = 2, progress = 1f, isPaused = false),
  ),
)
