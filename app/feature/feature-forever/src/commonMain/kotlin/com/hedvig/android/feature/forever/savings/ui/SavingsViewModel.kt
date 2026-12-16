package com.hedvig.android.feature.forever.savings.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import arrow.fx.coroutines.parZip
import com.hedvig.android.core.common.di.ActivityRetainedScope
import com.hedvig.android.core.common.di.HedvigViewModel
import com.hedvig.android.core.tracking.EventTrackingClient
import com.hedvig.android.crosssells.CrossSellSheetData
import com.hedvig.android.crosssells.CrossSellUserFlow
import com.hedvig.android.crosssells.trackCrossSellClicked
import com.hedvig.android.crosssells.trackCrossSellShown
import com.hedvig.android.experiments.SavingsTabExperiment
import com.hedvig.android.feature.forever.savings.data.BundleState
import com.hedvig.android.feature.forever.savings.data.GetSavingsCrossSellsUseCase
import com.hedvig.android.feature.forever.savings.data.SavingsOverview
import com.hedvig.android.feature.forever.savings.data.SavingsRepository
import com.hedvig.android.feature.forever.savings.data.toOverview
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import com.hedvig.android.molecule.public.MoleculePresenter
import com.hedvig.android.molecule.public.MoleculePresenterScope
import com.hedvig.android.molecule.public.MoleculeViewModel
import com.hedvig.android.shared.foreverui.ui.data.ForeverCampaignMessage
import com.hedvig.android.shared.foreverui.ui.data.GetForeverCampaignMessagesUseCase
import dev.zacsweers.metro.Inject
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@Inject
@HedvigViewModel(ActivityRetainedScope::class)
internal class SavingsViewModel(
  savingsRepository: SavingsRepository,
  getSavingsCrossSellsUseCase: GetSavingsCrossSellsUseCase,
  getForeverCampaignMessagesUseCase: GetForeverCampaignMessagesUseCase,
  eventTrackingClient: EventTrackingClient,
  clock: Clock,
) : MoleculeViewModel<SavingsEvent, SavingsUiState>(
    SavingsUiState.Loading,
    SavingsPresenter(
      savingsRepository,
      getSavingsCrossSellsUseCase,
      getForeverCampaignMessagesUseCase,
      eventTrackingClient,
      clock,
    ),
  )

internal sealed interface SavingsEvent {
  data object Retry : SavingsEvent

  /** The tab came on screen. Sent on every visit, since the test counts members from their first one. */
  data object Opened : SavingsEvent

  data object BundleCardClicked : SavingsEvent

  data object InviteCardClicked : SavingsEvent

  data class CrossSellShown(val offerId: String, val offerUrl: String) : SavingsEvent

  data class CrossSellClicked(val offerId: String, val offerUrl: String) : SavingsEvent
}

internal sealed interface SavingsUiState {
  data object Loading : SavingsUiState

  data object Error : SavingsUiState

  data class Content(
    val overview: SavingsOverview,
    val campaignMessages: List<ForeverCampaignMessage>,
    /** Null hides the bundle card's button, as there is nothing to offer. */
    val crossSells: CrossSellSheetData?,
    val reloading: Boolean = false,
  ) : SavingsUiState
}

internal class SavingsPresenter(
  private val savingsRepository: SavingsRepository,
  private val getSavingsCrossSellsUseCase: GetSavingsCrossSellsUseCase,
  private val getForeverCampaignMessagesUseCase: GetForeverCampaignMessagesUseCase,
  private val eventTrackingClient: EventTrackingClient,
  private val clock: Clock,
) : MoleculePresenter<SavingsEvent, SavingsUiState> {
  @Composable
  override fun MoleculePresenterScope<SavingsEvent>.present(lastState: SavingsUiState): SavingsUiState {
    var state by remember { mutableStateOf(lastState) }
    var loadIteration by remember { mutableIntStateOf(0) }
    var campaignMessages by remember {
      mutableStateOf((lastState as? SavingsUiState.Content)?.campaignMessages.orEmpty())
    }

    CollectEvents { event ->
      when (event) {
        SavingsEvent.Retry -> {
          loadIteration++
        }

        SavingsEvent.Opened -> {
          eventTrackingClient.trackEvent(
            name = "savings_tab_opened",
            parameters = mapOf("variant" to SavingsTabExperiment.SAVINGS),
          )
        }

        SavingsEvent.BundleCardClicked -> {
          eventTrackingClient.trackEvent(
            name = "savings_bundle_card_clicked",
            parameters = mapOf("bundle_state" to (state as? SavingsUiState.Content)?.overview?.bundle?.analyticsValue),
          )
        }

        SavingsEvent.InviteCardClicked -> {
          eventTrackingClient.trackEvent("savings_invite_card_clicked")
        }

        is SavingsEvent.CrossSellShown -> {
          eventTrackingClient.trackCrossSellShown(CrossSellUserFlow.SAVINGS, event.offerId, event.offerUrl)
        }

        is SavingsEvent.CrossSellClicked -> {
          eventTrackingClient.trackCrossSellClicked(CrossSellUserFlow.SAVINGS, event.offerId, event.offerUrl)
        }
      }
    }

    LaunchedEffect(loadIteration) {
      val current = state
      state = if (current is SavingsUiState.Content) current.copy(reloading = true) else SavingsUiState.Loading
      val (savingsData, crossSells) = parZip(
        { savingsRepository.savingsData() },
        { getSavingsCrossSellsUseCase.invoke() },
      ) { savingsData, crossSells -> savingsData to crossSells }
      state = savingsData.fold(
        ifLeft = {
          logcat(LogPriority.INFO) { "Savings tab failed to load: $it" }
          SavingsUiState.Error
        },
        ifRight = { data ->
          val today = clock.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
          SavingsUiState.Content(
            overview = data.toOverview(today),
            campaignMessages = campaignMessages,
            crossSells = crossSells.getOrNull()?.takeUnless { it.isEmpty },
          )
        },
      )
    }

    LaunchedEffect(loadIteration) {
      getForeverCampaignMessagesUseCase.invoke().onRight { campaignMessages = it }
    }

    return when (val current = state) {
      is SavingsUiState.Content -> current.copy(campaignMessages = campaignMessages)
      else -> current
    }
  }
}

private val BundleState.analyticsValue: String
  get() = when (this) {
    BundleState.None -> "none"
    is BundleState.Active -> "active"
    is BundleState.Pending -> "pending"
  }
