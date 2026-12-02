package com.hedvig.android.app.urihandler

import com.hedvig.android.app.navigation.BackstackController
import com.hedvig.android.data.addons.data.AddonBannerSource
import com.hedvig.android.feature.addon.purchase.navigation.TravelAddonTriageKey
import com.hedvig.android.navigation.common.HedvigNavKey

/**
 * Opens the recommended add-on of the cross-sell sheet shown after a finished flow. Its [deepLink] still decides which
 * add-ons the flow offers, while the purchase is attributed to that sheet. A link that is not an add-on deep link goes
 * to [openUri].
 */
internal fun openAfterFlowRecommendedAddon(
  deepLink: String,
  matchDeepLink: (String) -> HedvigNavKey?,
  backstackController: BackstackController,
  openUri: (String) -> Unit,
) {
  val key = matchDeepLink(deepLink)
  if (key is TravelAddonTriageKey) {
    backstackController.navigateToInAppLink(
      key.copy(analyticsSource = AddonBannerSource.AFTER_FINISHING_SUCCESSFUL_FLOW),
    )
  } else {
    openUri(deepLink)
  }
}
