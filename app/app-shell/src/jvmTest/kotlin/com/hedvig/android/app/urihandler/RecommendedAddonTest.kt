package com.hedvig.android.app.urihandler

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import com.hedvig.android.app.navigation.BackstackController
import com.hedvig.android.data.addons.data.AddonBannerSource
import com.hedvig.android.feature.addon.purchase.navigation.TravelAddonTriageKey
import com.hedvig.android.feature.home.home.navigation.HomeKey
import com.hedvig.android.logger.TestLogcatLoggingRule
import com.hedvig.android.navigation.common.HedvigNavKey
import org.junit.Rule
import org.junit.Test

internal class RecommendedAddonTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  private val controller = BackstackController(
    mutableStateListOf<HedvigNavKey>(HomeKey),
    mutableStateMapOf(),
    mutableStateOf(null),
    mutableStateOf(null),
  )

  @Test
  fun `an add-on deep link from the after-flow sheet keeps its source and is attributed to that sheet`() {
    assertOpensTriageAttributedTo(AddonBannerSource.AFTER_FINISHING_SUCCESSFUL_FLOW)
  }

  @Test
  fun `an add-on deep link from the home sheet keeps its source and is attributed to that sheet`() {
    assertOpensTriageAttributedTo(AddonBannerSource.HOME_CROSS_SELL_SHEET)
  }

  @Test
  fun `a link that is not an add-on deep link is opened as a uri`() {
    val openedUris = mutableListOf<String>()

    controller.openRecommendedAddon(
      deepLink = "https://hedvig.com",
      attributedTo = AddonBannerSource.HOME_CROSS_SELL_SHEET,
      matchDeepLink = { null },
      openUri = { openedUris += it },
    )

    assertThat(controller.entries.toList()).containsExactly(HomeKey)
    assertThat(openedUris).containsExactly("https://hedvig.com")
  }

  private fun assertOpensTriageAttributedTo(sheet: AddonBannerSource) {
    val openedUris = mutableListOf<String>()

    controller.openRecommendedAddon(
      deepLink = "car-addon",
      attributedTo = sheet,
      matchDeepLink = { TravelAddonTriageKey(AddonBannerSource.CAR_ADDON_DEEPLINK, "contractId") },
      openUri = { openedUris += it },
    )

    assertThat(controller.entries.toList()).containsExactly(
      HomeKey,
      TravelAddonTriageKey(
        source = AddonBannerSource.CAR_ADDON_DEEPLINK,
        contractId = "contractId",
        analyticsSource = sheet,
      ),
    )
    assertThat(openedUris).isEmpty()
  }
}
