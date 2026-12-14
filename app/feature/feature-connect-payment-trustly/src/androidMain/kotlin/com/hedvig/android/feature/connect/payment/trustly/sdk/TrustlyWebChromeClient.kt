package com.hedvig.android.feature.connect.payment.trustly.sdk

import android.os.Message
import android.webkit.ConsoleMessage
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebView.WebViewTransport
import android.webkit.WebViewClient
import androidx.browser.customtabs.CustomTabsIntent
import com.hedvig.android.composewebview.AccompanistWebChromeClient
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyCheckoutLog
import java.lang.ref.WeakReference

class TrustlyWebChromeClient(
  private val checkoutLog: TrustlyCheckoutLog,
) : AccompanistWebChromeClient() {
  override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean {
    val context = view?.context ?: return false
    val tabView = WeakReference(WebView(context))
    val webview = tabView.get() ?: return false
    webview.webViewClient = Client(checkoutLog)
    val transport = resultMsg!!.obj as WebViewTransport
    transport.webView = webview
    resultMsg.sendToTarget()
    return true
  }

  override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
    checkoutLog.console(
      level = consoleMessage?.messageLevel()?.name,
      message = consoleMessage?.message(),
      sourceUrl = consoleMessage?.sourceId(),
      lineNumber = consoleMessage?.lineNumber(),
    )
    return super.onConsoleMessage(consoleMessage)
  }

  override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
    checkoutLog.jsDialog("alert", message)
    return super.onJsAlert(view, url, message, result)
  }

  override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
    checkoutLog.jsDialog("confirm", message)
    return super.onJsConfirm(view, url, message, result)
  }

  override fun onJsPrompt(
    view: WebView?,
    url: String?,
    message: String?,
    defaultValue: String?,
    result: JsPromptResult?,
  ): Boolean {
    checkoutLog.jsDialog("prompt", message)
    return super.onJsPrompt(view, url, message, defaultValue, result)
  }

  override fun onJsBeforeUnload(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
    checkoutLog.jsDialog("before_unload", message)
    return super.onJsBeforeUnload(view, url, message, result)
  }

  private class Client(
    private val checkoutLog: TrustlyCheckoutLog,
  ) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
      checkoutLog.popup(request.url?.toString())
      val customTab = CustomTabsIntent.Builder().build()
      customTab.launchUrl(view.context, request.url)
      return true
    }
  }
}
