package com.hedvig.android.feature.connect.payment.trustly.sdk

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Build
import android.webkit.WebView
import android.webkit.WebViewRenderProcess
import android.webkit.WebViewRenderProcessClient
import androidx.annotation.RequiresApi
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyCheckoutLog
import com.hedvig.android.logger.logcat

@SuppressLint("ViewConstructor")
class TrustlyWebView(
  activity: Activity,
  val successHandler: TrustlyCheckoutSuccessHandler?,
  val errorHandler: TrustlyCheckoutErrorHandler?,
  val abortHandler: TrustlyCheckoutAbortHandler?,
  private val checkoutLog: TrustlyCheckoutLog,
) : WebView(activity) {
  init {
    setupWebView(activity)
  }

  private fun setupWebView(activity: Activity) {
    try {
      configWebSettings()
      addJavascriptInterface(TrustlyJavascriptInterface(activity, this, checkoutLog), TrustlyJavascriptInterface.NAME)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        setWebViewRenderProcessClient(TrustlyRenderProcessClient(checkoutLog))
      }
    } catch (e: Exception) {
      if (e is WebSettingsException) {
        logcat { "TrustlyWebView: configWebView: Could not config WebSettings | ${e.message}" }
      } else {
        logcat { "TrustlyWebView: configWebView: Unknown Problem happened | ${e.message}" }
      }
    }
  }

  override fun destroy() {
    checkoutLog.webViewDestroyed()
    super.destroy()
  }

  @SuppressLint("SetJavaScriptEnabled")
  @Throws(WebSettingsException::class)
  private fun configWebSettings() {
    try {
      val webSettings = settings
      webSettings.javaScriptEnabled = true
      webSettings.domStorageEnabled = true
      webSettings.javaScriptCanOpenWindowsAutomatically = true
      webSettings.setSupportMultipleWindows(true)
    } catch (e: Exception) {
      throw WebSettingsException(e.message)
    }
  }
}

/** Logs when the page's renderer stops responding and when it recovers. Does nothing else, as without it. */
@RequiresApi(Build.VERSION_CODES.Q)
private class TrustlyRenderProcessClient(
  private val checkoutLog: TrustlyCheckoutLog,
) : WebViewRenderProcessClient() {
  override fun onRenderProcessUnresponsive(view: WebView, renderer: WebViewRenderProcess?) {
    checkoutLog.renderProcessUnresponsive()
  }

  override fun onRenderProcessResponsive(view: WebView, renderer: WebViewRenderProcess?) {
    checkoutLog.renderProcessResponsive()
  }
}
