package com.hedvig.android.feature.home.home.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import arrow.core.Either
import arrow.core.getOrElse
import com.hedvig.android.apollo.ApolloOperationError
import com.hedvig.android.core.common.ApplicationScope
import com.hedvig.android.core.tracking.EventTrackingClient
import com.hedvig.android.core.uidata.UiMoney
import com.hedvig.android.crosssells.CrossSellSheetData
import com.hedvig.android.crosssells.CrossSellUserFlow
import com.hedvig.android.crosssells.trackCrossSellClicked
import com.hedvig.android.crosssells.trackCrossSellShown
import com.hedvig.android.data.addons.data.AddonBannerInfo
import com.hedvig.android.data.claimintent.DeleteClaimIntentDraftUseCase
import com.hedvig.android.data.contract.CrossSell
import com.hedvig.android.data.paying.member.GetMemberTypeUseCase
import com.hedvig.android.data.paying.member.MemberType
import com.hedvig.android.feature.home.home.data.DismissedShopSessionsStorage
import com.hedvig.android.feature.home.home.data.GetHomeDataUseCase
import com.hedvig.android.feature.home.home.data.HomeData
import com.hedvig.android.feature.home.home.data.OngoingShopSession
import com.hedvig.android.feature.home.home.data.SeenImportantMessagesStorage
import com.hedvig.android.feature.home.yearinreview.data.IsYearInReviewAvailableUseCase
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import com.hedvig.android.memberquickactions.GetMemberQuickActionsUseCase
import com.hedvig.android.memberquickactions.QuickAction
import com.hedvig.android.memberquickactions.QuickActionsSource
import com.hedvig.android.memberquickactions.QuickLinkDestination
import com.hedvig.android.memberreminders.MemberReminders
import com.hedvig.android.molecule.public.MoleculePresenter
import com.hedvig.android.molecule.public.MoleculePresenterScope
import com.hedvig.android.notification.badge.data.crosssell.home.CrossSellHomeNotificationService
import com.hedvig.android.ui.emergency.FirstVetSection
import kotlin.time.Clock
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

