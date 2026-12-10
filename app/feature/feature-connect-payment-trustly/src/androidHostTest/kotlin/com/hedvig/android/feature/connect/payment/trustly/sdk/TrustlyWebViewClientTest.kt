package com.hedvig.android.feature.connect.payment.trustly.sdk

import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import com.hedvig.android.composewebview.AccompanistWebViewClient
import com.hedvig.android.composewebview.LoadingState
import com.hedvig.android.composewebview.WebContent
import com.hedvig.android.composewebview.WebViewState
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyCheckoutLog
import com.hedvig.android.logger.TestLogcatLoggingRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TrustlyWebViewClientTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  @Test
  fun `a second page load shows as loading again`() {
    val state = WebViewState(WebContent.Url("https://checkout.trustly.com/first"))
    val client = TrustlyWebViewClient(TrustlyCheckoutLog(orderId = "1234")).withState(state)
    val webView = WebView(ApplicationProvider.getApplicationContext())

    client.onPageStarted(webView, "https://checkout.trustly.com/first", null)
    client.onPageFinished(webView, "https://checkout.trustly.com/first")
    client.onPageStarted(webView, "https://checkout.trustly.com/second", null)

    assertThat(state.loadingState).isInstanceOf(LoadingState.Loading::class)
    assertThat(state.lastLoadedUrl).isEqualTo("https://checkout.trustly.com/second")
  }

  /**
   * The composable `WebView` hands the client its state, through a setter internal to `compose-webview`, so the test
   * sets the backing field directly.
   */
  private fun TrustlyWebViewClient.withState(state: WebViewState): TrustlyWebViewClient = apply {
    AccompanistWebViewClient::class.java.getDeclaredField("state").apply { isAccessible = true }.set(this, state)
  }
}
