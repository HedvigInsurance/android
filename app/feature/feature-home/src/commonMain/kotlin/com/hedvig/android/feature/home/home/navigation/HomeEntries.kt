package com.hedvig.android.feature.home.home.navigation

import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation3.runtime.EntryProviderScope
import coil3.ImageLoader
import com.hedvig.android.compose.ui.dropUnlessResumed
import com.hedvig.android.data.addons.data.AddonBannerSource
import com.hedvig.android.data.coinsured.CoInsuredFlowType
import com.hedvig.android.feature.home.home.ui.FirstVetDestination
import com.hedvig.android.feature.home.home.ui.HomeDestination
import com.hedvig.android.feature.home.home.ui.HomeViewModel
import com.hedvig.android.feature.home.yearinreview.ui.YearInReviewDestination
import com.hedvig.android.feature.home.yearinreview.ui.YearInReviewViewModel
import com.hedvig.android.memberquickactions.InnerHelpCenterDestination
import com.hedvig.android.memberquickactions.QuickLinkDestination
import com.hedvig.android.navigation.common.HedvigNavKey
import com.hedvig.android.navigation.compose.Backstack
import com.hedvig.android.navigation.compose.NavSuiteSceneDecoratorStrategy
import com.hedvig.android.navigation.compose.add
import com.hedvig.android.ui.emergency.FirstVetSection
import dev.zacsweers.metrox.viewmodel.metroViewModel

fun EntryProviderScope<HedvigNavKey>.homeEntries(
  nestedEntries: EntryProviderScope<HedvigNavKey>.() -> Unit,
  backstack: Backstack,
  onNavigateToInbox: () -> Unit,
  onNavigateToNewConversation: () -> Unit,
  navigateToClaimDetails: (claimId: String) -> Unit,
  navigateToConnectPayment: () -> Unit,
  navigateToManualCharge: () -> Unit,
  navigateToConnectPayout: () -> Unit,
  navigateToContactInfo: () -> Unit,
  navigateToMissingInfo: (String, CoInsuredFlowType) -> Unit,
  navigateToHelpCenter: () -> Unit,
  navigateToQuickLink: (QuickLinkDestination) -> Unit,
  navigateToClaimChat: (resumeClaim: Boolean) -> Unit,
  navigateToChipIdScreen: () -> Unit,
  navigateToUsageData: () -> Unit,
  navigateToClaimRating: (claimId: String) -> Unit,
  openAppSettings: () -> Unit,
  openUrl: (String) -> Unit,
  openCrossSellUrl: (String) -> Boolean,
  openRecommendedAddon: (deepLink: String, AddonBannerSource) -> Unit,
  imageLoader: ImageLoader,
  navigateToAddonPurchaseFlow: (List<String>, AddonBannerSource) -> Unit,
) {
  entry<HomeKey>(metadata = NavSuiteSceneDecoratorStrategy.showNavBar()) {
    val viewModel: HomeViewModel = metroViewModel()
    val navigateToFirstVet: (List<FirstVetSection>) -> Unit = { sections -> backstack.add(FirstVetKey(sections)) }
    HomeDestination(
      viewModel = viewModel,
      onNavigateToInbox = dropUnlessResumed { onNavigateToInbox() },
      onNavigateToNewConversation = dropUnlessResumed { onNavigateToNewConversation() },
      navigateToClaimChat = dropUnlessResumed { resumeClaim -> navigateToClaimChat(resumeClaim) },
      onClaimDetailCardClicked = dropUnlessResumed { claimId: String ->
        navigateToClaimDetails(claimId)
      },
      navigateToConnectPayment = dropUnlessResumed { navigateToConnectPayment() },
      navigateToManualCharge = dropUnlessResumed { navigateToManualCharge() },
      navigateToConnectPayout = dropUnlessResumed { navigateToConnectPayout() },
      navigateToMissingInfo = dropUnlessResumed { contractId, type -> navigateToMissingInfo(contractId, type) },
      navigateToHelpCenter = dropUnlessResumed { navigateToHelpCenter() },
      navigateToQuickLink = dropUnlessResumed { destination ->
        // FirstVet lives inside feature-home; every other destination is routed by the caller.
        if (destination is InnerHelpCenterDestination.FirstVet) {
          navigateToFirstVet(destination.sections)
        } else {
          navigateToQuickLink(destination)
        }
      },
      openUrl = openUrl,
      openCrossSellUrl = openCrossSellUrl,
      openRecommendedAddon = openRecommendedAddon,
      openAppSettings = openAppSettings,
      navigateToFirstVet = dropUnlessResumed { sections -> navigateToFirstVet(sections) },
      navigateToYearInReview = dropUnlessResumed { backstack.add(YearInReviewKey) },
      navigateToContactInfo = dropUnlessResumed {
        navigateToContactInfo()
      },
      imageLoader = imageLoader,
      navigateToChipId = navigateToChipIdScreen,
      navigateToUsageData = dropUnlessResumed { navigateToUsageData() },
      navigateToClaimRating = dropUnlessResumed { claimId: String -> navigateToClaimRating(claimId) },
      navigateToAddonPurchaseFlow = dropUnlessResumed { ids: List<String>, source: AddonBannerSource ->
        navigateToAddonPurchaseFlow(ids, source)
      },
    )
  }
  entry<YearInReviewKey> {
    val viewModel: YearInReviewViewModel = metroViewModel()
    YearInReviewDestination(
      viewModel = viewModel,
      imageLoader = imageLoader,
      openUrl = openUrl,
      close = backstack::popBackstack,
    )
  }
  entry<FirstVetKey> { key ->
    FirstVetDestination(
      key.sections,
      navigateUp = backstack::navigateUp,
      navigateBack = backstack::popBackstack,
      openUrl = openUrl,
    )
  }
  nestedEntries()
}
