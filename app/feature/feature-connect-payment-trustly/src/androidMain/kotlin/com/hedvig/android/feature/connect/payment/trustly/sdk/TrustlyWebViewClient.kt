package com.hedvig.android.feature.connect.payment.trustly.sdk

import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Build
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import androidx.core.net.toUri
import com.hedvig.android.composewebview.AccompanistWebViewClient
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyCheckoutLog
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat

class TrustlyWebViewClient(
  private val checkoutLog: TrustlyCheckoutLog,
) : AccompanistWebViewClient() {
  override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
    super.onPageStarted(view, url, favicon)
    logcat { "Trustly Webview loading host:${url?.toUri()?.host} | orderId=${checkoutLog.orderId}" }
    checkoutLog.pageStarted(url, historyIndex = view.copyBackForwardList().currentIndex)
  }

  override fun onPageFinished(view: WebView, url: String?) {
    super.onPageFinished(view, url)
    logcat { "Trustly Webview finished loading host:${url?.toUri()?.host} | orderId=${checkoutLog.orderId}" }
    checkoutLog.pageFinished(url)
    probeTrustlyStep(view, checkoutLog)
  }

  override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
    super.doUpdateVisitedHistory(view, url, isReload)
    if (isReload) checkoutLog.pageReloaded(url)
  }

  override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
    val overridden = super.shouldOverrideUrlLoading(view, request)
    checkoutLog.navigation(
      url = request.url?.toString(),
      isMainFrame = request.isForMainFrame,
      hasGesture = request.hasGesture(),
      isRedirect = request.isRedirect,
      overridden = overridden,
    )
    return overridden
  }

  override fun onLoadResource(view: WebView, url: String?) {
    super.onLoadResource(view, url)
    checkoutLog.requestLoaded()
  }

  override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail?): Boolean {
    checkoutLog.renderProcessGone(
      didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail?.didCrash() else null,
    )
    return super.onRenderProcessGone(view, detail)
  }

  override fun onReceivedError(view: WebView, request: WebResourceRequest?, error: WebResourceError?) {
    super.onReceivedError(view, request, error)
    logcat(LogPriority.WARN) {
      buildString {
        append("Webview got error:(")
        append("(${error?.errorCode}: ${error?.description})")
        append(" for request:")
        append("(${request?.url?.host} | ${request?.method}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
          append(" | ")
          append(request?.isRedirect)
        }
        append(")")
        append(" | orderId=${checkoutLog.orderId}")
      }
    }
    if (request?.isForMainFrame == true) {
      checkoutLog.mainFrameError(request.url?.toString(), error?.errorCode, error?.description?.toString())
    } else {
      checkoutLog.resourceError(request?.url?.toString(), error?.errorCode, error?.description?.toString())
    }
  }

  override fun onReceivedHttpError(view: WebView, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
    super.onReceivedHttpError(view, request, errorResponse)
    checkoutLog.httpError(request?.url?.toString(), errorResponse?.statusCode, request?.isForMainFrame)
  }

  override fun onReceivedSslError(view: WebView, handler: SslErrorHandler?, error: SslError?) {
    checkoutLog.sslError(error?.url, error?.primaryError)
    super.onReceivedSslError(view, handler, error)
  }
}
