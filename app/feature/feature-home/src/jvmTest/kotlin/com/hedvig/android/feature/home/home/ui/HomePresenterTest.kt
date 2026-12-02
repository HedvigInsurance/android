package com.hedvig.android.feature.home.home.ui

import app.cash.turbine.Turbine
import arrow.core.Either
import arrow.core.left
import arrow.core.nonEmptyListOf
import arrow.core.right
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import assertk.assertions.prop
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.hedvig.android.apollo.ApolloOperationError
import com.hedvig.android.core.common.ApplicationScope
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.core.tracking.test.FakeEventTrackingClient
import com.hedvig.android.core.uidata.UiCurrencyCode
import com.hedvig.android.core.uidata.UiMoney
import com.hedvig.android.crosssells.CrossSellSheetData
import com.hedvig.android.crosssells.CrossSellUserFlow
import com.hedvig.android.crosssells.RecommendedAddon
import com.hedvig.android.crosssells.RecommendedCrossSell
import com.hedvig.android.data.claimintent.DeleteClaimIntentDraftUseCase
import com.hedvig.android.data.contract.CrossSell
import com.hedvig.android.data.contract.ImageAsset
import com.hedvig.android.data.paying.member.GetMemberTypeUseCase
import com.hedvig.android.data.paying.member.MemberType
import com.hedvig.android.feature.home.home.data.FakeDismissedShopSessionsStorage
import com.hedvig.android.feature.home.home.data.GetHomeDataUseCase
import com.hedvig.android.feature.home.home.data.HomeData
import com.hedvig.android.feature.home.home.data.OngoingShopSession
import com.hedvig.android.feature.home.home.data.SeenImportantMessagesStorageImpl
import com.hedvig.android.feature.home.yearinreview.data.IsYearInReviewAvailableUseCase
import com.hedvig.android.logger.TestLogcatLoggingRule
import com.hedvig.android.memberquickactions.GetMemberQuickActionsUseCase
import com.hedvig.android.memberquickactions.QuickAction
import com.hedvig.android.memberquickactions.QuickActionsSource
import com.hedvig.android.memberquickactions.QuickLinkDestination
import com.hedvig.android.memberreminders.MemberReminder
import com.hedvig.android.memberreminders.MemberReminders
import com.hedvig.android.molecule.test.test
import com.hedvig.android.notification.badge.data.crosssell.home.CrossSellHomeNotificationService
import com.hedvig.android.shared.partners.deflect.DeflectData
import com.hedvig.android.test.clock.TestClock
import com.hedvig.android.ui.claimstatus.model.ClaimStatusCardUiState
import com.hedvig.android.ui.emergency.FirstVetSection
import hedvig.resources.HC_QUICK_ACTIONS_CHANGE_ADDRESS_SUBTITLE
import hedvig.resources.HC_QUICK_ACTIONS_CHANGE_ADDRESS_TITLE
import hedvig.resources.HC_QUICK_ACTIONS_EDIT_INSURANCE_SUBTITLE
import hedvig.resources.HC_QUICK_ACTIONS_EDIT_INSURANCE_TITLE
import hedvig.resources.HC_QUICK_ACTIONS_SICK_ABROAD_SUBTITLE
import hedvig.resources.HC_QUICK_ACTIONS_SICK_ABROAD_TITLE
import hedvig.resources.HC_QUICK_ACTIONS_TRAVEL_CERTIFICATE
import hedvig.resources.HC_QUICK_ACTIONS_TRAVEL_CERTIFICATE_SUBTITLE
import hedvig.resources.HC_QUICK_ACTIONS_UPGRADE_COVERAGE_SUBTITLE
import hedvig.resources.HC_QUICK_ACTIONS_UPGRADE_COVERAGE_TITLE
import hedvig.resources.HOME_QUICK_ACTIONS_UPCOMING_PAYMENT
import hedvig.resources.Res
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(TestParameterInjector::class)
internal class HomePresenterTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()
  val testCrossSell = RecommendedCrossSell(
    crossSell = CrossSell(
      "id",
      "title",
      "subtitle",
      "url",
      ImageAsset("", "", ""),
      ImageAsset("", "", ""),
      buttonText = "See price",
    ),
    bannerText = "50% discount the first year",
    buttonText = "Explore offer",
    discountText = "-50%",
    buttonDescription = "Limited time offer",
    backgroundPillowImages = null,
    bundleProgress = null,
  )

  val testAddon = RecommendedAddon(
    id = "addonId",
    title = "Travel Insurance Plus",
    buttonText = "See offer",
    description = "For a safer trip abroad",
    deepLink = "https://hedvig.com/addon",
    bannerText = "Add extra safety when traveling",
    benefits = listOf("Travel up to 60 days in a row"),
    pillowImageSmall = "smallSrc",
    pillowImageLarge = "largeSrc",
  )

  @Test
  fun `asking to refresh successfully asks for a fetch from the network`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )

    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)
      assertThat(getHomeDataUseCase.forceNetworkFetchTurbine.awaitItem()).isFalse()

      getHomeDataUseCase.responseTurbine.add(ApolloOperationError.OperationError.Other("").left())
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Error>()

      sendEvent(HomeEvent.RefreshData)
      assertThat(getHomeDataUseCase.forceNetworkFetchTurbine.awaitItem()).isTrue()
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Loading>()

      getHomeDataUseCase.responseTurbine.add(ApolloOperationError.OperationError.Other("").left())
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Error>()
    }
  }

  @Test
  fun `refreshing checks again from the network whether the year in review is available`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val isYearInReviewAvailableUseCase = FakeIsYearInReviewAvailableUseCase { forceNetworkFetch -> forceNetworkFetch }
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      isYearInReviewAvailableUseCase,
      TestClock(),
    )

    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)
      getHomeDataUseCase.responseTurbine.add(someIrrelevantHomeDataInstance.right())
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Success>()
        .prop(HomeUiState.Success::yearInReviewAction)
        .isNull()

      sendEvent(HomeEvent.RefreshData)
      getHomeDataUseCase.responseTurbine.add(someIrrelevantHomeDataInstance.right())
      while (true) {
        val item = awaitItem()
        if (item is HomeUiState.Success && item.yearInReviewAction != null) break
      }
      assertThat(isYearInReviewAvailableUseCase.forceNetworkFetches).isEqualTo(listOf(false, true))
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `getting a failed response and retrying, should result in a successful state`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )

    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(ApolloOperationError.OperationError.Other("").left())
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Error>()

      sendEvent(HomeEvent.RefreshData)
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Loading>()

      getHomeDataUseCase.responseTurbine.add(someIrrelevantHomeDataInstance.right())
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Success>()
    }
  }

  @Test
  fun `a successful response, properly propagates the info to the UI State`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )

    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(
        HomeData(
          contractStatus = HomeData.ContractStatus.Active,
          claimStatusCardsData = HomeData.ClaimStatusCardsData(
            nonEmptyListOf(
              ClaimStatusCardUiState(
                id = "id",
                pillTypes = emptyList(),
                claimProgressItemsUiState = emptyList(),
                claimType = "Broken item",
                insuranceDisplayName = "Home Insurance",
                submittedDate = Instant.parse("2024-05-01T00:00:00Z"),
              ),
            ),
          ),
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          showChatIcon = true,
          hasUnseenChatMessages = false,
          showHelpCenter = false,
          crossSells = CrossSellSheetData(testCrossSell, listOf(), null),
          discoverCrossSells = listOf(testCrossSell.crossSell),
          firstVetSections = listOf(),
          addonBannerInfos = emptyList(),
          draftClaim = null,
        ).right(),
      )
      assertThat(awaitItem()).isEqualTo(
        HomeUiState.Success(
          isReloading = false,
          homeText = HomeText.Active,
          claimStatusCardsData = HomeData.ClaimStatusCardsData(
            nonEmptyListOf(
              ClaimStatusCardUiState(
                id = "id",
                pillTypes = emptyList(),
                claimProgressItemsUiState = emptyList(),
                claimType = "Broken item",
                insuranceDisplayName = "Home Insurance",
                submittedDate = Instant.parse("2024-05-01T00:00:00Z"),
              ),
            ),
          ),
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          isHelpCenterEnabled = false,
          quickActions = emptyList(),
          firstVetAction = null,
          crossSellsAction = HomeTopBarAction.CrossSellsAction(
            CrossSellSheetData(testCrossSell, listOf(), null),
            crossSellRecommendationNotification = CrossSellRecommendationNotification(
              hasUnreadRecommendation = true,
              showToolTip = true,
            ),
          ),
          chatAction = HomeTopBarAction.ChatAction,
          hasUnseenChatMessages = false,
          addonBannerInfos = emptyList(),
          isProduction = false,
          discoverCrossSells = listOf(testCrossSell.crossSell),
          draftClaim = null,
        ),
      )
    }
  }

  @Test
  fun `a recommended addon without any cross sells still shows the cross sells top bar action`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    val addonOnlyCrossSells = CrossSellSheetData(null, listOf(), testAddon)

    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(
        HomeData(
          contractStatus = HomeData.ContractStatus.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          showChatIcon = false,
          hasUnseenChatMessages = false,
          crossSells = addonOnlyCrossSells,
          firstVetSections = listOf(),
          showHelpCenter = false,
          addonBannerInfos = listOf(),
          draftClaim = null,
        ).right(),
      )
      assertThat(awaitItem())
        .isInstanceOf<HomeUiState.Success>()
        .prop(HomeUiState.Success::crossSellsAction)
        .isEqualTo(
          HomeTopBarAction.CrossSellsAction(
            addonOnlyCrossSells,
            CrossSellRecommendationNotification(hasUnreadRecommendation = true, showToolTip = true),
          ),
        )
    }
  }

  @Test
  fun `the cross sells tooltip is hidden when it was already shown today`() = runTest {
    val clock = TestClock()
    val today = clock.now().toLocalDateTime(TimeZone.currentSystemDefault()).date.toEpochDays()
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(lastEpochDayShown = today),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      clock,
    )
    val addonOnlyCrossSells = CrossSellSheetData(null, listOf(), testAddon)

    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(
        HomeData(
          contractStatus = HomeData.ContractStatus.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          showChatIcon = false,
          hasUnseenChatMessages = false,
          crossSells = addonOnlyCrossSells,
          firstVetSections = listOf(),
          showHelpCenter = false,
          addonBannerInfos = listOf(),
          draftClaim = null,
        ).right(),
      )
      assertThat(awaitItem())
        .isInstanceOf<HomeUiState.Success>()
        .prop(HomeUiState.Success::crossSellsAction)
        .isEqualTo(
          HomeTopBarAction.CrossSellsAction(
            addonOnlyCrossSells,
            CrossSellRecommendationNotification(hasUnreadRecommendation = true, showToolTip = false),
          ),
        )
    }
  }

  @Test
  fun `the notification member reminder must not show for the home presenter`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )

    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(
        HomeData(
          contractStatus = HomeData.ContractStatus.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(
            enableNotifications = MemberReminder.EnableNotifications(),
          ),
          showChatIcon = false,
          hasUnseenChatMessages = false,
          crossSells = CrossSellSheetData(null, listOf(), null),
          firstVetSections = listOf(),
          showHelpCenter = false,
          addonBannerInfos = emptyList(),
          draftClaim = null,
        ).right(),
      )
      assertThat(awaitItem()).isEqualTo(
        HomeUiState.Success(
          isReloading = false,
          homeText = HomeText.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(
            connectPayment = null,
          ),
          isHelpCenterEnabled = false,
          quickActions = emptyList(),
          hasUnseenChatMessages = false,
          chatAction = null,
          firstVetAction = null,
          crossSellsAction = null,
          addonBannerInfos = emptyList(),
          isProduction = false,
          draftClaim = null,
        ),
      )
    }
  }

  @Test
  fun `receiving a failed state and then a successful one propagates the success without having to retry`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )

    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(ApolloOperationError.OperationError.Other("").left())
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Error>()

      getHomeDataUseCase.responseTurbine.add(someIrrelevantHomeDataInstance.right())
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Success>()
    }
  }

  @Test
  fun `with a successful response, the unread chat state is set according to the unread message count`(
    @TestParameter hasNotification: Boolean,
  ) = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )

    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(
        HomeData(
          contractStatus = HomeData.ContractStatus.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(
            enableNotifications = MemberReminder.EnableNotifications(),
          ),
          showChatIcon = false,
          hasUnseenChatMessages = hasNotification,
          showHelpCenter = false,
          firstVetSections = listOf(),
          crossSells = CrossSellSheetData(null, listOf(), null),
          addonBannerInfos = emptyList(),
          draftClaim = null,
        ).right(),
      )
      assertThat(awaitItem())
        .isInstanceOf<HomeUiState.Success>()
        .prop(HomeUiState.Success::hasUnseenChatMessages)
        .isEqualTo(hasNotification)
    }
  }

  @Test
  fun `if firstVet sections and crossSells lists are empty do not show first vet icon and crossSells icon`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )

    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(
        HomeData(
          contractStatus = HomeData.ContractStatus.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          showChatIcon = false,
          hasUnseenChatMessages = false,
          crossSells = CrossSellSheetData(null, listOf(), null),
          firstVetSections = listOf(),
          showHelpCenter = false,
          addonBannerInfos = emptyList(),
          draftClaim = null,
        ).right(),
      )
      assertThat(awaitItem()).isEqualTo(
        HomeUiState.Success(
          isReloading = false,
          homeText = HomeText.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          isHelpCenterEnabled = false,
          quickActions = emptyList(),
          hasUnseenChatMessages = false,
          chatAction = null,
          firstVetAction = null,
          crossSellsAction = null,
          addonBannerInfos = emptyList(),
          isProduction = false,
          draftClaim = null,
        ),
      )
    }
  }

  @Test
  fun `if not empty firstVet sections list state should have first vet action with same firstVetSections`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    val firstVet = FirstVetSection(
      buttonTitle = "ButtonTitle",
      description = "description",
      title = "title",
      url = null,
    )
    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(
        HomeData(
          contractStatus = HomeData.ContractStatus.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          showChatIcon = false,
          hasUnseenChatMessages = false,
          crossSells = CrossSellSheetData(null, listOf(), null),
          firstVetSections = listOf(
            firstVet,
          ),
          showHelpCenter = false,
          addonBannerInfos = emptyList(),
          draftClaim = null,
        ).right(),
      )
      assertThat(awaitItem()).isEqualTo(
        HomeUiState.Success(
          isReloading = false,
          homeText = HomeText.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          isHelpCenterEnabled = false,
          quickActions = emptyList(),
          hasUnseenChatMessages = false,
          chatAction = null,
          firstVetAction = HomeTopBarAction.FirstVetAction(listOf(firstVet)),
          crossSellsAction = null,
          addonBannerInfos = emptyList(),
          isProduction = false,
          draftClaim = null,
        ),
      )
    }
  }

  @Test
  fun `if crossSell has recommendation or otherCrossSells list show crossSells icon`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    val crossSell = CrossSell(
      id = "id",
      title = "title",
      storeUrl = "url",
      subtitle = "subt",
      pillowImageSmall = ImageAsset("", "", ""),
      pillowImageLarge = ImageAsset("", "", ""),
      buttonText = "See price",
    )
    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(
        HomeData(
          contractStatus = HomeData.ContractStatus.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          showChatIcon = false,
          hasUnseenChatMessages = false,
          crossSells = CrossSellSheetData(testCrossSell, listOf(crossSell), null),
          discoverCrossSells = listOf(testCrossSell.crossSell, crossSell),
          firstVetSections = listOf(),
          showHelpCenter = false,
          addonBannerInfos = emptyList(),
          draftClaim = null,
        ).right(),
      )
      assertThat(awaitItem()).isEqualTo(
        HomeUiState.Success(
          isReloading = false,
          homeText = HomeText.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          isHelpCenterEnabled = false,
          quickActions = emptyList(),
          hasUnseenChatMessages = false,
          chatAction = null,
          firstVetAction = null,
          crossSellsAction = HomeTopBarAction.CrossSellsAction(
            CrossSellSheetData(testCrossSell, listOf(crossSell), null),
            crossSellRecommendationNotification = CrossSellRecommendationNotification(
              hasUnreadRecommendation = true,
              showToolTip = true,
            ),
          ),
          addonBannerInfos = emptyList(),
          isProduction = false,
          discoverCrossSells = listOf(testCrossSell.crossSell, crossSell),
          draftClaim = null,
        ),
      )
    }
  }

  @Test
  fun `if should show chat show chat icon`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(
        HomeData(
          contractStatus = HomeData.ContractStatus.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          showChatIcon = true,
          hasUnseenChatMessages = false,
          crossSells = CrossSellSheetData(null, emptyList(), null),
          firstVetSections = listOf(),
          showHelpCenter = false,
          addonBannerInfos = emptyList(),
          draftClaim = null,
        ).right(),
      )
      assertThat(awaitItem()).isEqualTo(
        HomeUiState.Success(
          isReloading = false,
          homeText = HomeText.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          isHelpCenterEnabled = false,
          quickActions = emptyList(),
          hasUnseenChatMessages = false,
          chatAction = HomeTopBarAction.ChatAction,
          firstVetAction = null,
          crossSellsAction = null,
          addonBannerInfos = emptyList(),
          isProduction = false,
          draftClaim = null,
        ),
      )
    }
  }

  @Test
  fun `if shouldn't show chat do not show chat icon`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(
        HomeData(
          contractStatus = HomeData.ContractStatus.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          showChatIcon = false,
          hasUnseenChatMessages = false,
          crossSells = CrossSellSheetData(null, emptyList(), null),
          firstVetSections = listOf(),
          showHelpCenter = false,
          addonBannerInfos = emptyList(),
          draftClaim = null,
        ).right(),
      )
      assertThat(awaitItem()).isEqualTo(
        HomeUiState.Success(
          isReloading = false,
          homeText = HomeText.Active,
          claimStatusCardsData = null,
          veryImportantMessages = listOf(),
          memberReminders = MemberReminders(),
          isHelpCenterEnabled = false,
          quickActions = emptyList(),
          hasUnseenChatMessages = false,
          chatAction = null,
          firstVetAction = null,
          crossSellsAction = null,
          addonBannerInfos = emptyList(),
          isProduction = false,
          draftClaim = null,
        ),
      )
    }
  }

  @Test
  fun `the discover list reaches the ui state as the backend ordered it`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    val otherCrossSell = CrossSell(
      id = "other",
      title = "title",
      subtitle = "subt",
      storeUrl = "url",
      pillowImageSmall = ImageAsset("", "", ""),
      pillowImageLarge = ImageAsset("", "", ""),
      buttonText = "See price",
    )
    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(
        someIrrelevantHomeDataInstance.copy(
          crossSells = CrossSellSheetData(testCrossSell, listOf(otherCrossSell), recommendedAddon = null),
          discoverCrossSells = listOf(testCrossSell.crossSell, otherCrossSell),
        ).right(),
      )
      assertThat(awaitItem())
        .isInstanceOf<HomeUiState.Success>()
        .prop(HomeUiState.Success::discoverCrossSells)
        .isEqualTo(listOf(testCrossSell.crossSell, otherCrossSell))
    }
  }

  @Test
  fun `deleting the draft claim calls the use case and reloads home on success`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val deleteClaimIntentDraftUseCase = TestDeleteClaimIntentDraftUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      deleteClaimIntentDraftUseCase,
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)
      assertThat(getHomeDataUseCase.forceNetworkFetchTurbine.awaitItem()).isFalse()
      getHomeDataUseCase.responseTurbine.add(
        someIrrelevantHomeDataInstance.copy(
          draftClaim = HomeData.DraftClaim("draft-id", "My things", Instant.parse("2026-07-01T00:00:00Z")),
        ).right(),
      )
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Success>()

      sendEvent(HomeEvent.DeleteDraftClaim("draft-id"))
      assertThat(deleteClaimIntentDraftUseCase.deletedIdsTurbine.awaitItem()).isEqualTo("draft-id")
      assertThat(getHomeDataUseCase.forceNetworkFetchTurbine.awaitItem()).isTrue()
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `firstName is propagated to the success state`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      getHomeDataUseCase.responseTurbine.add(
        someIrrelevantHomeDataInstance.copy(firstName = "Richard").right(),
      )
      assertThat(awaitItem())
        .isInstanceOf<HomeUiState.Success>()
        .prop(HomeUiState.Success::firstName)
        .isEqualTo("Richard")
    }
  }

  @Test
  fun `a failed draft deletion does not reload home`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val deleteClaimIntentDraftUseCase = TestDeleteClaimIntentDraftUseCase().apply {
      result = ErrorMessage().left()
    }
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      deleteClaimIntentDraftUseCase,
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)
      assertThat(getHomeDataUseCase.forceNetworkFetchTurbine.awaitItem()).isFalse()
      getHomeDataUseCase.responseTurbine.add(someIrrelevantHomeDataInstance.right())
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Success>()

      sendEvent(HomeEvent.DeleteDraftClaim("draft-id"))
      assertThat(deleteClaimIntentDraftUseCase.deletedIdsTurbine.awaitItem()).isEqualTo("draft-id")
      getHomeDataUseCase.forceNetworkFetchTurbine.expectNoEvents()
    }
  }

  @Test
  fun `taking a cross-sell offer reports the surface it was offered on and the offer url`() = runTest {
    val eventTrackingClient = FakeEventTrackingClient()
    val homePresenter = HomePresenter(
      TestGetHomeDataUseCase(),
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      eventTrackingClient,
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    val offerUrl =
      "https://www.hedvig.com/api/redirect/recommend?attributed_to=HEDVIG&next=%2Fse-en%2Finsurances%2Faccident&code=accident50app&requiresAuthorization=true"

    homePresenter.test(HomeUiState.Loading) {
      skipItems(1)
      sendEvent(HomeEvent.CrossSellClicked(CrossSellUserFlow.HOME_X_SELL, "crossSell:ACCIDENT", offerUrl))
      runCurrent()
      assertThat(eventTrackingClient.events).containsExactly(
        FakeEventTrackingClient.TrackedEvent(
          name = "cross_sell_clicked",
          parameters = mapOf(
            "user_flow" to "home_x_sell",
            "offer_id" to "crossSell:ACCIDENT",
            "campaign_code" to "accident50app",
          ),
        ),
      )
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `an offer on screen reports the surface it was offered on and the offer url`() = runTest {
    val eventTrackingClient = FakeEventTrackingClient()
    val homePresenter = HomePresenter(
      TestGetHomeDataUseCase(),
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      eventTrackingClient,
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    val offerUrl =
      "https://www.hedvig.com/api/redirect/recommend?attributed_to=HEDVIG&next=%2Fse-en%2Finsurances%2Faccident&code=accident50app&requiresAuthorization=true"

    homePresenter.test(HomeUiState.Loading) {
      skipItems(1)
      sendEvent(HomeEvent.CrossSellShown(CrossSellUserFlow.HOME_X_SELL, "crossSell:ACCIDENT", offerUrl))
      runCurrent()
      assertThat(eventTrackingClient.events).containsExactly(
        FakeEventTrackingClient.TrackedEvent(
          name = "cross_sell_shown",
          parameters = mapOf(
            "user_flow" to "home_x_sell",
            "offer_id" to "crossSell:ACCIDENT",
            "campaign_code" to "accident50app",
          ),
        ),
      )
      cancelAndIgnoreRemainingEvents()
    }
  }

  private class TestGetHomeDataUseCase : GetHomeDataUseCase {
    val forceNetworkFetchTurbine = Turbine<Boolean>()
    val responseTurbine = Turbine<Either<ApolloOperationError, HomeData>>()

    override fun invoke(forceNetworkFetch: Boolean): Flow<Either<ApolloOperationError, HomeData>> {
      forceNetworkFetchTurbine.add(forceNetworkFetch)
      return responseTurbine.asChannel().receiveAsFlow()
    }
  }

  @Test
  fun `home requests the home quick actions and surfaces them unchanged`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val quickActions = listOf(
      editInsuranceMultiSelect,
      changeAddressLink,
      sickAbroadLink,
      travelCertificateLink,
    )
    val getMemberQuickActionsUseCase = FakeGetMemberQuickActionsUseCase(quickActions.right())
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      getMemberQuickActionsUseCase,
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Loading>()
      getHomeDataUseCase.responseTurbine.add(someIrrelevantHomeDataInstance.right())
      val success = assertThat(awaitItem()).isInstanceOf<HomeUiState.Success>()
      // Which links belong on Home is decided by the source the presenter asks for, not by
      // filtering afterwards, so sick-abroad reaching the tiles is expected here.
      success.prop(HomeUiState.Success::quickActions).isEqualTo(quickActions)
      assertThat(getMemberQuickActionsUseCase.requestedSources).isEqualTo(listOf(QuickActionsSource.HOME))
    }
  }

  @Test
  fun `qasa only members do not see the upcoming payment quick action`(
    @TestParameter memberType: MemberType,
  ) = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val quickActions = listOf(changeAddressLink, upcomingPaymentLink)
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(quickActions.right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(memberType.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Loading>()
      getHomeDataUseCase.responseTurbine.add(someIrrelevantHomeDataInstance.right())
      val expected = if (memberType == MemberType.QASA_ONLY_MEMBER) listOf(changeAddressLink) else quickActions
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Success>()
        .prop(HomeUiState.Success::quickActions)
        .isEqualTo(expected)
    }
  }

  @Test
  fun `the upcoming payment quick action stays when the member type fails to load`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val quickActions = listOf(changeAddressLink, upcomingPaymentLink)
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(quickActions.right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(ErrorMessage().left()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )
    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Loading>()
      getHomeDataUseCase.responseTurbine.add(someIrrelevantHomeDataInstance.right())
      assertThat(awaitItem()).isInstanceOf<HomeUiState.Success>()
        .prop(HomeUiState.Success::quickActions)
        .isEqualTo(quickActions)
    }
  }

  private val upcomingPaymentLink = QuickAction.StandaloneQuickLink(
    titleRes = Res.string.HOME_QUICK_ACTIONS_UPCOMING_PAYMENT,
    hintTextRes = Res.string.HOME_QUICK_ACTIONS_UPCOMING_PAYMENT,
    quickLinkDestination = QuickLinkDestination.OuterDestination.QuickLinkUpcomingPayment,
  )
  private val editInsuranceMultiSelect = QuickAction.MultiSelectExpandedLink(
    titleRes = Res.string.HC_QUICK_ACTIONS_EDIT_INSURANCE_TITLE,
    hintTextRes = Res.string.HC_QUICK_ACTIONS_EDIT_INSURANCE_SUBTITLE,
    links = listOf(
      QuickAction.StandaloneQuickLink(
        titleRes = Res.string.HC_QUICK_ACTIONS_UPGRADE_COVERAGE_TITLE,
        hintTextRes = Res.string.HC_QUICK_ACTIONS_UPGRADE_COVERAGE_SUBTITLE,
        quickLinkDestination = QuickLinkDestination.OuterDestination.QuickLinkChangeTier,
      ),
    ),
  )
  private val changeAddressLink = QuickAction.StandaloneQuickLink(
    titleRes = Res.string.HC_QUICK_ACTIONS_CHANGE_ADDRESS_TITLE,
    hintTextRes = Res.string.HC_QUICK_ACTIONS_CHANGE_ADDRESS_SUBTITLE,
    quickLinkDestination = QuickLinkDestination.OuterDestination.QuickLinkChangeAddress,
  )
  private val travelCertificateLink = QuickAction.StandaloneQuickLink(
    titleRes = Res.string.HC_QUICK_ACTIONS_TRAVEL_CERTIFICATE,
    hintTextRes = Res.string.HC_QUICK_ACTIONS_TRAVEL_CERTIFICATE_SUBTITLE,
    quickLinkDestination = QuickLinkDestination.OuterDestination.QuickLinkTravelCertificate,
  )
  private val sickAbroadLink = QuickAction.StandaloneQuickLink(
    titleRes = Res.string.HC_QUICK_ACTIONS_SICK_ABROAD_TITLE,
    hintTextRes = Res.string.HC_QUICK_ACTIONS_SICK_ABROAD_SUBTITLE,
    quickLinkDestination = QuickLinkDestination.OuterDestination.QuickLinkSickAbroad(
      DeflectData(
        title = null,
        infoText = null,
        warningText = null,
        partnersContainer = null,
        partnersInfo = null,
        content = DeflectData.InfoBlock("", ""),
        faq = emptyList(),
        buttonText = "",
      ),
    ),
  )

  @Test
  fun `ongoing shop sessions propagate to the success ui state`() = runTest {
    val getHomeDataUseCase = TestGetHomeDataUseCase()
    val homePresenter = HomePresenter(
      getHomeDataUseCase,
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      FakeDismissedShopSessionsStorage(),
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )

    val session = OngoingShopSession(
      id = "session-1",
      title = "Home + Accident",
      subtitle = null,
      monthlyNet = UiMoney(199.0, UiCurrencyCode.SEK),
      resumeUrl = "https://hedvig.com/resume/session-1",
      pillowImageUrl = null,
    )

    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)
      getHomeDataUseCase.responseTurbine.add(
        someIrrelevantHomeDataInstance.copy(ongoingShopSessions = listOf(session)).right(),
      )
      val success = awaitItem()
      assertThat(success)
        .isInstanceOf<HomeUiState.Success>()
        .prop(HomeUiState.Success::ongoingShopSessions)
        .containsExactly(session)
    }
  }

  @Test
  fun `dismissing an ongoing shop session persists the dismissal`() = runTest {
    val dismissedShopSessionsStorage = FakeDismissedShopSessionsStorage()
    val homePresenter = HomePresenter(
      TestGetHomeDataUseCase(),
      SeenImportantMessagesStorageImpl(),
      FakeCrossSellHomeNotificationService(),
      ApplicationScope(backgroundScope),
      false,
      TestDeleteClaimIntentDraftUseCase(),
      FakeGetMemberQuickActionsUseCase(emptyList<QuickAction>().right()),
      dismissedShopSessionsStorage,
      FakeGetMemberTypeUseCase(MemberType.STANDARD_MEMBER.right()),
      FakeEventTrackingClient(),
      FakeIsYearInReviewAvailableUseCase(),
      TestClock(),
    )

    homePresenter.test(HomeUiState.Loading) {
      assertThat(awaitItem()).isEqualTo(HomeUiState.Loading)

      sendEvent(HomeEvent.DismissOngoingShopSession("session-1"))

      assertThat(dismissedShopSessionsStorage.dismissedIdsTurbine.awaitItem()).isEqualTo("session-1")
      cancelAndIgnoreRemainingEvents()
    }
  }

  private val someIrrelevantHomeDataInstance: HomeData = HomeData(
    contractStatus = HomeData.ContractStatus.Active,
    claimStatusCardsData = null,
    veryImportantMessages = listOf(),
    memberReminders = MemberReminders(),
    showChatIcon = false,
    hasUnseenChatMessages = false,
    showHelpCenter = false,
    firstVetSections = listOf(),
    crossSells = CrossSellSheetData(null, emptyList(), null),
    addonBannerInfos = emptyList(),
    draftClaim = null,
  )
}

