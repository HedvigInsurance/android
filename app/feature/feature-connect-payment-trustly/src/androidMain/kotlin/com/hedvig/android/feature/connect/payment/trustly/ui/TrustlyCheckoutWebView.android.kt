package com.hedvig.android.feature.connect.payment.trustly.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.webkit.WebView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.hedvig.android.composewebview.LoadingState
import com.hedvig.android.composewebview.WebView
import com.hedvig.android.composewebview.rememberSaveableWebViewState
import com.hedvig.android.composewebview.rememberWebViewNavigator
import com.hedvig.android.design.system.hedvig.HedvigTheme
import com.hedvig.android.feature.connect.payment.trustly.sdk.TrustlyWebChromeClient
import com.hedvig.android.feature.connect.payment.trustly.sdk.TrustlyWebView
import com.hedvig.android.feature.connect.payment.trustly.sdk.TrustlyWebViewClient
import com.hedvig.android.feature.connect.payment.trustly.sdk.logTrustlyDevice
import com.hedvig.android.feature.connect.payment.trustly.sdk.probeTrustlyStep
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

@Composable
internal actual fun TrustlyCheckoutWebView(
  url: String,
  checkoutLog: TrustlyCheckoutLog,
  connectingCardSucceeded: () -> Unit,
  connectingCardFailed: () -> Unit,
  connectingCardCancelled: () -> Unit,
  modifier: Modifier,
) {
  val webViewState = rememberSaveableWebViewState()
  val webViewNavigator = rememberWebViewNavigator()
  val activity = LocalContext.current.findActivityOrNull()
  // The Activity's lifecycle, since the navigation entry's own one also stops when the entry is popped.
  val lifecycleOwner = activity as? LifecycleOwner ?: LocalLifecycleOwner.current
  var webView: WebView? by remember { mutableStateOf(null) }
  var returnsFromRedirect by remember { mutableIntStateOf(0) }

  DisposableEffect(checkoutLog, lifecycleOwner) {
    val attach = TrustlyCheckoutDiagnostics.attach(checkoutLog)
    checkoutLog.opened(attach)
    if (attach == 1 && activity != null) logTrustlyDevice(activity, checkoutLog)
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_STOP -> {
          checkoutLog.background()
        }

        Lifecycle.Event.ON_START -> {
          if (checkoutLog.foreground()) returnsFromRedirect++
          webView?.let { probeTrustlyStep(it, checkoutLog) }
        }

        else -> {}
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      checkoutLog.left(
        activityFinishing = activity?.isFinishing == true,
        changingConfigurations = activity?.isChangingConfigurations == true,
      )
    }
  }

  LaunchedEffect(webView, lifecycleOwner) {
    val currentWebView = webView ?: return@LaunchedEffect
    while (true) {
      if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
        probeTrustlyStep(currentWebView, checkoutLog)
      }
      delay(TRUSTLY_STEP_POLL_INTERVAL)
    }
  }

  LaunchedEffect(returnsFromRedirect) {
    if (returnsFromRedirect == 0) return@LaunchedEffect
    var waited = Duration.ZERO
    for (checkpoint in TRUSTLY_AFTER_RETURN_CHECKPOINTS) {
      delay(checkpoint - waited)
      waited = checkpoint
      checkoutLog.afterReturn()
    }
  }

  LaunchedEffect(url) {
    loadTrustlyCheckoutUrl(
      url = url,
      loadUrl = { webViewNavigator.loadUrl(it) },
      onRefused = {
        checkoutLog.ended(TrustlyLeaveReason.UrlRefused)
        connectingCardFailed()
      },
    )
  }

  Box(modifier) {
    WebView(
      factory = { context ->
        TrustlyWebView(
          activity = context as Activity,
          successHandler = {
            logcat { "Trustly Webview: successHandler | orderId=${checkoutLog.orderId}" }
            checkoutLog.ended(TrustlyLeaveReason.Success)
            connectingCardSucceeded()
          },
          errorHandler = {
            logcat { "Trustly Webview: errorHandler | orderId=${checkoutLog.orderId}" }
            checkoutLog.ended(TrustlyLeaveReason.Error)
            connectingCardFailed()
          },
          abortHandler = {
            logcat { "Trustly Webview: abortHandler | orderId=${checkoutLog.orderId}" }
            checkoutLog.ended(TrustlyLeaveReason.Abort)
            connectingCardCancelled()
          },
          checkoutLog = checkoutLog,
        )
      },
      state = webViewState,
      navigator = webViewNavigator,
      onCreated = { webView = it },
      onDispose = { checkoutLog.webViewReleased() },
      client = remember(checkoutLog) { TrustlyWebViewClient(checkoutLog) },
      chromeClient = remember(checkoutLog) { TrustlyWebChromeClient(checkoutLog) },
      modifier = Modifier.matchParentSize(),
    )
    val loadingState = webViewState.loadingState
    if (loadingState is LoadingState.Loading) {
      val brushColor = HedvigTheme.colorScheme.fillPrimary
      Canvas(
        Modifier
          .fillMaxWidth()
          .height(4.dp),
      ) {
        drawRect(brushColor, size = Size(size.width * loadingState.progress, size.height))
      }
    }
  }
}

internal fun loadTrustlyCheckoutUrl(url: String, loadUrl: (String) -> Unit, onRefused: () -> Unit) {
  // The page gets the `TrustlyAndroid` JavaScript interface, so only an https checkout may be loaded into it.
  if (!url.trim().startsWith("https://", ignoreCase = true)) {
    logcat(LogPriority.ERROR) { "Trustly Webview: refusing to load a non-https checkout url" }
    onRefused()
    return
  }
  loadUrl(url)
}

private val TRUSTLY_STEP_POLL_INTERVAL = 1500.milliseconds
private val TRUSTLY_AFTER_RETURN_CHECKPOINTS = listOf(5.seconds, 15.seconds, 30.seconds)

private fun Context.findActivityOrNull(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivityOrNull()
  else -> null
}
