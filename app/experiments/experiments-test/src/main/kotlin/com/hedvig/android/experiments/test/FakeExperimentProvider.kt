package com.hedvig.android.experiments.test

import com.hedvig.android.experiments.Experiment
import com.hedvig.android.experiments.ExperimentProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class FakeExperimentProvider(
  var experiments: List<Experiment> = emptyList(),
) : ExperimentProvider {
  /** The variant per experiment name that [variantOf] reports. */
  val variants = MutableStateFlow<Map<String, String>>(emptyMap())

  override suspend fun activeExperiments(): List<Experiment> = experiments

  override fun variantOf(experimentName: String): Flow<String?> =
    variants.map { it[experimentName] }.distinctUntilChanged()
}
