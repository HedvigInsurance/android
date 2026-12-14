package com.hedvig.android.feature.insurances.data

import arrow.core.Either
import arrow.core.raise.either
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import com.hedvig.android.apollo.ErrorMessage
import com.hedvig.android.apollo.safeFlow
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.core.common.di.AppScope
import com.hedvig.android.core.common.formatName
import com.hedvig.android.core.common.formatSsn
import com.hedvig.android.core.uidata.UiMoney
import com.hedvig.android.data.contract.ChipIdState
import com.hedvig.android.data.contract.ContractGroup
import com.hedvig.android.data.contract.ContractId
import com.hedvig.android.data.contract.toContractGroup
import com.hedvig.android.data.display.items.DisplayItem
import com.hedvig.android.data.productvariant.toAddonVariant
import com.hedvig.android.data.productvariant.toProductVariant
import com.hedvig.android.feature.insurances.data.InsuranceContract.EstablishedInsuranceContract
import com.hedvig.android.feature.insurances.data.InsuranceContract.PendingInsuranceContract
import com.hedvig.android.featureflags.FeatureManager
import com.hedvig.android.featureflags.flags.Feature
import com.hedvig.android.logger.logcat
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import octopus.InsuranceContractsQuery
import octopus.fragment.AgreementDisplayItemFragment
import octopus.fragment.ContractCoInsuredFragment
import octopus.fragment.ContractCoOwnerFragment
import octopus.fragment.ContractFragment
import octopus.fragment.MonthlyCostFragment
import octopus.type.AgreementCreationCause
import octopus.type.DisplayItemOptions

internal interface GetInsuranceContractsUseCase {
  fun invoke(): Flow<Either<ErrorMessage, List<InsuranceContract>>>
}

@Inject
@SingleIn(AppScope::class)
internal class GetInsuranceContractsUseCaseImpl(
  private val apolloClient: ApolloClient,
  private val featureManager: FeatureManager,
) : GetInsuranceContractsUseCase {
  override fun invoke(): Flow<Either<ErrorMessage, List<InsuranceContract>>> {
    return flow {
      while (currentCoroutineContext().isActive) {
        emitAll(
          apolloClient
            .query(
              InsuranceContractsQuery(
                addonsEnabled = true,
                options = Optional.present(
                  DisplayItemOptions(
                    hidePrice = Optional.present(true),
                    hideAddons = Optional.present(true),
                  ),
                ),
              ),
            )
            .fetchPolicy(FetchPolicy.CacheAndNetwork)
            .safeFlow(::ErrorMessage),
        )
        delay(3.seconds)
      }
    }.map { insuranceQueryResponse ->
      either {
        val insuranceQueryData = insuranceQueryResponse.bind()
        val contractHolderDisplayName = insuranceQueryData.getContractHolderDisplayName()
        val contractHolderSSN = insuranceQueryData.currentMember.ssn?.let { formatSsn(it) }
        val isMovingEnabledForMember =
          insuranceQueryData.currentMember.memberActions?.isMovingEnabled == true
        val isChangeMileageEnabled = featureManager.isFeatureEnabled(Feature.ENABLE_CHANGE_MILEAGE).first()

        val terminatedContracts = insuranceQueryData.currentMember.terminatedContracts.map {
          it.toContract(
            isTerminated = true,
            contractHolderDisplayName = contractHolderDisplayName,
            contractHolderSSN = contractHolderSSN,
            isMovingFlowEnabled = isMovingEnabledForMember,
            isChangeMileageEnabled = isChangeMileageEnabled,
          )
        }

        val activeContracts = insuranceQueryData.currentMember.activeContracts.map {
          it.toContract(
            isTerminated = false,
            contractHolderDisplayName = contractHolderDisplayName,
            contractHolderSSN = contractHolderSSN,
            isMovingFlowEnabled = isMovingEnabledForMember,
            isChangeMileageEnabled = isChangeMileageEnabled,
          )
        }

        val pendingContracts = insuranceQueryData.currentMember.pendingContracts.map {
          it.toPendingContract(
            contractHolderDisplayName = contractHolderDisplayName,
            contractHolderSSN = contractHolderSSN,
          )
        }
        terminatedContracts + activeContracts + pendingContracts
      }
    }
  }
}

