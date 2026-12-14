package com.hedvig.android.feature.connect.payment.trustly.ui

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import com.hedvig.android.logger.TestLogcatLoggingRule
import org.junit.Rule
import org.junit.Test

class LoadTrustlyCheckoutUrlTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  @Test
  fun `an https checkout url is loaded`() {
    val outcome = outcomeOf("https://checkout.trustly.com/checkout?token=1")

    assertThat(outcome.loaded).containsExactly("https://checkout.trustly.com/checkout?token=1")
    assertThat(outcome.refusals).isEqualTo(0)
  }

  @Test
  fun `a non-https checkout url is refused`() {
    for (url in listOf("http://checkout.trustly.com/checkout", "javascript:alert(1)", "file:///sdcard/page.html")) {
      val outcome = outcomeOf(url)

      assertThat(outcome.loaded).isEmpty()
      assertThat(outcome.refusals).isEqualTo(1)
    }
  }

  private fun outcomeOf(url: String): Outcome {
    val loaded = mutableListOf<String>()
    var refusals = 0
    loadTrustlyCheckoutUrl(url = url, loadUrl = { loaded += it }, onRefused = { refusals++ })
    return Outcome(loaded, refusals)
  }

  private data class Outcome(val loaded: List<String>, val refusals: Int)
}
