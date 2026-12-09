package com.hedvig.android.feature.connect.payment.trustly.sdk

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyCheckoutLog
import com.hedvig.android.logger.TestLogcatLoggingRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

@RunWith(AndroidJUnit4::class)
class TrustlyJavascriptInterfaceTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  @Test
  fun `a redirect that no installed app can open does not throw`() {
    val activity = Robolectric.buildActivity(RecordingActivity::class.java).setup().get()
    activity.throwActivityNotFound = true

    javascriptInterface(activity).handleTrustlyEvent(REDIRECT, "bankid:///?autostarttoken=token", null)
  }

  @Test
  fun `a redirect without a url starts nothing`() {
    val activity = Robolectric.buildActivity(RecordingActivity::class.java).setup().get()

    javascriptInterface(activity).handleTrustlyEvent(REDIRECT, null, null)

    assertThat(activity.startedIntents).isEmpty()
  }

  @Test
  fun `a redirect with a url opens it`() {
    val activity = Robolectric.buildActivity(RecordingActivity::class.java).setup().get()

    javascriptInterface(activity).handleTrustlyEvent(REDIRECT, "bankid:///?autostarttoken=token", null)

    assertThat(activity.startedIntents.map { it.action to it.dataString })
      .containsExactly(Intent.ACTION_VIEW to "bankid:///?autostarttoken=token")
  }

  private fun javascriptInterface(activity: Activity): TrustlyJavascriptInterface {
    val checkoutLog = TrustlyCheckoutLog(orderId = "1234")
    return TrustlyJavascriptInterface(
      activity = activity,
      webViewHandler = TrustlyWebView(activity, null, null, null, checkoutLog),
      checkoutLog = checkoutLog,
    )
  }

  private companion object {
    val REDIRECT = TrustlyEventType.REDIRECT.eventTypeLabel
  }
}

/**
 * Records what it is asked to start instead of starting it. With [throwActivityNotFound] it fails the way
 * the platform does when no installed app handles the intent, as when BankID is missing or disabled.
 */
class RecordingActivity : Activity() {
  val startedIntents = mutableListOf<Intent>()
  var throwActivityNotFound = false

  override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
    startedIntents += intent
    if (throwActivityNotFound) throw ActivityNotFoundException("No Activity found to handle $intent")
  }
}