private fun InsuranceContractsQuery.Data.getContractHolderDisplayName(): String = formatName(
  currentMember.firstName,
  currentMember.lastName,
)

private fun InsuranceContractsQuery.Data.CurrentMember.PendingContract.toPendingContract(
  contractHolderDisplayName: String,
  contractHolderSSN: String?,
): PendingInsuranceContract {
  return PendingInsuranceContract(
    id = this.id,
    tierName = this.productVariant.displayNameTier,
    displayName = this.productVariant.displayName,
    contractHolderDisplayName = contractHolderDisplayName,
    contractHolderSSN = contractHolderSSN,
    exposureDisplayName = exposureDisplayName,
    productVariant = this.productVariant.toProductVariant(),
    displayItems = this.displayItems.map { it.toDisplayItem() },
    addons = this.addons?.map {
      Addon(
        it.addonVariant.toAddonVariant(),
        premium = UiMoney.fromMoneyFragment(it.premium),
      )
    },
    cost = this.itemCost?.toMonthlyCost(),
    basePremium = UiMoney.fromMoneyFragment(this.basePremium),
    chipId = ChipIdState.NotRequired,
    supportsTermination = supportsTermination,
    supportsWithdrawal = supportsWithdrawal,
  )
}

private fun ContractFragment.toContract(
  isTerminated: Boolean,
  contractHolderDisplayName: String,
  contractHolderSSN: String?,
  isMovingFlowEnabled: Boolean,
  isChangeMileageEnabled: Boolean,
): EstablishedInsuranceContract {
  val contractGroup = this.currentAgreement.productVariant.typeOfContract.toContractGroup()
  val exposure = when (contractGroup) {
    ContractGroup.QASA_LANDLORD -> exposureDisplayNameShort
    else -> exposureDisplayName
  }
  return EstablishedInsuranceContract(
    id = id,
    tierName = currentAgreement.productVariant.displayNameTier,
    displayName = currentAgreement.productVariant.displayName,
    contractHolderDisplayName = contractHolderDisplayName,
    contractHolderSSN = contractHolderSSN,
    exposureDisplayName = exposure,
    inceptionDate = masterInceptionDate,
    renewalDate = upcomingChangedAgreement?.activeFrom,
    terminationDate = terminationDate,
    currentInsuranceAgreement = InsuranceAgreement(
      activeFrom = currentAgreement.activeFrom,
      activeTo = currentAgreement.activeTo,
      displayItems = currentAgreement.displayItems.map {
        it.toDisplayItem()
      },
      productVariant = currentAgreement.productVariant.toProductVariant(),
      certificateUrl = currentAgreement.certificateUrl,
      coInsured = coInsured?.map { it.toCoInsured() }.orEmpty(),
      coOwners = coOwners?.map { it.toCoInsured() }.orEmpty(),
      creationCause = currentAgreement.creationCause.toCreationCause(),
      addons = currentAgreement.addons?.map {
        Addon(
          it.addonVariant.toAddonVariant(),
          premium = UiMoney.fromMoneyFragment(it.premium),
        )
      },
      cost = currentAgreement.itemCost?.toMonthlyCost(),
      basePremium = UiMoney.fromMoneyFragment(currentAgreement.basePremium),
    ),
    upcomingInsuranceAgreement = upcomingChangedAgreement?.let {
      InsuranceAgreement(
        activeFrom = it.activeFrom,
        activeTo = it.activeTo,
        displayItems = it.displayItems.map { it.toDisplayItem() },
        productVariant = it.productVariant.toProductVariant(),
        certificateUrl = it.certificateUrl,
        coInsured = coInsured?.map { it.toCoInsured() }.orEmpty(),
        coOwners = coOwners?.map { it.toCoInsured() }.orEmpty(),
        creationCause = it.creationCause.toCreationCause(),
        addons = it.addons?.map {
          Addon(
            it.addonVariant.toAddonVariant(),
            premium = UiMoney.fromMoneyFragment(it.premium),
          )
        },
        cost = it.itemCost?.toMonthlyCost(),
        basePremium = UiMoney.fromMoneyFragment(it.basePremium),
      )
    },
    supportsAddressChange = supportsMoving && isMovingFlowEnabled,
    supportsEditCoInsured = supportsCoInsured,
    supportsEditCoOwners = supportsCoOwners,
    isTerminated = isTerminated,
    supportsTierChange = supportsChangeTier,
    supportsChangeMileage = supportsChangeMileage && isChangeMileageEnabled,
    existingAddons = existingAddons?.map {
      ContractAddon(
        relatedContractId = ContractId(id),
        addonVariant = it.addonVariant.toAddonVariant(),
        displayName = it.displayName,
        description = it.description,
        status = when {
          it.startDate != null -> ContractAddon.Status.ActiveFrom(it.startDate!!)
          it.endDate != null -> ContractAddon.Status.EndsAt(it.endDate!!)
          else -> ContractAddon.Status.Unknown
        },
        isUpgradable = it.isUpgradable,
        isRemovable = it.isRemovable,
      )
    }.orEmpty(),
    availableAddons = availableAddons?.map {
      AvailableAddon(
        relatedContractId = ContractId(id),
        displayName = it.displayName,
        description = it.description,
      )
    }.orEmpty(),
    chipId = when (isMissingPetId) {
      true -> ChipIdState.Missing
      false -> ChipIdState.NotRequired
    },
    supportsTermination = supportsTermination,
    supportsWithdrawal = supportsWithdrawal,
  )
}

