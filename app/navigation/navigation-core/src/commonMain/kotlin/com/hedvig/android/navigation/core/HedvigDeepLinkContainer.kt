package com.hedvig.android.navigation.core

import com.hedvig.android.core.buildconstants.HedvigBuildConstants
import com.hedvig.android.core.common.di.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

interface HedvigDeepLinkContainer {
  val home: List<String> // Home destination, the start destination of the app
  val yearInReview: List<String> // The year in review stories, opened from home
  val helpCenter: List<String> // The help center root screen
  val helpCenterCommonTopic: List<String> // A common topic inside the help center
  val helpCenterQuestion: List<String> // A specific question inside the help center
  val puppyGuide: List<String> // The puppy guide list screen, inside the help center

  val insurances: List<String> // The insurances destination, which also shows cross sells
  val claimFlow: List<String> // The claim flow starting pledge destination

  /**
   * A link to a contract without an id, which should fall back to the same behavior that [insurances] gives us.
   * This is required so that it takes over the [contract] link in scenarios where the ID is not provided. Otherwise
   * the deep link is still matched but the contractId is not present, which results in a crash.
   */
  val contractWithoutContractId: List<String>

  /**
   * A specific contract destination with a contractId. If none match, an empty screen is shown.
   * The optional `destination` (`overview`, `coverage` or `documents`) picks the tab it opens on; a missing or unknown
   * value opens `overview`.
   */
  val contract: List<String>

  // No contractId, either a screen with a list or redirect further
  val editCoInsuredWithoutContractId: List<String>

  // A specific destination  for editing co-insured with a contractId. If none match, an error screen is shown
  val editCoInsured: List<String>

  /**
   * Same as [editCoInsured] but only allows to edit co-owner related contracts instead
   */
  val editCoOwners: List<String>

  val terminateInsurance: List<String> // The screen with a list of insurances eligible for self-service cancellation

  val forever: List<String> // The forever/referrals destination, showing the existing discount and the unique code

  val profile: List<String> // The profile screen, which acts as a gateway to several app settings

  // Payin account overview, where the member sees their current payin method and can change it
  val connectPayment: List<String>
  val connectSwish: List<String> // Goes straight into the Swish payin setup flow
  val directDebit: List<String> // Goes straight into the Trustly direct debit connection flow
  val eurobonus: List<String> // The destination allowing to edit your current Eurobonus (SAS) number
  val payments: List<String> // The payments screen, showing the payments history and the upcoming payment information
  val payout: List<String> // Payout connection overview screen, can see existing options and change/add payout options
  val deleteAccount: List<String> // The screen where the member may request for their account data to be GDPR wiped

  // The screen where one can change their contact information, like their email and phone.
  val contactInfo: List<String>

  val chat: List<String> // Hedvig Chat
  val inbox: List<String> // Hedvig CBM inbox
  val conversation: List<String> // Hedvig specific CBM conversation

  val travelAddon: List<String> // Travel addon purchase flow
  val travelAddonWithContractId: List<String>
  val carAddon: List<String> // Travel addon purchase flow
  val carAddonWithContractId: List<String>
  val travelCertificate: List<String> // The screen which shows existing and allows creating new travel certificates

  // The screen where member can choose insurance to change tier and deductible
  val changeTierWithoutContractId: List<String>
  val changeTierWithContractId: List<String> // The screen where member can change tier and deductible

  // The screen where member can choose which car insurance to change the yearly mileage for
  val changeMileageWithoutContractId: List<String>
  val changeMileageWithContractId: List<String> // The screen where member can change the yearly mileage of a car

  val claimDetails: List<String> // The screen where member can see the details of a specific claim

  val insuranceEvidence: List<String> // The screen where member can generate insurance evidence

  // the screen where member can start moving flow to change address
  // for their home insurance
  val moveContract: List<String>

  /**
   * Builds a deep link with the right prefix for the current app flavor, being provided a [suffix] which is everything
   * that comes after `/` which follows the base deeplink domain
   */
  fun buildDeepLink(suffix: String): String

  val petIdWithoutContractId: List<String>

  val petIdWithContractId: List<String>

  val manualCharge: List<String>
}

