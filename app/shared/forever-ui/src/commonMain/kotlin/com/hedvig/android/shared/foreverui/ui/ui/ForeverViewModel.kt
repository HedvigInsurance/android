package com.hedvig.android.shared.foreverui.ui.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import arrow.core.raise.either
import com.eygraber.uri.Uri
import com.hedvig.android.core.buildconstants.HedvigBuildConstants
import com.hedvig.android.core.common.di.ActivityRetainedScope
import com.hedvig.android.core.common.di.HedvigViewModel
import com.hedvig.android.language.LanguageService
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import com.hedvig.android.molecule.public.MoleculePresenter
import com.hedvig.android.molecule.public.MoleculePresenterScope
import com.hedvig.android.molecule.public.MoleculeViewModel
import com.hedvig.android.shared.foreverui.ui.data.ForeverCampaignMessage
import com.hedvig.android.shared.foreverui.ui.data.ForeverData
import com.hedvig.android.shared.foreverui.ui.data.ForeverRepository
import com.hedvig.android.shared.foreverui.ui.data.GetForeverCampaignMessagesUseCase
import com.hedvig.android.shared.foreverui.ui.ui.ForeverEvent.RetryLoadReferralData
import com.hedvig.android.shared.foreverui.ui.ui.ForeverEvent.ShowedReferralCodeSubmissionError
import com.hedvig.android.shared.foreverui.ui.ui.ForeverEvent.SubmitNewReferralCode
import dev.zacsweers.metro.Inject

@Inject
@HedvigViewModel(ActivityRetainedScope::class)
class ForeverViewModel(
  foreverRepository: ForeverRepository,
  getForeverCampaignMessagesUseCase: GetForeverCampaignMessagesUseCase,
  private val languageService: LanguageService,
  private val hedvigBuildConstants: HedvigBuildConstants,
) : MoleculeViewModel<ForeverEvent, ForeverUiState>(
    ForeverUiState.Loading,
    ForeverPresenter(
      foreverRepository = foreverRepository,
      getForeverCampaignMessagesUseCase = getForeverCampaignMessagesUseCase,
    ),
  ) {
  fun referralShareUrl(code: String): String = buildString {
    append(hedvigBuildConstants.urlBaseWeb)
    append("/")
    append(languageService.getLanguage().webPath())
    append("/forever/")
    append(Uri.encode(code))
  }
}

internal class ForeverPresenter(
  private val foreverRepository: ForeverRepository,
  private val getForeverCampaignMessagesUseCase: GetForeverCampaignMessagesUseCase,
) : MoleculePresenter<ForeverEvent, ForeverUiState> {
  @Composable
  override fun MoleculePresenterScope<ForeverEvent>.present(lastState: ForeverUiState): ForeverUiState {
    var currentState by remember { mutableStateOf(lastState) }
    var foreverDataLoadIteration by remember { mutableIntStateOf(0) }
    var referralCodeToSubmit by remember { mutableStateOf<String?>(null) }
    var showSuccessSnackbar by remember { mutableStateOf(false) }
    var campaignMessages by remember {
      mutableStateOf((lastState as? ForeverUiState.Success)?.campaignMessages.orEmpty())
    }

    CollectEvents { event ->
      when (event) {
        ShowedReferralCodeSubmissionError -> {
          val state = currentState as? ForeverUiState.Success ?: return@CollectEvents
          currentState = state.copy(referralCodeErrorMessage = null)
        }

        RetryLoadReferralData -> {
          foreverDataLoadIteration++
        }

        is SubmitNewReferralCode -> {
          referralCodeToSubmit = event.code.trim()
        }

        ForeverEvent.ShowedReferralCodeSuccessfulChangeMessage -> {
          showSuccessSnackbar = false
        }
      }
    }

    LaunchedEffect(foreverDataLoadIteration) {
      val state = currentState
      currentState = if (state !is ForeverUiState.Success) {
        ForeverUiState.Loading
      } else {
        state.copy(reloading = true)
      }
      either {
        val referralsData = foreverRepository.getReferralsData().bind()
        ForeverData(referralsData = referralsData)
      }.fold(
        ifLeft = {
          logcat(priority = LogPriority.INFO) { "Tried to load ForeverData but got error: $it" }
          currentState = ForeverUiState.Error
        },
        ifRight = {
          currentState = ForeverUiState.Success(
            foreverData = it,
            referralCodeLoading = false,
            referralCodeErrorMessage = null,
            reloading = false,
            showReferralCodeSuccessfullyChangedMessage = showSuccessSnackbar,
          )
        },
      )
    }

    LaunchedEffect(foreverDataLoadIteration) {
      campaignMessages = getForeverCampaignMessagesUseCase.invoke().fold(
        ifLeft = {
          logcat(LogPriority.INFO) { "Could not load Forever campaign messages, showing none: $it" }
          emptyList()
        },
        ifRight = { it },
      )
    }

    LaunchedEffect(referralCodeToSubmit) {
      val codeToSubmit = referralCodeToSubmit ?: return@LaunchedEffect
      val state = currentState as? ForeverUiState.Success ?: return@LaunchedEffect
      currentState = state.copy(referralCodeLoading = true)
      foreverRepository.updateCode(codeToSubmit).fold(
        ifLeft = {
          referralCodeToSubmit = null
          currentState = state.copy(
            referralCodeErrorMessage = it,
            referralCodeLoading = false,
            showReferralCodeSuccessfullyChangedMessage = false,
          )
        },
        ifRight = {
          referralCodeToSubmit = null
          showSuccessSnackbar = true
          currentState = state.copy(referralCodeLoading = false)
          foreverDataLoadIteration++ // Trigger a refetch of the data to update the campaign code
        },
      )
    }
    return when (val state = currentState) {
      ForeverUiState.Error, ForeverUiState.Loading -> state

      is ForeverUiState.Success -> state.copy(
        showReferralCodeSuccessfullyChangedMessage = showSuccessSnackbar,
        campaignMessages = campaignMessages,
      )
    }
  }
}

sealed interface ForeverEvent {
  data object ShowedReferralCodeSubmissionError : ForeverEvent

  data class SubmitNewReferralCode(val code: String) : ForeverEvent

  data object RetryLoadReferralData : ForeverEvent

  data object ShowedReferralCodeSuccessfulChangeMessage : ForeverEvent
}

sealed interface ForeverUiState {
  data object Loading : ForeverUiState

  data object Error : ForeverUiState

  data class Success(
    val foreverData: ForeverData?,
    val referralCodeLoading: Boolean,
    val reloading: Boolean,
    val referralCodeErrorMessage: ForeverRepository.ReferralError?,
    val showReferralCodeSuccessfullyChangedMessage: Boolean,
    val campaignMessages: List<ForeverCampaignMessage> = emptyList(),
  ) : ForeverUiState
}
