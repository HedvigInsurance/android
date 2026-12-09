package com.hedvig.android.feature.insurances.data

import arrow.core.Either
import arrow.core.right
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.core.common.di.AppScope
import com.hedvig.android.core.uidata.UiCurrencyCode
import com.hedvig.android.core.uidata.UiMoney
import com.hedvig.android.data.contract.ChipIdState
import com.hedvig.android.data.contract.ContractGroup
import com.hedvig.android.data.contract.ContractType
import com.hedvig.android.data.productvariant.ProductVariant
import com.hedvig.android.feature.insurances.data.InsuranceContract.EstablishedInsuranceContract
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.LocalDate

@Inject
@SingleIn(AppScope::class)
internal class GetInsuranceContractsUseCaseDemo : GetInsuranceContractsUseCase {
  override fun invoke(): Flow<Either<ErrorMessage, List<InsuranceContract>>> {
    return flowOf(
      listOf(
        EstablishedInsuranceContract(
          "1",
          "Test123",
          exposureDisplayName = "Test exposure",
          inceptionDate = LocalDate.fromEpochDays(200),
          terminationDate = LocalDate.fromEpochDays(400),
          currentInsuranceAgreement = InsuranceAgreement(
            activeFrom = LocalDate.fromEpochDays(240),
            activeTo = LocalDate.fromEpochDays(340),
            displayItems = listOf(),
            productVariant = ProductVariant(
              displayName = "Variant",
              contractGroup = ContractGroup.RENTAL,
              contractType = ContractType.SE_APARTMENT_RENT,
              partner = null,
              perils = listOf(),
              insurableLimits = listOf(),
              documents = listOf(),
              displayTierName = "Standard",
              tierDescription = "Our most standard coverage",
              termsVersion = "SE_DOG_STANDARD-20230330-HEDVIG-null",
            ),
            certificateUrl = null,
            creationCause = InsuranceAgreement.CreationCause.NEW_CONTRACT,
            coOwners = listOf(),
            coInsured = listOf(
              InsuranceAgreement.CoInsured(
                ssn = "123",
                birthDate = LocalDate.fromEpochDays(300),
                firstName = "Test",
                lastName = "Testersson",
                activatesOn = null,
                terminatesOn = null,
                hasMissingInfo = false,
              ),
              InsuranceAgreement.CoInsured(
                ssn = "123",
                birthDate = LocalDate.fromEpochDays(600),
                firstName = "Test 1",
                lastName = "Testersson 2",
                activatesOn = null,
                terminatesOn = null,
                hasMissingInfo = false,
              ),
              InsuranceAgreement.CoInsured(
                ssn = null,
                birthDate = null,
                firstName = null,
                lastName = null,
                activatesOn = null,
                terminatesOn = null,
                hasMissingInfo = true,
              ),
            ),
            addons = null,
            basePremium = UiMoney(89.0, UiCurrencyCode.SEK),
            cost = MonthlyCost(
              UiMoney(89.0, UiCurrencyCode.SEK),
              UiMoney(89.0, UiCurrencyCode.SEK),
              discounts = emptyList(),
            ),
          ),
          upcomingInsuranceAgreement = null,
          renewalDate = LocalDate.fromEpochDays(500),
          supportsAddressChange = false,
          supportsEditCoInsured = true,
          supportsEditCoOwners = false,
          isTerminated = false,
          contractHolderDisplayName = "Test Member",
          contractHolderSSN = "1111111111-33322",
          supportsTierChange = true,
          supportsChangeMileage = false,
          tierName = "STANDARD",
          existingAddons = emptyList(),
          availableAddons = emptyList(),
          chipId = ChipIdState.NotRequired,
          supportsTermination = true,
          supportsWithdrawal = false,
        ),
      ).right(),
    )
  }
}
