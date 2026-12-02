package navigation

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.hedvig.android.data.addons.data.AddonBannerSource
import com.hedvig.android.feature.addon.purchase.navigation.AddonPurchaseKey
import com.hedvig.android.feature.addon.purchase.navigation.TravelAddonTriageKey
import com.hedvig.android.feature.addon.purchase.navigation.purchaseAttributionSource
import com.hedvig.android.feature.addon.purchase.navigation.toAddonPurchaseKey
import org.junit.Test

class AddonPurchaseKeyTest {
  @Test
  fun `a deep link opened from the after-flow sheet keeps its source and is attributed to the sheet`() {
    val key = TravelAddonTriageKey(
      source = AddonBannerSource.CAR_ADDON_DEEPLINK,
      contractId = "contractId",
      analyticsSource = AddonBannerSource.AFTER_FINISHING_SUCCESSFUL_FLOW,
    ).toAddonPurchaseKey(listOf("contractId"))

    assertThat(key.source).isEqualTo(AddonBannerSource.CAR_ADDON_DEEPLINK)
    assertThat(key.purchaseAttributionSource).isEqualTo(AddonBannerSource.AFTER_FINISHING_SUCCESSFUL_FLOW)
  }

  @Test
  fun `an external deep link is attributed to its own source`() {
    val key = TravelAddonTriageKey(
      source = AddonBannerSource.TRAVEL_DEEPLINK,
      contractId = null,
    ).toAddonPurchaseKey(listOf("a", "b"))

    assertThat(key.insuranceIds).isEqualTo(listOf("a", "b"))
    assertThat(key.purchaseAttributionSource).isEqualTo(AddonBannerSource.TRAVEL_DEEPLINK)
  }

  @Test
  fun `a key without an analytics source is attributed to its source`() {
    val key = AddonPurchaseKey(source = AddonBannerSource.INSURANCES_TAB)

    assertThat(key.purchaseAttributionSource).isEqualTo(AddonBannerSource.INSURANCES_TAB)
  }
}
