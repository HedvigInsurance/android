package com.hedvig.android.feature.forever.savings.ui

import app.cash.turbine.Turbine
import arrow.core.Either
import arrow.core.left
import arrow.core.right
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.core.tracking.test.FakeEventTrackingClient
import com.hedvig.android.core.uidata.UiCurrencyCode.SEK
import com.hedvig.android.core.uidata.UiMoney
import com.hedvig.android.crosssells.CrossSellSheetData
import com.hedvig.android.data.contract.CrossSell
import com.hedvig.android.data.contract.ImageAsset
import com.hedvig.android.feature.forever.savings.data.FriendDiscount
import com.hedvig.android.feature.forever.savings.data.GetSavingsCrossSellsUseCase
import com.hedvig.android.feature.forever.savings.data.SavingsData
import com.hedvig.android.feature.forever.savings.data.SavingsRepository
import com.hedvig.android.logger.TestLogcatLoggingRule
import com.hedvig.android.molecule.test.MoleculePresenterTestContext
import com.hedvig.android.molecule.test.test
import com.hedvig.android.shared.foreverui.ui.data.ForeverCampaignMessage
import com.hedvig.android.shared.foreverui.ui.data.GetForeverCampaignMessagesUseCase
import com.hedvig.android.test.clock.TestClock
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

private typealias SavingsTestContext = MoleculePresenterTestContext<SavingsEvent, SavingsUiState>

class SavingsPresenterTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  private val savingsRepository = FakeSavingsRepository()
  private val crossSellsUseCase = FakeGetSavingsCrossSellsUseCase()
  private val campaignMessagesUseCase = FakeGetCampaignMessagesUseCase()
  private val eventTrackingClient = FakeEventTrackingClient()
  private val presenter = SavingsPresenter(
    savingsRepository,
    crossSellsUseCase,
    campaignMessagesUseCase,
    eventTrackingClient,
    TestClock(),
  )

  @Test
  fun `shows the savings with the cross-sells the bundle card offers`() = runTest {
    presenter.test(SavingsUiState.Loading) {
      savingsRepository.result.add(friendsOnly.right())
      crossSellsUseCase.result.add(crossSells.right())
      campaignMessagesUseCase.result.add(emptyList<ForeverCampaignMessage>().right())

      val content = awaitContent()
      assertThat(content.overview.friendCount).isEqualTo(1)
      assertThat(content.crossSells).isNotNull()
    }
  }

  @Test
  fun `a failed or empty cross-sell fetch hides the bundle card's button but still shows the savings`() = runTest {
    presenter.test(SavingsUiState.Loading) {
      savingsRepository.result.add(friendsOnly.right())
      crossSellsUseCase.result.add(ErrorMessage().left())
      campaignMessagesUseCase.result.add(ErrorMessage().left())
      assertThat(awaitContent().crossSells).isNull()

      sendEvent(SavingsEvent.Retry)
      savingsRepository.result.add(friendsOnly.right())
      crossSellsUseCase.result.add(CrossSellSheetData(null, emptyList(), null).right())
      campaignMessagesUseCase.result.add(ErrorMessage().left())
      assertThat(awaitContent().crossSells).isNull()
    }
  }

  @Test
  fun `coming back to the tab reloads the savings, but not while they are still loading`() = runTest {
    presenter.test(SavingsUiState.Loading) {
      sendEvent(SavingsEvent.Reload)
      savingsRepository.result.add(friendsOnly.right())
      crossSellsUseCase.result.add(crossSells.right())
      campaignMessagesUseCase.result.add(ErrorMessage().left())
      assertThat(awaitContent().overview.friendCount).isEqualTo(1)

      sendEvent(SavingsEvent.Reload)
      savingsRepository.result.add(friendsOnly.copy(referrals = emptyList()).right())
      crossSellsUseCase.result.add(crossSells.right())
      campaignMessagesUseCase.result.add(ErrorMessage().left())
      assertThat(awaitContent().overview.friendCount).isEqualTo(0)
    }
  }

  @Test
  fun `a failed savings fetch is an error`() = runTest {
    presenter.test(SavingsUiState.Loading) {
      savingsRepository.result.add(ErrorMessage().left())
      crossSellsUseCase.result.add(crossSells.right())
      campaignMessagesUseCase.result.add(ErrorMessage().left())

      var state = awaitItem()
      while (state != SavingsUiState.Error) state = awaitItem()
    }
  }

  @Test
  fun `tapping the cards is tracked`() = runTest {
    presenter.test(SavingsUiState.Loading) {
      savingsRepository.result.add(friendsOnly.right())
      crossSellsUseCase.result.add(crossSells.right())
      campaignMessagesUseCase.result.add(ErrorMessage().left())
      awaitContent()

      sendEvent(SavingsEvent.BundleCardClicked)
      sendEvent(SavingsEvent.InviteCardClicked)
      cancelAndIgnoreRemainingEvents()
    }
    assertThat(eventTrackingClient.events.map { it.name to it.parameters }).containsExactly(
      "savings_bundle_card_clicked" to mapOf("bundle_state" to "none"),
      "savings_invite_card_clicked" to emptyMap<String, Any?>(),
    )
  }

  private suspend fun SavingsTestContext.awaitContent(): SavingsUiState.Content {
    while (true) {
      val state = awaitItem()
      if (state is SavingsUiState.Content && !state.reloading) return state
    }
  }

  private val friendsOnly = SavingsData(
    bundleYearlySavings = null,
    bundleCoversFullPeriod = false,
    perFriendDiscount = UiMoney(10.0, SEK),
    referrals = listOf(FriendDiscount(isActive = true, activeDiscount = UiMoney(10.0, SEK))),
    referredBy = null,
    referredByCode = null,
    contracts = emptyList(),
  )

  private val crossSells = CrossSellSheetData(
    recommendedCrossSell = null,
    otherCrossSells = listOf(
      CrossSell(
        id = "car",
        title = "Car",
        subtitle = "Car insurance",
        storeUrl = "https://www.hedvig.com/car",
        pillowImageSmall = ImageAsset("1", "src", null),
        pillowImageLarge = ImageAsset("2", "src", null),
        buttonText = "See price",
      ),
    ),
    recommendedAddon = null,
  )
}

private class FakeSavingsRepository : SavingsRepository {
  val result = Turbine<Either<ErrorMessage, SavingsData>>()

  override suspend fun savingsData(): Either<ErrorMessage, SavingsData> = result.awaitItem()
}

private class FakeGetSavingsCrossSellsUseCase : GetSavingsCrossSellsUseCase {
  val result = Turbine<Either<ErrorMessage, CrossSellSheetData>>()

  override suspend fun invoke(): Either<ErrorMessage, CrossSellSheetData> = result.awaitItem()
}

private class FakeGetCampaignMessagesUseCase : GetForeverCampaignMessagesUseCase {
  val result = Turbine<Either<ErrorMessage, List<ForeverCampaignMessage>>>()

  override suspend fun invoke(): Either<ErrorMessage, List<ForeverCampaignMessage>> = result.awaitItem()
}