private class FakeCrossSellHomeNotificationService(
  private val lastEpochDayShown: Long? = 1L,
) : CrossSellHomeNotificationService {
  override fun showRedDotNotification(): Flow<Boolean> {
    return flowOf(true)
  }

  override fun getLastEpochDayNewRecommendationNotificationWasShown(): Flow<Long?> {
    return flowOf(lastEpochDayShown)
  }

  override suspend fun markAsSeen() {
  }

  override suspend fun setLastEpochDayNewRecommendationNotificationWasShown(epochDay: Long) {
  }
}

private class FakeGetMemberTypeUseCase(
  private val result: Either<ErrorMessage, MemberType>,
) : GetMemberTypeUseCase {
  override suspend fun invoke(): Either<ErrorMessage, MemberType> = result
}

private class FakeGetMemberQuickActionsUseCase(
  private val result: Either<ErrorMessage, List<QuickAction>>,
) : GetMemberQuickActionsUseCase {
  val requestedSources = mutableListOf<QuickActionsSource>()

  override suspend fun invoke(source: QuickActionsSource): Either<ErrorMessage, List<QuickAction>> {
    requestedSources += source
    return result
  }
}

private class TestDeleteClaimIntentDraftUseCase : DeleteClaimIntentDraftUseCase {
  val deletedIdsTurbine = Turbine<String>()
  var result: Either<ErrorMessage, Unit> = Unit.right()

  override suspend fun invoke(id: String): Either<ErrorMessage, Unit> {
    deletedIdsTurbine.add(id)
    return result
  }
}

private class FakeIsYearInReviewAvailableUseCase(
  private val isAvailable: (forceNetworkFetch: Boolean) -> Boolean = { false },
) : IsYearInReviewAvailableUseCase {
  val forceNetworkFetches = mutableListOf<Boolean>()

  override fun invoke(forceNetworkFetch: Boolean): Flow<Boolean> {
    forceNetworkFetches += forceNetworkFetch
    return flowOf(isAvailable(forceNetworkFetch))
  }
}
