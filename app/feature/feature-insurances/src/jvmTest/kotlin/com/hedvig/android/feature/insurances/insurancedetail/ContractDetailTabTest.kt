package com.hedvig.android.feature.insurances.insurancedetail

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.hedvig.android.logger.TestLogcatLoggingRule
import org.junit.Rule
import org.junit.Test

class ContractDetailTabTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  @Test
  fun `each tab is reached by its own deep link value`() {
    ContractDetailTab.entries.forEach { tab ->
      assertThat(ContractDetailTab.fromDeepLinkValue(tab.deepLinkValue)).isEqualTo(tab)
    }
  }

  @Test
  fun `the value is matched ignoring case and surrounding whitespace`() {
    assertThat(ContractDetailTab.fromDeepLinkValue("Documents")).isEqualTo(ContractDetailTab.Documents)
    assertThat(ContractDetailTab.fromDeepLinkValue(" COVERAGE ")).isEqualTo(ContractDetailTab.Coverage)
  }

  @Test
  fun `a missing, empty or unknown value opens the overview`() {
    assertThat(ContractDetailTab.fromDeepLinkValue(null)).isEqualTo(ContractDetailTab.Overview)
    assertThat(ContractDetailTab.fromDeepLinkValue("")).isEqualTo(ContractDetailTab.Overview)
    assertThat(ContractDetailTab.fromDeepLinkValue("details")).isEqualTo(ContractDetailTab.Overview)
  }

  @Test
  fun `the tab order matches the pager order`() {
    assertThat(ContractDetailTab.entries.toList())
      .isEqualTo(listOf(ContractDetailTab.Overview, ContractDetailTab.Coverage, ContractDetailTab.Documents))
  }
}
