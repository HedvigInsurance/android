package com.hedvig.android.experiments

import kotlinx.coroutines.flow.Flow

/**
 * An A/B test the member is bucketed into, in the shape the backend's `experiments` inputs take: both values in
 * SCREAMING_SNAKE_CASE.
 */
data class Experiment(
  val name: String,
  val variant: String,
)

interface ExperimentProvider {
  /**
   * The experiments this member is currently in, to attach to cross-sell queries so the backend can decide what to
   * offer. When the current member's own flag values aren't in hand yet, for example right after a login, it waits
   * up to a few seconds for them and then answers from whatever is known, so a query is delayed a little at most and
   * never blocked. Empty when the member is in no experiment.
   */
  suspend fun activeExperiments(): List<Experiment>

  /**
   * The current member's variant of the experiment called [experimentName], for screens that look different per
   * group. Emits null while the member is in no group of it or their own flag values aren't in hand yet, and emits
   * again whenever the answer changes, so a screen showing the default first may switch once the group is known.
   */
  fun variantOf(experimentName: String): Flow<String?>
}
