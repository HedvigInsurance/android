package com.hedvig.android.feature.insurances.data

import com.hedvig.android.core.common.formatName
import com.hedvig.android.core.common.formatSsn
import com.hedvig.android.core.uidata.UiMoney
import com.hedvig.android.data.contract.ChipIdState
import com.hedvig.android.data.contract.ContractId
import com.hedvig.android.data.display.items.DisplayItem
import com.hedvig.android.data.productvariant.AddonVariant
import com.hedvig.android.data.productvariant.ProductVariant
import com.hedvig.android.design.system.hedvig.DateFormatter
import kotlin.String
import kotlinx.datetime.LocalDate

sealed interface InsuranceContract {
  val id: String
  val tierName: String?
  val displayName: String
  val contractHolderDisplayName: String
  val contractHolderSSN: String?
  val exposureDisplayName: String
  val productVariant: ProductVariant
  val displayItems: List<DisplayItem>
  val coInsured: List<InsuranceAgreement.CoInsured>
  val coOwners: List<InsuranceAgreement.CoInsured>
  val supportsEditCoInsured: Boolean
  val supportsEditCoOwners: Boolean
  val supportsAddressChange: Boolean
  val supportsTierChange: Boolean
  val supportsChangeMileage: Boolean
  val supportsRemovingAddon: Boolean
  val upcomingInsuranceAgreement: InsuranceAgreement?
  val isTerminated: Boolean
  val addons: List<Addon>?
  val existingAddons: List<ContractAddon>
  val availableAddons: List<AvailableAddon>

  val cost: MonthlyCost?

  val basePremium: UiMoney

  val chipId: ChipIdState

  val supportsTermination: Boolean

  val supportsWithdrawal: Boolean

  data class EstablishedInsuranceContract(
    override val id: String,
    override val displayName: String,
    override val contractHolderDisplayName: String,
    override val contractHolderSSN: String?,
    override val exposureDisplayName: String,
    val inceptionDate: LocalDate,
    val terminationDate: LocalDate?,
    val currentInsuranceAgreement: InsuranceAgreement,
    override val upcomingInsuranceAgreement: InsuranceAgreement?,
    val renewalDate: LocalDate?,
    override val supportsAddressChange: Boolean,
    override val supportsEditCoInsured: Boolean,
    override val supportsEditCoOwners: Boolean,
    override val supportsTierChange: Boolean,
    override val supportsChangeMileage: Boolean,
    override val isTerminated: Boolean,
    override val tierName: String?,
    override val existingAddons: List<ContractAddon>,
    override val availableAddons: List<AvailableAddon>,
    override val chipId: ChipIdState,
    override val supportsTermination: Boolean,
    override val supportsWithdrawal: Boolean,
  ) : InsuranceContract {
    override val productVariant: ProductVariant = currentInsuranceAgreement.productVariant
    override val displayItems: List<DisplayItem> = currentInsuranceAgreement.displayItems
    override val coInsured: List<InsuranceAgreement.CoInsured> = currentInsuranceAgreement.coInsured
    override val coOwners: List<InsuranceAgreement.CoInsured> = currentInsuranceAgreement.coOwners
    override val addons: List<Addon>? = currentInsuranceAgreement.addons
    override val cost: MonthlyCost? = currentInsuranceAgreement.cost
    override val basePremium: UiMoney = currentInsuranceAgreement.basePremium
    override val supportsRemovingAddon: Boolean = existingAddons.any {
      it.isRemovable && it.status !is ContractAddon.Status.EndsAt
    }
  }

  data class PendingInsuranceContract(
    override val id: String,
    override val tierName: String?,
    override val displayName: String,
    override val contractHolderDisplayName: String,
    override val contractHolderSSN: String?,
    override val exposureDisplayName: String,
    override val productVariant: ProductVariant,
    override val displayItems: List<DisplayItem>,
    override val addons: List<Addon>?,
    override val cost: MonthlyCost?,
    override val basePremium: UiMoney,
    override val chipId: ChipIdState,
    override val supportsTermination: Boolean,
    override val supportsWithdrawal: Boolean,
  ) : InsuranceContract {
    override val coInsured: List<InsuranceAgreement.CoInsured> = listOf()
    override val coOwners: List<InsuranceAgreement.CoInsured> = listOf()
    override val supportsEditCoInsured: Boolean = false
    override val supportsEditCoOwners: Boolean = false
    override val supportsAddressChange: Boolean = false
    override val supportsTierChange: Boolean = false
    override val supportsChangeMileage: Boolean = false
    override val supportsRemovingAddon: Boolean = false
    override val upcomingInsuranceAgreement: InsuranceAgreement? = null
    override val isTerminated: Boolean = false
    override val existingAddons: List<ContractAddon> = emptyList()
    override val availableAddons: List<AvailableAddon> = emptyList()
  }
}

data class Addon(
  val addonVariant: AddonVariant,
  val premium: UiMoney,
)

data class ContractAddon(
  val relatedContractId: ContractId,
  val addonVariant: AddonVariant,
  val displayName: String,
  val description: String,
  val status: Status,
  val isUpgradable: Boolean,
  val isRemovable: Boolean,
) {
  sealed interface Status {
    data class ActiveFrom(val date: LocalDate) : Status

    data class EndsAt(val date: LocalDate) : Status

    data object Unknown : Status
  }
}

data class AvailableAddon(
  val relatedContractId: ContractId,
  val displayName: String,
  val description: String,
)

data class MonthlyCost(
  val monthlyGross: UiMoney,
  val monthlyNet: UiMoney,
  val discounts: List<AgreementDiscount>,
)

data class AgreementDiscount(
  val displayName: String,
  val displayValue: String,
  val explanation: String,
  val campaignCode: String,
)

data class InsuranceAgreement(
  val activeFrom: LocalDate,
  val activeTo: LocalDate,
  val displayItems: List<DisplayItem>,
  val productVariant: ProductVariant,
  val certificateUrl: String?,
  val coInsured: List<CoInsured>,
  val coOwners: List<CoInsured>,
  val creationCause: CreationCause,
  val addons: List<Addon>?,
  val cost: MonthlyCost?,
  val basePremium: UiMoney,
) {
  data class CoInsured(
    private val ssn: String?,
    private val birthDate: LocalDate?,
    private val firstName: String?,
    private val lastName: String?,
    val activatesOn: LocalDate?,
    val terminatesOn: LocalDate?,
    val hasMissingInfo: Boolean,
  ) {
    fun getDisplayName() = formatName(firstName, lastName)

    fun getSsnOrBirthDate(dateTimeFormatter: DateFormatter) = if (ssn != null) {
      formatSsn(ssn)
    } else {
      birthDate
        ?.let { dateTimeFormatter.format(it) }
    }
  }

  enum class CreationCause {
    UNKNOWN,
    NEW_CONTRACT,
    RENEWAL,
    MIDTERM_CHANGE,
  }
}
