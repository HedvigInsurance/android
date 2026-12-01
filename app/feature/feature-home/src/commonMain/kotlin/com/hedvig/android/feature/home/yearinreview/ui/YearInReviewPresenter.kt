package com.hedvig.android.feature.home.yearinreview.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import com.hedvig.android.feature.home.yearinreview.data.GetYearInReviewUseCase
import com.hedvig.android.feature.home.yearinreview.data.YearInReviewStory
import com.hedvig.android.featureflags.FeatureManager
import com.hedvig.android.featureflags.flags.Feature
import com.hedvig.android.molecule.public.MoleculePresenter
import com.hedvig.android.molecule.public.MoleculePresenterScope
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

internal val StoryDuration: Duration = 7.seconds
private const val ProgressSteps = 100

internal class YearInReviewPresenter(
  private val getYearInReviewUseCase: GetYearInReviewUseCase,
  private val featureManager: FeatureManager,
) : MoleculePresenter<YearInReviewEvent, YearInReviewUiState> {
  @Composable
  override fun MoleculePresenterScope<YearInReviewEvent>.present(lastState: YearInReviewUiState): YearInReviewUiState {
    var loadIteration by remember { mutableIntStateOf(0) }
    var stories: List<YearInReviewStory>? by remember {
      mutableStateOf((lastState as? YearInReviewUiState.Content)?.stories)
    }
    var hasError by remember { mutableStateOf(false) }
    var currentIndex by remember { mutableIntStateOf((lastState as? YearInReviewUiState.Content)?.currentIndex ?: 0) }
    var progress by remember { mutableFloatStateOf((lastState as? YearInReviewUiState.Content)?.progress ?: 0f) }
    // A first start is paused until the screen can show the stories. A restart that already has them carries on,
    // since the screen showing them does not ask to resume again.
    var isPaused by remember { mutableStateOf(lastState !is YearInReviewUiState.Content) }
    // Separate from isPaused, so coming back to the screen does not end a long press the member is still holding.
    var isVisible by remember { mutableStateOf(true) }
    // Bumped to restart the current story's timer when the index itself does not change.
    var restartCount by remember { mutableIntStateOf(0) }
    var storyDuration by remember { mutableStateOf(StoryDuration) }

    CollectEvents { event ->
      val lastIndex = stories?.lastIndex ?: -1
      when (event) {
        YearInReviewEvent.Next -> {
          if (currentIndex < lastIndex) {
            Snapshot.withMutableSnapshot {
              currentIndex++
              progress = 0f
            }
          }
        }

        YearInReviewEvent.Previous -> {
          if (lastIndex >= 0) {
            Snapshot.withMutableSnapshot {
              if (currentIndex > 0) currentIndex--
              progress = 0f
              restartCount++
            }
          }
        }

        YearInReviewEvent.Pause -> {
          isPaused = true
        }

        YearInReviewEvent.Resume -> {
          isPaused = false
        }

        is YearInReviewEvent.SetVisible -> {
          isVisible = event.isVisible
        }

        is YearInReviewEvent.GoTo -> {
          if (event.index in 0..lastIndex) {
            Snapshot.withMutableSnapshot {
              currentIndex = event.index
              progress = 0f
              restartCount++
            }
          }
        }

        is YearInReviewEvent.SetStoryDuration -> {
          storyDuration = event.duration
        }

        YearInReviewEvent.Retry -> {
          loadIteration++
        }
      }
    }

    val isEnabled: Boolean? by remember { featureManager.isFeatureEnabled(Feature.YEAR_IN_REVIEW) }
      .collectAsState(null)

    LaunchedEffect(loadIteration, isEnabled) {
      if (isEnabled != true || stories != null) return@LaunchedEffect
      hasError = false
      getYearInReviewUseCase.invoke().fold(
        ifLeft = { hasError = true },
        ifRight = { yearInReview -> stories = yearInReview.stories },
      )
    }

    val loadedStories = stories
    val isHeld = isPaused || !isVisible
    LaunchedEffect(loadedStories, currentIndex, isHeld, restartCount, storyDuration) {
      if (loadedStories == null || isHeld) return@LaunchedEffect
      // An infinite duration leaves each story up until the member moves on.
      if (storyDuration.isInfinite()) return@LaunchedEffect
      val stepDuration = storyDuration / ProgressSteps
      var step = (progress * ProgressSteps).toInt()
      while (step < ProgressSteps) {
        delay(stepDuration)
        step++
        progress = step.toFloat() / ProgressSteps
      }
      if (currentIndex < loadedStories.lastIndex) {
        Snapshot.withMutableSnapshot {
          currentIndex++
          progress = 0f
        }
      }
    }

    return when {
      isEnabled == false -> YearInReviewUiState.Unavailable

      loadedStories != null -> YearInReviewUiState.Content(
        stories = loadedStories,
        currentIndex = currentIndex,
        progress = progress,
        isPaused = isHeld,
      )

      hasError -> YearInReviewUiState.Failure

      else -> YearInReviewUiState.Loading
    }
  }
}

internal sealed interface YearInReviewEvent {
  data object Next : YearInReviewEvent

  data object Previous : YearInReviewEvent

  data object Pause : YearInReviewEvent

  data object Resume : YearInReviewEvent

  /** Whether the screen is in front of the member. The timer only runs while it is. */
  data class SetVisible(val isVisible: Boolean) : YearInReviewEvent

  data object Retry : YearInReviewEvent

  data class GoTo(val index: Int) : YearInReviewEvent

  /** How long each story stays up before moving on by itself. */
  data class SetStoryDuration(val duration: Duration) : YearInReviewEvent
}

internal sealed interface YearInReviewUiState {
  data object Loading : YearInReviewUiState

  data object Failure : YearInReviewUiState

  /** The year in review is turned off, so the screen has nothing to show. */
  data object Unavailable : YearInReviewUiState

  data class Content(
    val stories: List<YearInReviewStory>,
    val currentIndex: Int,
    /** How far the current story's timer has run, from 0 to 1. */
    val progress: Float,
    val isPaused: Boolean,
  ) : YearInReviewUiState {
    val currentStory: YearInReviewStory = stories[currentIndex]
  }
}
