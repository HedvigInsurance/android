package com.hedvig.android.feature.forever.savings.data

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.hedvig.android.core.uidata.UiCurrencyCode.SEK
import com.hedvig.android.core.uidata.UiMoney
import kotlinx.datetime.LocalDate
import org.junit.Test

class SavingsOverviewTest {
  private val today = LocalDate(2027, 1, 15)
  private val started = LocalDate(2026, 6, 1)
  private val later = LocalDate(2027, 2, 1)

  private fun sek(amount: Int) = UiMoney(amount.toDouble(), SEK)

  private fun contract(
    typeOfContract: String = "SE_APARTMENT_RENT",
    startDate: LocalDate? = started,
    isPending: Boolean = false,
    todaysDiscountCodes: List<String> = emptyList(),
    discounts: List<ContractDiscount> = emptyList(),
    discountsInfo: String? = null,
  ) = SavingsContract(typeOfContract, startDate, isPending, todaysDiscountCodes, discounts, discountsInfo)

  private fun discount(
    code: String,
    description: String = code,
    statusDescription: String = "Active",
    status: ContractDiscountStatus = ContractDiscountStatus.Active,
  ) = ContractDiscount(code, description, statusDescription, status)

  private fun data(
    bundleYearlySavings: UiMoney? = null,
    bundleCoversFullPeriod: Boolean = false,
    referrals: List<FriendDiscount> = emptyList(),
    referredBy: FriendDiscount? = null,
    referredByCode: String? = null,
    contracts: List<SavingsContract> = listOf(contract()),
  ) = SavingsData(
    bundleYearlySavings = bundleYearlySavings,
    bundleCoversFullPeriod = bundleCoversFullPeriod,
    perFriendDiscount = sek(10),
    referrals = referrals,
    referredBy = referredBy,
    referredByCode = referredByCode,
    contracts = contracts,
  )

  private val activeFriend = FriendDiscount(isActive = true, activeDiscount = UiMoney(10.0, SEK))

  @Test
  fun `no bundle and no friends is zero with no yearly figure`() {
    val overview = data().toOverview(today)

    assertThat(overview.monthlyTotal).isEqualTo(sek(0))
    assertThat(overview.yearlyTotal).isNull()
    assertThat(overview.bundle).isEqualTo(BundleState.None)
    assertThat(overview.friendCount).isEqualTo(0)
  }

  @Test
  fun `full period bundle counts yearly divided by twelve`() {
    val overview = data(bundleYearlySavings = sek(1284), bundleCoversFullPeriod = true).toOverview(today)

    assertThat(overview.bundle).isEqualTo(BundleState.Active(sek(107)))
    assertThat(overview.monthlyTotal).isEqualTo(sek(107))
    assertThat(overview.yearlyTotal).isEqualTo(sek(1284))
  }

  @Test
  fun `sticky bundle counts when a started contract has a BUNDLE line today`() {
    val overview = data(
      bundleYearlySavings = sek(1284),
      contracts = listOf(contract(todaysDiscountCodes = listOf("BUNDLE"))),
    ).toOverview(today)

    assertThat(overview.bundle).isEqualTo(BundleState.Active(sek(107)))
    assertThat(overview.monthlyTotal).isEqualTo(sek(107))
  }

  @Test
  fun `bundle with no started BUNDLE line is pending and not counted`() {
    val overview = data(
      bundleYearlySavings = sek(1284),
      contracts = listOf(contract(), contract(isPending = true, startDate = null)),
    ).toOverview(today)

    assertThat(overview.bundle).isEqualTo(BundleState.Pending(explanation = null))
    assertThat(overview.monthlyTotal).isEqualTo(sek(0))
    assertThat(overview.yearlyTotal).isNull()
  }

  @Test
  fun `pending explanation prefers discountsInfo, then the BUNDLE status description`() {
    val withInfo = data(
      bundleYearlySavings = sek(1284),
      contracts = listOf(
        contract(
          discounts = listOf(
            discount("BUNDLE", statusDescription = "Pending", status = ContractDiscountStatus.Pending),
          ),
        ),
        contract(isPending = true, startDate = null, discountsInfo = "Starts when your new insurance starts"),
      ),
    ).toOverview(today)
    assertThat(withInfo.bundle).isEqualTo(BundleState.Pending("Starts when your new insurance starts"))

    val withStatusOnly = data(
      bundleYearlySavings = sek(1284),
      contracts = listOf(
        contract(
          discounts = listOf(
            discount("BUNDLE", statusDescription = "Pending", status = ContractDiscountStatus.Pending),
          ),
        ),
      ),
    ).toOverview(today)
    assertThat(withStatusOnly.bundle).isEqualTo(BundleState.Pending("Pending"))
  }

