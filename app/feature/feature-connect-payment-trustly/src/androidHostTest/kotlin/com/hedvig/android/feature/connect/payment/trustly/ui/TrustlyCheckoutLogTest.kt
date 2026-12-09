package com.hedvig.android.feature.connect.payment.trustly.ui

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.doesNotContain
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.LogcatLogger
import com.hedvig.android.logger.TestLogcatLoggingRule
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import org.junit.Rule
import org.junit.Test

class TrustlyCheckoutLogTest {
  private val lines = mutableListOf<String>()

  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule(
    testLogcatLogger = object : LogcatLogger {
      override fun log(priority: LogPriority, throwable: Throwable?, tag: String?, message: () -> String) {
        lines += message()
      }
    },
  )

  private val checkoutUrl =
    "https://checkout.test.trustly.com/checkout?SessionID=secret-session-0123456789&OrderID=8470584808#top"

  @Test
  fun `the order id is read from the checkout url, and nothing unsafe is`() {
    assertThat(trustlyOrderIdOrNull(checkoutUrl)).isEqualTo("8470584808")
    assertThat(trustlyOrderIdOrNull("https://checkout.trustly.com/checkout?orderId=42")).isEqualTo("42")
    assertThat(trustlyOrderIdOrNull("https://checkout.trustly.com/checkout?SessionID=1")).isNull()
    assertThat(trustlyOrderIdOrNull("https://checkout.trustly.com/checkout?OrderID=1%20or%20name@mail.com")).isNull()
    assertThat(trustlyOrderIdOrNull(null)).isNull()
  }

  @Test
  fun `a BankID redirect logs only its scheme, host, parameter names and the redirect parameter's shape`() {
    val bankId = loggableUrl("https://app.bankid.com/?autostarttoken=secret-token-value&redirect=null")!!
    assertThat(bankId.scheme).isEqualTo("https")
    assertThat(bankId.host).isEqualTo("app.bankid.com")
    assertThat(bankId.queryNames).containsExactly("autostarttoken", "redirect")
    assertThat(bankId.redirect).isEqualTo("null")

    val withReturn = loggableUrl("bankid:///?autostarttoken=x&redirect=https%3A%2F%2Flink.hedvig.com%2Fpath%3Fa%3Db")!!
    assertThat(withReturn.scheme).isEqualTo("bankid")
    assertThat(withReturn.host).isNull()
    assertThat(withReturn.redirect).isEqualTo("https://link.hedvig.com")

    assertThat(loggableUrl("https://app.bankid.com/?autostarttoken=x")!!.redirect).isEqualTo("absent")
    assertThat(loggableUrl("https://app.bankid.com/?redirect=")!!.redirect).isEqualTo("empty")
    assertThat(loggableUrl("https://app.bankid.com/?redirect=garbage")!!.redirect).isEqualTo("present")
  }

  @Test
  fun `user info, ports, query values and id-like path segments never reach the fields`() {
    val fields = loggableUrl("https://me%40mail.com:pw@Checkout.Trustly.com:443/checkout/a1b2c3d4e5f6/step?x=1")!!
    assertThat(fields.host).isEqualTo("checkout.trustly.com")
    assertThat(fields.path).isEqualTo("/checkout/{id}/step")
    assertThat(loggableUrl("https://a.com/?n%C3%A4me=1&ok=2")!!.queryNames).containsExactly("?", "ok")
  }

  @Test
  fun `the redirect line counts redirects and carries no query value`() {
    val log = TrustlyCheckoutLog(orderId = trustlyOrderIdOrNull(checkoutUrl))

    log.redirect("https://app.bankid.com/?autostarttoken=secret-token-value&redirect=null")
    log.redirect("https://app.bankid.com/?autostarttoken=secret-token-value&redirect=null")

    assertThat(lines).containsExactly(
      "TrustlyCheckout: redirect orderId=8470584808 n=1 scheme=https host=app.bankid.com " +
        "params=autostarttoken,redirect redirect=null",
      "TrustlyCheckout: redirect orderId=8470584808 n=2 scheme=https host=app.bankid.com " +
        "params=autostarttoken,redirect redirect=null",
    )
    lines.forEach { assertThat(it).doesNotContain("secret") }
  }

  @Test
  fun `coming back reports the time in the background and since the outstanding redirect`() {
    val time = TestTimeSource()
    val log = TrustlyCheckoutLog(orderId = "42", timeSource = time)
    log.foreground()
    log.redirect("bankid:///?autostarttoken=x")
    time += 2.seconds
    log.background()
    time += 30.seconds
    log.foreground()
    log.foreground()

    assertThat(lines.drop(1)).containsExactly(
      "TrustlyCheckout: background orderId=42 redirects=1",
      "TrustlyCheckout: foreground orderId=42 secondsInBackground=30 secondsSinceRedirect=32 redirects=1",
    )
  }

  @Test
  fun `the checkout end is logged exactly once, with the first reason`() {
    val time = TestTimeSource()
    val log = TrustlyCheckoutLog(orderId = "42", timeSource = time)
    log.redirect("bankid:///?autostarttoken=x")
    time += 75.seconds

    log.ended(TrustlyLeaveReason.Abort)
    log.left(activityFinishing = false)
    log.ended(TrustlyLeaveReason.Success)

    assertThat(lines.filter { " end " in it }).containsExactly(
      "TrustlyCheckout: end orderId=42 reason=abort redirects=1 lastStep=redirect secondsOpen=75",
    )
  }

  @Test
  fun `leaving the screen without a Trustly event logs why`() {
    TrustlyCheckoutLog(orderId = null).apply { toolbarBack() }.left(activityFinishing = true)
    TrustlyCheckoutLog(orderId = null).left(activityFinishing = true)
    TrustlyCheckoutLog(orderId = null).left(activityFinishing = false)

    assertThat(lines).containsExactly(
      "TrustlyCheckout: end orderId=none reason=toolbar_back redirects=0 lastStep=opened secondsOpen=0",
      "TrustlyCheckout: end orderId=none reason=activity_finishing redirects=0 lastStep=opened secondsOpen=0",
      "TrustlyCheckout: end orderId=none reason=left redirects=0 lastStep=opened secondsOpen=0",
    )
  }

  @Test
  fun `leaving without going to the background keeps the last real step`() {
    val log = TrustlyCheckoutLog(orderId = "42")
    log.redirect("bankid:///?autostarttoken=x")
    log.background()
    log.foreground()
    log.pageFinished("https://checkout.trustly.com/checkout?OrderID=42")

    log.left(activityFinishing = false)

    assertThat(lines.last()).isEqualTo(
      "TrustlyCheckout: end orderId=42 reason=left redirects=1 lastStep=page_finished secondsOpen=0",
    )
  }

  @Test
  fun `the leave reason prefers the toolbar over a finishing activity`() {
    assertThat(trustlyLeaveReason(toolbarBackPressed = true, activityFinishing = true))
      .isEqualTo(TrustlyLeaveReason.ToolbarBack)
    assertThat(trustlyLeaveReason(toolbarBackPressed = false, activityFinishing = true))
      .isEqualTo(TrustlyLeaveReason.ActivityFinishing)
    assertThat(trustlyLeaveReason(toolbarBackPressed = false, activityFinishing = false))
      .isEqualTo(TrustlyLeaveReason.LeftScreen)
  }
}
