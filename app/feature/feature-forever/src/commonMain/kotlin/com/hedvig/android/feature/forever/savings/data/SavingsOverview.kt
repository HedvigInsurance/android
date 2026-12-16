package com.hedvig.android.feature.forever.savings.data

import com.hedvig.android.core.uidata.UiCurrencyCode
import com.hedvig.android.core.uidata.UiMoney
import kotlinx.datetime.LocalDate

/** Everything the Spara tab shows, with the rules from the savings tab design applied. */
internal data class SavingsOverview(
  /** The lasting discounts deducted today: an active bundle plus friends. */
  val monthlyTotal: UiMoney,
  /** [monthlyTotal] times twelve, or null when there is nothing to multiply. */
  val yearlyTotal: UiMoney?,
  val bundle: BundleState,
  val friendsMonthly: UiMoney,
  val friendCount: Int,
  val perFriendDiscount: UiMoney?,
  /** Time-limited discounts, shown for information only and never part of the totals. */
  val campaigns: List<CampaignRow>,
  val inviteCardFirst: Boolean,
)

internal sealed interface BundleState {
  data object None : BundleState

  data class Active(val monthly: UiMoney) : BundleState

  /** Bought but not deducted yet, so not counted. [explanation] is the backend's text, when it sends one. */
  data class Pending(val explanation: String?) : BundleState
}

internal data class CampaignRow(
  val description: String,
  val statusDescription: String,
)

internal fun SavingsData.toOverview(today: LocalDate): SavingsOverview {
  val currency = bundleYearlySavings?.currencyCode ?: perFriendDiscount?.currencyCode ?: UiCurrencyCode.SEK
  val zero = UiMoney(0.0, currency)

  val bundle = bundleState(today)
  val friendDiscounts = (referrals + listOfNotNull(referredBy))
    .filter { it.isActive }
    .mapNotNull { it.activeDiscount }
  val friendsMonthly = friendDiscounts.fold(zero, UiMoney::plus)
  val bundleMonthly = (bundle as? BundleState.Active)?.monthly ?: zero
  val monthlyTotal = bundleMonthly + friendsMonthly

  val onlyAccident = contracts.isNotEmpty() && contracts.all { it.typeOfContract.contains(ACCIDENT) }
  return SavingsOverview(
    monthlyTotal = monthlyTotal,
    yearlyTotal = if (monthlyTotal.amount > 0) monthlyTotal.copy(amount = monthlyTotal.amount * 12) else null,
    bundle = bundle,
    friendsMonthly = friendsMonthly,
    friendCount = friendDiscounts.size,
    perFriendDiscount = perFriendDiscount,
    campaigns = campaignRows(),
    inviteCardFirst = bundle != BundleState.None || onlyAccident,
  )
}

/**
 * The backend's yearly figure includes insurances that have not started, and its full-period flag is also false for
 * a sticky bundle that is being deducted. So a false flag needs a second look: an insurance that has started and
 * carries a bundle line in today's price proves the bundle is deducted now.
 */
private fun SavingsData.bundleState(today: LocalDate): BundleState {
  val yearly = bundleYearlySavings ?: return BundleState.None
  val deductedToday = bundleCoversFullPeriod || contracts.any { contract ->
    !contract.isPending &&
      contract.startDate != null &&
      contract.startDate <= today &&
      BUNDLE in contract.todaysDiscountCodes
  }
  if (deductedToday) {
    return BundleState.Active(yearly.copy(amount = yearly.amount / 12))
  }
  val explanation = contracts.firstNotNullOfOrNull { it.discountsInfo }
    ?: contracts.flatMap { it.discounts }.firstOrNull { it.campaignCode == BUNDLE }?.statusDescription
  return BundleState.Pending(explanation)
}

private fun SavingsData.campaignRows(): List<CampaignRow> {
  return contracts
    .flatMap { it.discounts }
    .filter { it.status == ContractDiscountStatus.Active }
    .filter { it.campaignCode != BUNDLE && it.campaignCode != referredByCode }
    .distinctBy { it.campaignCode }
    .map { CampaignRow(description = it.description, statusDescription = it.statusDescription) }
}

private const val BUNDLE = "BUNDLE"
private const val ACCIDENT = "ACCIDENT"