internal class HomePresenter(
  private val getHomeDataUseCase: GetHomeDataUseCase,
  private val seenImportantMessagesStorage: SeenImportantMessagesStorage,
  private val crossSellHomeNotificationService: CrossSellHomeNotificationService,
  private val applicationScope: ApplicationScope,
  private val isProduction: Boolean,
  private val deleteClaimIntentDraftUseCase: DeleteClaimIntentDraftUseCase,
  private val getMemberQuickActionsUseCase: GetMemberQuickActionsUseCase,
  private val dismissedShopSessionsStorage: DismissedShopSessionsStorage,
  private val getMemberTypeUseCase: GetMemberTypeUseCase,
  private val eventTrackingClient: EventTrackingClient,
  private val isYearInReviewAvailableUseCase: IsYearInReviewAvailableUseCase,
  private val clock: Clock,
) : MoleculePresenter<HomeEvent, HomeUiState> {
  @Composable
  override fun MoleculePresenterScope<HomeEvent>.present(lastState: HomeUiState): HomeUiState {
    var hasError by remember { mutableStateOf(false) }
    var isReloading by remember { mutableStateOf(lastState.isReloading) }
    var successData: SuccessData? by remember { mutableStateOf(SuccessData.fromLastState(lastState)) }
    var loadIteration by remember { mutableIntStateOf(0) }
    var crossSellToolTipShownEpochDay by remember { mutableStateOf<Long?>(null) }
    val alreadySeenImportantMessages: List<String>
      by seenImportantMessagesStorage.seenMessages.collectAsState()
    val isYearInReviewAvailable by remember(loadIteration) {
      isYearInReviewAvailableUseCase.invoke(forceNetworkFetch = loadIteration != 0)
    }.collectAsState(false)

    CollectEvents { homeEvent: HomeEvent ->
      when (homeEvent) {
        HomeEvent.RefreshData -> {
          loadIteration++
        }

        is HomeEvent.MarkMessageAsSeen -> {
          seenImportantMessagesStorage.markMessageAsSeen(homeEvent.messageId)
        }

        HomeEvent.MarkCardCrossSellsAsSeen -> {
          applicationScope.launch {
            crossSellHomeNotificationService.markAsSeen()
          }
        }

        is HomeEvent.CrossSellToolTipShown -> {
          crossSellToolTipShownEpochDay = homeEvent.epochDay
        }

        is HomeEvent.DismissOngoingShopSession -> {
          applicationScope.launch {
            dismissedShopSessionsStorage.dismiss(homeEvent.sessionId)
          }
        }

        is HomeEvent.DeleteDraftClaim -> {
          launch {
            deleteClaimIntentDraftUseCase.invoke(homeEvent.draftId).fold(
              ifLeft = { logcat(LogPriority.ERROR) { "Failed to delete draft claim: $it" } },
              ifRight = { loadIteration++ },
            )
          }
        }

        is HomeEvent.CrossSellShown -> {
          eventTrackingClient.trackCrossSellShown(homeEvent.userFlow, homeEvent.offerId, homeEvent.offerUrl)
        }

        is HomeEvent.CrossSellClicked -> {
          eventTrackingClient.trackCrossSellClicked(homeEvent.userFlow, homeEvent.offerId, homeEvent.offerUrl)
        }
      }
    }
    LaunchedEffect(crossSellToolTipShownEpochDay) {
      val epochDay = crossSellToolTipShownEpochDay
      if (epochDay != null) {
        crossSellHomeNotificationService.setLastEpochDayNewRecommendationNotificationWasShown(
          epochDay,
        )
      }
    }
    LaunchedEffect(loadIteration) {
      val forceNetworkFetch = loadIteration != 0
      Snapshot.withMutableSnapshot {
        isReloading = true
        hasError = false
      }
      combine(
        getHomeDataUseCase.invoke(forceNetworkFetch),
        crossSellHomeNotificationService.showRedDotNotification(),
        crossSellHomeNotificationService.getLastEpochDayNewRecommendationNotificationWasShown(),
      ) { homeResult: Either<ApolloOperationError, HomeData>, showRedDot: Boolean, epochDay: Long? ->
        val today = clock.now().toLocalDateTime(TimeZone.currentSystemDefault()).date.toEpochDays()
        homeResult to CrossSellRecommendationNotification(
          hasUnreadRecommendation = showRedDot,
          showToolTip = showRedDot && epochDay != today,
        )
      }.collectLatest {
        (
          homeResult: Either<ApolloOperationError, HomeData>,
          crossSellNotification: CrossSellRecommendationNotification,
        ),
        ->
        homeResult.fold(
          ifLeft = {
            Snapshot.withMutableSnapshot {
              hasError = true
              isReloading = false
              successData = null
            }
          },
        ) { homeData: HomeData ->
          val isQasaOnlyMember = getMemberTypeUseCase.invoke().getOrNull() == MemberType.QASA_ONLY_MEMBER
          val quickActions = getMemberQuickActionsUseCase.invoke(QuickActionsSource.HOME)
            .getOrElse { emptyList() }
            .filterNot { quickAction ->
              isQasaOnlyMember &&
                quickAction is QuickAction.StandaloneQuickLink &&
                quickAction.quickLinkDestination == QuickLinkDestination.OuterDestination.QuickLinkUpcomingPayment
            }
          Snapshot.withMutableSnapshot {
            hasError = false
            isReloading = false
            successData = SuccessData.fromHomeData(homeData, crossSellNotification, quickActions)
          }
        }
      }
    }

    return if (hasError) {
      HomeUiState.Error(null)
    } else {
      @Suppress("NAME_SHADOWING")
      val successData = successData
      return if (successData == null) {
        HomeUiState.Loading
      } else {
        HomeUiState.Success(
          isReloading = isReloading,
          homeText = successData.homeText,
          claimStatusCardsData = successData.claimStatusCardsData,
          memberReminders = successData.memberReminders,
          overdueManualCharge = successData.overdueManualCharge,
          veryImportantMessages = successData.veryImportantMessages.filter {
            !alreadySeenImportantMessages.contains(it.id)
          },
          isHelpCenterEnabled = successData.showHelpCenter,
          quickActions = successData.quickActions,
          hasUnseenChatMessages = successData.hasUnseenChatMessages,
          chatAction = successData.chatAction,
          firstVetAction = successData.firstVetAction,
          crossSellsAction = successData.crossSellsAction,
          yearInReviewAction = if (isYearInReviewAvailable) HomeTopBarAction.YearInReviewAction else null,
          addonBannerInfos = successData.addonBannerInfos,
          isProduction = isProduction,
          discoverCrossSells = successData.discoverCrossSells,
          ongoingShopSessions = successData.ongoingShopSessions,
          firstName = successData.firstName,
          draftClaim = successData.draftClaim,
        )
      }
    }
  }
}

