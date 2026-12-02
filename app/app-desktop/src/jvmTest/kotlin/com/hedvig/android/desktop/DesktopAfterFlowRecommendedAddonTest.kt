package com.hedvig.android.desktop

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import com.hedvig.android.app.urihandler.openAfterFlowRecommendedAddon
import com.hedvig.android.data.addons.data.AddonBannerSource
import com.hedvig.android.feature.addon.purchase.navigation.TravelAddonTriageKey
import com.hedvig.android.feature.home.home.navigation.HomeKey
import com.hedvig.android.logger.TestLogcatLoggingRule
import org.junit.Rule
import org.junit.Test

/**
 * Runs the recommended add-on link through the deep link matcher of the real staging graph, so every feature's
 * matchers compete for it exactly as they do when `HedvigApp` handles the tap.
 */
class DesktopAfterFlowRecommendedAddonTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  @Test
  fun `the staging travel add-on link opens the triage attributed to the after-flow sheet`() {
    val graph = createTestDesktopGraph(DesktopBackend.Staging)
    val backstack = newBackstackController().apply { seedIfEmpty(listOf(HomeKey)) }
    val openedUris = mutableListOf<String>()

    openAfterFlowRecommendedAddon(
      deepLink = "https://link.dev.hedvigit.com/travel-addon",
      matchDeepLink = graph.deepLinkMatcher::match,
      backstackController = backstack,
      openUri = { openedUris += it },
    )

    assertThat(backstack.entries.toList()).containsExactly(
      HomeKey,
      TravelAddonTriageKey(
        source = AddonBannerSource.TRAVEL_DEEPLINK,
        contractId = null,
        analyticsSource = AddonBannerSource.AFTER_FINISHING_SUCCESSFUL_FLOW,
      ),
    )
    assertThat(openedUris).isEmpty()
  }
}