@ContributesBinding(AppScope::class)
@SingleIn(AppScope::class)
@Inject
internal class HedvigDeepLinkContainerImpl(
  hedvigBuildConstants: HedvigBuildConstants,
) : HedvigDeepLinkContainer {
  private val baseDeepLinkDomains = hedvigBuildConstants.deepLinkHosts.map { "https://$it" }

  // Home matches ONLY the bare deep-link domain (no path). It is not a catch-all: an unrecognised path
  // (e.g. ".../home" or ".../something-new") matches no pattern and the matcher returns null. The real
  // "unknown link on one of our hosts -> land on Home" fallback lives in ExternalDeepLinkHandler (:app),
  // because Nav3 patterns are exact and cannot express a wildcard here.
  override val home: List<String> = baseDeepLinkDomains
  override val helpCenter: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/help-center"
  }

  // Sample url: https://hedvigdevelop.page.link/help-center/topic?id=1
  override val helpCenterCommonTopic: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/help-center/topic?id={id}"
  }

  // Sample url: https://hedvigdevelop.page.link/help-center/question?id=2
  override val helpCenterQuestion: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/help-center/question?id={id}"
  }

  override val yearInReview: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/year-in-review"
  }

  override val puppyGuide: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/puppy-guide"
  }

  override val insurances: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/insurances"
  }
  override val claimFlow: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/submit-claim"
  }
  override val contractWithoutContractId: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/contract"
  }
  override val contract: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/contract?contractId={contractId}&destination={destination}"
  }
  override val editCoInsuredWithoutContractId: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/edit-coinsured"
  }

  override val editCoInsured: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/edit-coinsured?contractId={contractId}"
  }
  override val editCoOwners: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/edit-coowners"
  }
  override val terminateInsurance: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/terminate-contract?contractId={contractId}"
  }

  override val forever: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain -> "$baseDeepLinkDomain/forever" }

  override val profile: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain -> "$baseDeepLinkDomain/profile" }
  override val connectPayment: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/connect-payment"
  }
  override val connectSwish: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/connect-swish"
  }
  override val directDebit: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/direct-debit"
  }
  override val eurobonus: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/eurobonus"
  }
  override val payments: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain -> "$baseDeepLinkDomain/payments" }
  override val payout: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain -> "$baseDeepLinkDomain/payout" }
  override val deleteAccount: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/delete-account"
  }
  override val contactInfo: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/contact-info"
  }

  override val chat: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain -> "$baseDeepLinkDomain/chat" }
  override val inbox: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain -> "$baseDeepLinkDomain/inbox" }
  override val conversation: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/conversation/{conversationId}"
  }
  override val travelAddon: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/travel-addon"
  }
  override val carAddon: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/car-plus-addon"
  }

  override val travelAddonWithContractId: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/travel-addon?contractId={contractId}"
  }
  override val carAddonWithContractId: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/car-plus-addon?contractId={contractId}"
  }

  override val travelCertificate: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/travelCertificate"
  }
  override val changeTierWithoutContractId: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/change-tier"
  }
  override val changeTierWithContractId: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/change-tier?contractId={contractId}"
  }
  override val changeMileageWithoutContractId: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/change-mileage"
  }
  override val changeMileageWithContractId: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/change-mileage?contractId={contractId}"
  }
  override val claimDetails: List<String> = baseDeepLinkDomains.flatMap { baseDeepLinkDomain ->
    listOf(
      "$baseDeepLinkDomain/claim-details?claimId={claimId}",
      "$baseDeepLinkDomain/claim-details?claimId={claimId}&openRating={openRating}",
    )
  }
  override val insuranceEvidence: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/insurance-evidence"
  }
  override val moveContract: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/move-contract"
  }

  override fun buildDeepLink(suffix: String): String {
    return "${baseDeepLinkDomains.first()}/$suffix"
  }

  override val petIdWithoutContractId: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/pet-id"
  }
  override val petIdWithContractId: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/pet-id?contractId={contractId}"
  }

  override val manualCharge: List<String> = baseDeepLinkDomains.map { baseDeepLinkDomain ->
    "$baseDeepLinkDomain/manual-charge"
  }
}
