package com.hedvig.android.feature.forever.savings.data

import arrow.core.Either
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import com.hedvig.android.apollo.ErrorMessage
import com.hedvig.android.apollo.safeExecute
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.core.common.di.AppScope
import com.hedvig.android.core.uidata.UiMoney
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import octopus.SavingsTabQuery
import octopus.fragment.SavingsDiscountsDetailsFragment
import octopus.type.ContractDiscountStatus as GraphQlDiscountStatus
import octopus.type.MemberReferralStatus

internal interface SavingsRepository {
  suspend fun savingsData(): Either<ErrorMessage, SavingsData>
}

@Inject
@ContributesBinding(AppScope::class)
internal class SavingsRepositoryImpl(
  private val apolloClient: ApolloClient,
) : SavingsRepository {
  override suspend fun savingsData(): Either<ErrorMessage, SavingsData> = apolloClient
    .query(SavingsTabQuery())
    .fetchPolicy(FetchPolicy.NetworkOnly)
    .safeExecute(::ErrorMessage)
    .map { it.currentMember.toSavingsData() }
}

private fun SavingsTabQuery.Data.CurrentMember.toSavingsData(): SavingsData {
  val referredBy = referralInformation.referredBy
  return SavingsData(
    bundleYearlySavings = bundleDiscount?.yearlySavings?.let { UiMoney.fromMoneyFragment(it) },
    bundleCoversFullPeriod = bundleDiscount?.bundleDiscountCoversFullPeriod == true,
    perFriendDiscount = UiMoney.fromMoneyFragment(referralInformation.monthlyDiscountPerReferral),
    referrals = referralInformation.referrals.map {
      FriendDiscount(
        isActive = it.status == MemberReferralStatus.ACTIVE,
        activeDiscount = it.activeDiscount?.let { money -> UiMoney.fromMoneyFragment(money) },
      )
    },
    referredBy = referredBy?.let {
      FriendDiscount(
        isActive = it.status == MemberReferralStatus.ACTIVE,
        activeDiscount = it.activeDiscount?.let { money -> UiMoney.fromMoneyFragment(money) },
      )
    },
    referredByCode = referredBy?.code,
    contracts = activeContracts.map { contract ->
      SavingsContract(
        typeOfContract = contract.currentAgreement.productVariant.typeOfContract,
        startDate = contract.currentAgreement.activeFrom,
        isPending = false,
        todaysDiscountCodes = contract.currentAgreement.itemCost?.discounts.orEmpty().map { it.campaignCode },
        discounts = contract.discountsDetails.toContractDiscounts(),
        discountsInfo = contract.discountsDetails.discountsInfo,
      )
    } + pendingContracts.map { contract ->
      SavingsContract(
        typeOfContract = contract.productVariant.typeOfContract,
        startDate = null,
        isPending = true,
        todaysDiscountCodes = emptyList(),
        discounts = contract.discountsDetails.toContractDiscounts(),
        discountsInfo = contract.discountsDetails.discountsInfo,
      )
    },
  )
}

private fun SavingsDiscountsDetailsFragment.toContractDiscounts(): List<ContractDiscount> = discounts.map {
  ContractDiscount(
    campaignCode = it.campaignCode,
    description = it.description,
    statusDescription = it.statusDescription,
    status = when (it.discountStatus) {
      GraphQlDiscountStatus.ACTIVE -> ContractDiscountStatus.Active
      GraphQlDiscountStatus.PENDING -> ContractDiscountStatus.Pending
      else -> ContractDiscountStatus.Terminated
    },
  )
}