internal sealed interface HomeEvent {
  data object RefreshData : HomeEvent

  data class MarkMessageAsSeen(val messageId: String) : HomeEvent

  data object MarkCardCrossSellsAsSeen : HomeEvent

  data class CrossSellToolTipShown(val epochDay: Long) : HomeEvent

  data class DeleteDraftClaim(val draftId: String) : HomeEvent

  data class DismissOngoingShopSession(val sessionId: String) : HomeEvent

  /** A cross-sell offer was on screen. [userFlow] says which of home's two cross-sell surfaces it sat on. */
  data class CrossSellShown(val userFlow: CrossSellUserFlow, val offerId: String, val offerUrl: String) : HomeEvent

  /** The member took a cross-sell offer. [userFlow] says which of home's two cross-sell surfaces it sat on. */
  data class CrossSellClicked(val userFlow: CrossSellUserFlow, val offerId: String, val offerUrl: String) : HomeEvent
}

internal sealed interface HomeUiState {
  val isReloading: Boolean
    get() = false

  val hasUnseenChatMessages: Boolean
    get() = false

  data class Success(
    override val isReloading: Boolean = false,
    val homeText: HomeText,
    val claimStatusCardsData: HomeData.ClaimStatusCardsData?,
    val veryImportantMessages: List<HomeData.VeryImportantMessage>,
    val memberReminders: MemberReminders,
    val overdueManualCharge: UiMoney? = null,
    val chatAction: HomeTopBarAction.ChatAction?,
    val firstVetAction: HomeTopBarAction.FirstVetAction?,
    val crossSellsAction: HomeTopBarAction.CrossSellsAction?,
    val yearInReviewAction: HomeTopBarAction.YearInReviewAction? = null,
    val addonBannerInfos: List<AddonBannerInfo>,
    val isProduction: Boolean,
    val isHelpCenterEnabled: Boolean,
    val quickActions: List<QuickAction>,
    override val hasUnseenChatMessages: Boolean,
    val discoverCrossSells: List<CrossSell> = emptyList(),
    val ongoingShopSessions: List<OngoingShopSession> = emptyList(),
    val firstName: String = "",
    val draftClaim: HomeData.DraftClaim?,
  ) : HomeUiState

  data class Error(val message: String?) : HomeUiState

  data object Loading : HomeUiState
}

