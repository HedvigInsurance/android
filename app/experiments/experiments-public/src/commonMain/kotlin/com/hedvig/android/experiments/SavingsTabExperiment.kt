package com.hedvig.android.experiments

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The A/B test of the Spara (savings) tab against today's Forever tab. Variants are `FOREVER` (control) and
 * [SAVINGS]. Anything but [SAVINGS], including not knowing the group yet, shows today's Forever tab.
 */
object SavingsTabExperiment {
  const val NAME = "SAVINGS_TAB"
  const val FOREVER = "FOREVER"
  const val SAVINGS = "SAVINGS"

  fun isSavingsTabShown(experimentProvider: ExperimentProvider): Flow<Boolean> {
    return experimentProvider.variantOf(NAME).map { it == SAVINGS }.distinctUntilChanged()
  }
}