private fun AgreementDisplayItemFragment.toDisplayItem(): DisplayItem {
  return DisplayItem.fromStrings(displayTitle, displayValue, displaySubtitle)
}

private fun MonthlyCostFragment.toMonthlyCost(): MonthlyCost {
  return MonthlyCost(
    monthlyGross = UiMoney.fromMoneyFragment(monthlyGross),
    monthlyNet = UiMoney.fromMoneyFragment(monthlyNet),
    discounts = discounts.map { discount ->
      AgreementDiscount(
        displayName = discount.displayName,
        displayValue = discount.displayValue,
        explanation = discount.explanation,
        campaignCode = discount.campaignCode,
      )
    },
  )
}

private fun AgreementCreationCause.toCreationCause() = when (this) {
  AgreementCreationCause.NEW_CONTRACT -> InsuranceAgreement.CreationCause.NEW_CONTRACT

  AgreementCreationCause.RENEWAL -> InsuranceAgreement.CreationCause.RENEWAL

  AgreementCreationCause.MIDTERM_CHANGE -> InsuranceAgreement.CreationCause.MIDTERM_CHANGE

  AgreementCreationCause.UNKNOWN,
  AgreementCreationCause.UNKNOWN__,
  -> InsuranceAgreement.CreationCause.UNKNOWN
}

private fun ContractCoInsuredFragment.toCoInsured(): InsuranceAgreement.CoInsured = InsuranceAgreement.CoInsured(
  firstName = firstName,
  lastName = lastName,
  ssn = ssn,
  birthDate = birthdate,
  activatesOn = activatesOn,
  terminatesOn = terminatesOn,
  hasMissingInfo = hasMissingInfo,
)

private fun ContractCoOwnerFragment.toCoInsured(): InsuranceAgreement.CoInsured = InsuranceAgreement.CoInsured(
  firstName = firstName,
  lastName = lastName,
  ssn = ssn,
  birthDate = birthdate,
  activatesOn = activatesOn,
  terminatesOn = terminatesOn,
  hasMissingInfo = hasMissingInfo,
)
