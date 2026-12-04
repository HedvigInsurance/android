package com.hedvig.android.shared.foreverui.ui.ui

import app.cash.turbine.Turbine
import arrow.core.Either
import arrow.core.left
import arrow.core.right
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.logger.TestLogcatLoggingRule
import com.hedvig.android.molecule.test.MoleculePresenterTestContext
import com.hedvig.android.molecule.test.test
import com.hedvig.android.shared.foreverui.ui.data.ForeverCampaignMessage
import com.hedvig.android.shared.foreverui.ui.data.ForeverRepository
import com.hedvig.android.shared.foreverui.ui.data.GetForeverCampaignMessagesUseCase
import kotlinx.coroutines.test.runTest
import octopus.FullReferralsQuery
import org.junit.Rule
import org.junit.Test

class ForeverPresenterTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  private val foreverRepository = FakeForeverRepository()
  private val getCampaignMessages = FakeGetForeverCampaignMessagesUseCase()
  private val presenter = ForeverPresenter(foreverRepository, getCampaignMessages)

  @Test
  fun `campaign messages are shown together with the referral data`() = runTest {
    presenter.test(ForeverUiState.Loading) {
      foreverRepository.referralsData.add(referralsData.right())
      getCampaignMessages.result.add(listOf(campaignMessage).right())

      val state = awaitSuccess { it.campaignMessages.isNotEmpty() }
      assertThat(state.foreverData?.campaignCode).isEqualTo("CODE")
      assertThat(state.campaignMessages).containsExactly(campaignMessage)
    }
  }

  @Test
  fun `a failed campaign fetch shows the referral data without a campaign card`() = runTest {
    presenter.test(ForeverUiState.Loading) {
      foreverRepository.referralsData.add(referralsData.right())
      getCampaignMessages.result.add(ErrorMessage().left())

      val state = awaitSuccess()
      assertThat(state.foreverData?.campaignCode).isEqualTo("CODE")
      assertThat(state.campaignMessages).isEmpty()
      expectNoEvents()
    }
  }

  @Test
  fun `the referral data does not wait for a slow campaign fetch`() = runTest {
    presenter.test(ForeverUiState.Loading) {
      foreverRepository.referralsData.add(referralsData.right())

      val state = awaitSuccess()
      assertThat(state.foreverData).isNotNull()
      assertThat(state.campaignMessages).isEmpty()

      getCampaignMessages.result.add(listOf(campaignMessage).right())
      assertThat(awaitSuccess().campaignMessages).containsExactly(campaignMessage)
    }
  }

  @Test
  fun `a failed referral fetch is an error even when the campaign fetch succeeds`() = runTest {
    presenter.test(ForeverUiState.Loading) {
      getCampaignMessages.result.add(listOf(campaignMessage).right())
      foreverRepository.referralsData.add(ErrorMessage().left())

      var state = awaitItem()
      while (state != ForeverUiState.Error) state = awaitItem()
      expectNoEvents()
    }
  }

  @Test
  fun `a reload fetches the campaign messages again`() = runTest {
    presenter.test(ForeverUiState.Loading) {
      foreverRepository.referralsData.add(referralsData.right())
      getCampaignMessages.result.add(ErrorMessage().left())
      awaitSuccess()

      sendEvent(ForeverEvent.RetryLoadReferralData)
      foreverRepository.referralsData.add(referralsData.right())
      getCampaignMessages.result.add(listOf(campaignMessage).right())

      assertThat(awaitSuccess { it.campaignMessages.isNotEmpty() }.campaignMessages).containsExactly(campaignMessage)
    }
  }

  private suspend fun MoleculePresenterTestContext<ForeverEvent, ForeverUiState>.awaitSuccess(
    predicate: (ForeverUiState.Success) -> Boolean = { true },
  ): ForeverUiState.Success {
    while (true) {
      val state = awaitItem()
      if (state is ForeverUiState.Success && !state.reloading && predicate(state)) return state
    }
  }

  private val campaignMessage = ForeverCampaignMessage(
    id = "1",
    message = "Invite a friend this month",
    link = ForeverCampaignMessage.Link(url = "https://www.hedvig.com", buttonText = "Read more"),
  )

  private val referralsData = FullReferralsQuery.Data(
    currentMember = FullReferralsQuery.Data.CurrentMember(
      __typename = "Member",
      id = "id",
      insuranceCost = FullReferralsQuery.Data.CurrentMember.InsuranceCost(
        __typename = "MemberInsuranceCost",
        monthlyGross = FullReferralsQuery.Data.CurrentMember.InsuranceCost.MonthlyGross(
          __typename = "Money",
          amount = 100.0,
          currencyCode = octopus.type.CurrencyCode.SEK,
        ),
        monthlyNet = FullReferralsQuery.Data.CurrentMember.InsuranceCost.MonthlyNet(
          __typename = "Money",
          amount = 100.0,
          currencyCode = octopus.type.CurrencyCode.SEK,
        ),
        monthlyDiscount = FullReferralsQuery.Data.CurrentMember.InsuranceCost.MonthlyDiscount(
          __typename = "Money",
          amount = 0.0,
          currencyCode = octopus.type.CurrencyCode.SEK,
        ),
      ),
      referralInformation = FullReferralsQuery.Data.CurrentMember.ReferralInformation(
        __typename = "MemberReferralInformation",
        code = "CODE",
        monthlyDiscountPerReferral =
          FullReferralsQuery.Data.CurrentMember.ReferralInformation.MonthlyDiscountPerReferral(
            __typename = "Money",
            amount = 10.0,
            currencyCode = octopus.type.CurrencyCode.SEK,
          ),
        referrals = emptyList(),
        referredBy = null,
      ),
    ),
  )
}

private class FakeForeverRepository : ForeverRepository {
  val referralsData = Turbine<Either<ErrorMessage, FullReferralsQuery.Data>>()

  override suspend fun getReferralsData(): Either<ErrorMessage, FullReferralsQuery.Data> = referralsData.awaitItem()

  override suspend fun updateCode(newCode: String): Either<ForeverRepository.ReferralError, String> = error("Unused")
}

private class FakeGetForeverCampaignMessagesUseCase : GetForeverCampaignMessagesUseCase {
  val result = Turbine<Either<ErrorMessage, List<ForeverCampaignMessage>>>()

  override suspend fun invoke(): Either<ErrorMessage, List<ForeverCampaignMessage>> = result.awaitItem()
}