  @Test
  fun `a contract starting after today does not prove an active bundle`() {
    val overview = data(
      bundleYearlySavings = sek(1284),
      contracts = listOf(contract(startDate = later, todaysDiscountCodes = listOf("BUNDLE"))),
    ).toOverview(today)

    assertThat(overview.bundle).isEqualTo(BundleState.Pending(explanation = null))
  }

  @Test
  fun `active friends and an active inviter are counted`() {
    val overview = data(
      referrals = listOf(activeFriend, activeFriend),
      referredBy = activeFriend,
    ).toOverview(today)

    assertThat(overview.friendCount).isEqualTo(3)
    assertThat(overview.friendsMonthly).isEqualTo(sek(30))
    assertThat(overview.monthlyTotal).isEqualTo(sek(30))
    assertThat(overview.yearlyTotal).isEqualTo(sek(360))
  }

  @Test
  fun `pending, terminated and discount-less friends are not counted`() {
    val overview = data(
      referrals = listOf(
        FriendDiscount(isActive = false, activeDiscount = null),
        FriendDiscount(isActive = false, activeDiscount = sek(10)),
        FriendDiscount(isActive = true, activeDiscount = null),
        activeFriend,
      ),
      referredBy = FriendDiscount(isActive = false, activeDiscount = null),
    ).toOverview(today)

    assertThat(overview.friendCount).isEqualTo(1)
    assertThat(overview.friendsMonthly).isEqualTo(sek(10))
  }

  @Test
  fun `bundle and friends add up`() {
    val overview = data(
      bundleYearlySavings = sek(1284),
      bundleCoversFullPeriod = true,
      referrals = listOf(activeFriend, activeFriend, activeFriend),
    ).toOverview(today)

    assertThat(overview.monthlyTotal).isEqualTo(sek(137))
    assertThat(overview.yearlyTotal).isEqualTo(sek(1644))
  }

  @Test
  fun `campaign rows list active non-bundle discounts once each`() {
    val student = discount("STUDENT", description = "Student discount", statusDescription = "Valid until 31 Mar 2027")
    val overview = data(
      contracts = listOf(
        contract(discounts = listOf(student, discount("BUNDLE"))),
        contract(discounts = listOf(student)),
        contract(
          discounts = listOf(
            discount("FUTURE", status = ContractDiscountStatus.Pending),
            discount("OLD", status = ContractDiscountStatus.Terminated),
          ),
        ),
      ),
    ).toOverview(today)

    assertThat(overview.campaigns).containsExactly(CampaignRow("Student discount", "Valid until 31 Mar 2027"))
    assertThat(overview.monthlyTotal).isEqualTo(sek(0))
  }

  @Test
  fun `the inviter's referral code is not a campaign row`() {
    val overview = data(
      referredBy = activeFriend,
      referredByCode = "FRIEND10",
      contracts = listOf(contract(discounts = listOf(discount("FRIEND10")))),
    ).toOverview(today)

    assertThat(overview.campaigns).isEmpty()
  }

  @Test
  fun `invite card comes first when the bundle is active or pending`() {
    val active = data(bundleYearlySavings = sek(1284), bundleCoversFullPeriod = true).toOverview(today)
    val pending = data(bundleYearlySavings = sek(1284)).toOverview(today)

    assertThat(active.inviteCardFirst).isTrue()
    assertThat(pending.inviteCardFirst).isTrue()
  }

  @Test
  fun `invite card comes first when every insurance is an accident insurance`() {
    val overview = data(contracts = listOf(contract(typeOfContract = "SE_ACCIDENT"))).toOverview(today)

    assertThat(overview.inviteCardFirst).isTrue()
  }

  @Test
  fun `bundle card comes first otherwise, also with no insurances`() {
    assertThat(data().toOverview(today).inviteCardFirst).isFalse()
    assertThat(data(contracts = emptyList()).toOverview(today).inviteCardFirst).isFalse()
  }
}