private data class SuccessData(
  val homeText: HomeText,
  val claimStatusCardsData: HomeData.ClaimStatusCardsData?,
  val veryImportantMessages: List<HomeData.VeryImportantMessage>,
  val memberReminders: MemberReminders,
  val overdueManualCharge: UiMoney?,
  val showHelpCenter: Boolean,
  val quickActions: List<QuickAction>,
  val chatAction: HomeTopBarAction.ChatAction?,
  val firstVetAction: HomeTopBarAction.FirstVetAction?,
  val crossSellsAction: HomeTopBarAction.CrossSellsAction?,
  val hasUnseenChatMessages: Boolean,
  val addonBannerInfos: List<AddonBannerInfo>,
  val discoverCrossSells: List<CrossSell>,
  val ongoingShopSessions: List<OngoingShopSession>,
  val firstName: String,
  val draftClaim: HomeData.DraftClaim?,
) {
  companion object {
    fun fromLastState(lastState: HomeUiState): SuccessData? {
      if (lastState !is HomeUiState.Success) return null
      return SuccessData(
        homeText = lastState.homeText,
        claimStatusCardsData = lastState.claimStatusCardsData,
        veryImportantMessages = lastState.veryImportantMessages,
        memberReminders = lastState.memberReminders,
        overdueManualCharge = lastState.overdueManualCharge,
        showHelpCenter = lastState.isHelpCenterEnabled,
        quickActions = lastState.quickActions,
        crossSellsAction = lastState.crossSellsAction,
        firstVetAction = lastState.firstVetAction,
        hasUnseenChatMessages = lastState.hasUnseenChatMessages,
        addonBannerInfos = lastState.addonBannerInfos,
        chatAction = lastState.chatAction,
        discoverCrossSells = lastState.discoverCrossSells,
        ongoingShopSessions = lastState.ongoingShopSessions,
        firstName = lastState.firstName,
        draftClaim = lastState.draftClaim,
      )
    }

    fun fromHomeData(
      homeData: HomeData,
      crossSellRecommendationNotification: CrossSellRecommendationNotification,
      quickActions: List<QuickAction>,
    ): SuccessData {
      val crossSellsAction = if (!homeData.crossSells.isEmpty) {
        HomeTopBarAction.CrossSellsAction(homeData.crossSells, crossSellRecommendationNotification)
      } else {
        null
      }

      val firstVetAction = if (homeData.firstVetSections.isNotEmpty()) {
        HomeTopBarAction.FirstVetAction(homeData.firstVetSections)
      } else {
        null
      }
      return SuccessData(
        homeText = when (homeData.contractStatus) {
          HomeData.ContractStatus.Active -> HomeText.Active

          is HomeData.ContractStatus.ActiveInFuture -> HomeText.ActiveInFuture(
            homeData.contractStatus.futureInceptionDate,
          )

          HomeData.ContractStatus.Terminated -> HomeText.Terminated

          HomeData.ContractStatus.Pending -> HomeText.Pending

          HomeData.ContractStatus.Switching -> HomeText.Switching

          HomeData.ContractStatus.Unknown -> HomeText.Active
        },
        claimStatusCardsData = homeData.claimStatusCardsData,
        veryImportantMessages = homeData.veryImportantMessages,
        memberReminders = homeData.memberReminders.copy(
          enableNotifications = null,
        ),
        overdueManualCharge = homeData.overdueManualCharge,
        showHelpCenter = homeData.showHelpCenter,
        quickActions = quickActions,
        firstVetAction = firstVetAction,
        crossSellsAction = crossSellsAction,
        hasUnseenChatMessages = homeData.hasUnseenChatMessages,
        addonBannerInfos = homeData.addonBannerInfos,
        chatAction = if (homeData.showChatIcon) HomeTopBarAction.ChatAction else null,
        discoverCrossSells = homeData.discoverCrossSells,
        ongoingShopSessions = homeData.ongoingShopSessions,
        firstName = homeData.firstName,
        draftClaim = homeData.draftClaim,
      )
    }
  }
}

sealed interface HomeText {
  data object Active : HomeText

  data object Terminated : HomeText

  data class ActiveInFuture(val inception: LocalDate) : HomeText

  data object Pending : HomeText

  data object Switching : HomeText
}

sealed interface HomeTopBarAction {
  data object ChatAction : HomeTopBarAction

  data object YearInReviewAction : HomeTopBarAction

  data class FirstVetAction(
    val sections: List<FirstVetSection>,
  ) : HomeTopBarAction

  data class CrossSellsAction(
    val crossSells: CrossSellSheetData,
    val crossSellRecommendationNotification: CrossSellRecommendationNotification,
  ) : HomeTopBarAction
}

data class CrossSellRecommendationNotification(
  val hasUnreadRecommendation: Boolean, // show red dot
  val showToolTip: Boolean,
)
