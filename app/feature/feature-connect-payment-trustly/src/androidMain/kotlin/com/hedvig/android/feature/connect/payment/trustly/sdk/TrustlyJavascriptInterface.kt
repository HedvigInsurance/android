package com.hedvig.android.feature.connect.payment.trustly.sdk

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.webkit.JavascriptInterface
import androidx.core.net.toUri
import com.hedvig.android.feature.connect.payment.trustly.ui.TRUSTLY_REDIRECT_REQUEST_CODE
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyCheckoutLog
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat

class TrustlyJavascriptInterface(
  private val activity: Activity,
  private val webViewHandler: TrustlyWebView,
  private val checkoutLog: TrustlyCheckoutLog,
) {
  @Suppress("unused")
  @JavascriptInterface
  fun handleTrustlyEvent(typeLabel: String?, url: String?, packageName: String?) {
    val eventType = TrustlyEventType.valueForEventTypeLabel(typeLabel)
    logcat {
      "Trustly Webview handleTrustlyEvent:$typeLabel | host:${url?.toUri()?.host} | orderId=${checkoutLog.orderId}"
    }
    when (eventType) {
      TrustlyEventType.SUCCESS -> {
        webViewHandler.successHandler?.onTrustlyCheckoutSuccess()
      }

      TrustlyEventType.ABORT -> {
        webViewHandler.abortHandler?.onTrustlyCheckoutAbort()
      }

      TrustlyEventType.ERROR -> {
        webViewHandler.errorHandler?.onTrustlyCheckoutError()
      }

      TrustlyEventType.REDIRECT -> {
        handleRedirect(url)
      }

      else -> {
        val errorMessage = "Unsupported event type: $typeLabel"
        logcat(LogPriority.ERROR) { errorMessage }
        throw UnsupportedOperationException(errorMessage)
      }
    }
  }

  private fun handleRedirect(urlString: String?) {
    if (urlString == null) return
    try {
      val intent = Intent(Intent.ACTION_VIEW).apply {
        data = urlString.toUri()
      }
      val handler = redirectHandler(activity.packageManager, intent)
      checkoutLog.redirect(urlString, handler = handler.packageName, handlerCandidates = handler.candidates)
      activity.startActivityForResult(intent, TRUSTLY_REDIRECT_REQUEST_CODE)
    } catch (e: ActivityNotFoundException) {
      logcat {
        "TrustlyAndroidSDK: handleRedirect: Could not redirect to host ${urlString.toUri().host} | ${e.message}" +
          " | orderId=${checkoutLog.orderId}"
      }
      checkoutLog.redirectFailed(urlString)
    }
  }

  companion object {
    const val NAME: String = "TrustlyAndroid"
  }
}
