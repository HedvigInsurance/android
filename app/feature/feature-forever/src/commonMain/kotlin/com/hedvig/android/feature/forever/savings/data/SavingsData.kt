package com.hedvig.android.feature.forever.savings.data

import com.hedvig.android.core.uidata.UiMoney
import kotlinx.datetime.LocalDate

/** What the Spara tab reads from the backend, before any of its rules are applied. */
internal data class SavingsData(
  /** The bundle discount over a year, counting insurances that have not started yet. Null when there is none. */
  val bundleYearlySavings: UiMoney?,
  /** True only when every insurance the bundle counts already gets it. False proves nothing on its own. */
  val bundleCoversFullPeriod: Boolean,
  val perFriendDiscount: UiMoney?,
  val referrals: List<FriendDiscount>,
  val referredBy: FriendDiscount?,
  val referredByCode: String?,
  val contracts: List<SavingsContract>,
)

internal data class FriendDiscount(
  val isActive: Boolean,
  val activeDiscount: UiMoney?,
)

internal data class SavingsContract(
  val typeOfContract: String,
  /** When the current agreement took effect. Null for an insurance that has not been activated yet. */
  val startDate: LocalDate?,
  val isPending: Boolean,
  /** Campaign codes of the discounts applied to this insurance's price today. */
  val todaysDiscountCodes: List<String>,
  val discounts: List<ContractDiscount>,
  val discountsInfo: String?,
)

internal data class ContractDiscount(
  val campaignCode: String,
  val description: String,
  val statusDescription: String,
  val status: ContractDiscountStatus,
)

internal enum class ContractDiscountStatus {
  Active,
  Pending,
  Terminated,
}
