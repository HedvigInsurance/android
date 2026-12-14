package com.hedvig.android.app.urihandler

import com.hedvig.android.app.navigation.BackstackController
import com.hedvig.android.data.addons.data.AddonBannerSource
import com.hedvig.android.feature.addon.purchase.navigation.TravelAddonTriageKey
import com.hedvig.android.navigation.common.HedvigNavKey

/**
 * Opens the recommended add-on banner of a cross-sell sheet. Its [deepLink] still decides what the triage screen
 * fetches, while the purchase is attributed to [attributedTo], the sheet showing the banner. A link that is not an
 * add-on deep link goes to [openUri].
 */
fun BackstackController.openRecommendedAddon(
  deepLink: String,
  attributedTo: AddonBannerSource,
  matchDeepLink: (String) -> HedvigNavKey?,
  openUri: (String) -> Unit,
) {
  val key = matchDeepLink(deepLink)
  if (key is TravelAddonTriageKey) {
    navigateToInAppLink(key.copy(analyticsSource = attributedTo))
  } else {
    openUri(deepLink)
  }
}
