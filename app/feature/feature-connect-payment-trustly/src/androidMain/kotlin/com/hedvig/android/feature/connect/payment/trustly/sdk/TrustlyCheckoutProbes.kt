package com.hedvig.android.feature.connect.payment.trustly.sdk

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.PowerManager
import android.webkit.WebView
import androidx.core.content.getSystemService
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyCheckoutLog
import com.hedvig.android.feature.connect.payment.trustly.ui.TrustlyPageStep
import com.hedvig.android.feature.connect.payment.trustly.ui.trustlyPageStep
import org.json.JSONArray

/** Reads which step the checkout page shows, without changing the page, and hands it to [checkoutLog]. */
internal fun probeTrustlyStep(webView: WebView, checkoutLog: TrustlyCheckoutLog) {
  runCatching {
    webView.evaluateJavascript(TRUSTLY_STEP_SCRIPT) { result -> checkoutLog.step(parseTrustlyPageStep(result)) }
  }
}

/** Parses what [TRUSTLY_STEP_SCRIPT] returned, sanitising every text in it. */
internal fun parseTrustlyPageStep(result: String?): TrustlyPageStep? {
  if (result.isNullOrBlank() || result == "null") return null
  return runCatching {
    val values = JSONArray(result)
    trustlyPageStep(
      heading = values.optString(0).ifEmpty { null },
      route = values.optString(1).ifEmpty { null },
      title = values.optString(2).ifEmpty { null },
      inputs = values.optInt(3, -1).takeIf { it >= 0 },
      buttons = values.optInt(4, -1).takeIf { it >= 0 },
      frames = values.optInt(5, -1).takeIf { it >= 0 },
    )
  }.getOrNull()
}

/**
 * Returns `[heading, route, title, inputs, buttons, frames]`: the first visible h1 or h2, the page's path and hash, the
 * document title, and how many visible form fields and buttons and how many iframes it has. Reads only.
 */
private const val TRUSTLY_STEP_SCRIPT = """
(function() {
  try {
    var visible = function(e) { var r = e.getBoundingClientRect(); return r.width > 0 && r.height > 0; };
    var heading = '';
    var headings = document.querySelectorAll('h1, h2');
    for (var i = 0; i < headings.length && i < 50; i++) {
      if (visible(headings[i])) {
        heading = (headings[i].innerText || headings[i].textContent || '').trim();
        if (heading) break;
      }
    }
    var count = function(selector) {
      var n = 0, all = document.querySelectorAll(selector);
      for (var i = 0; i < all.length && i < 200; i++) { if (visible(all[i])) n++; }
      return n;
    };
    return [
      heading,
      location.pathname + location.hash,
      document.title || '',
      count('input:not([type=hidden]), select, textarea'),
      count('button, [role=button]'),
      document.querySelectorAll('iframe').length
    ];
  } catch (e) {
    return null;
  }
})()
"""

/** Logs, once per checkout, what about the device can explain a checkout that stalls and Datadog does not attach. */
internal fun logTrustlyDevice(context: Context, checkoutLog: TrustlyCheckoutLog) {
  val webViewPackage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
    runCatching { WebView.getCurrentWebViewPackage() }.getOrNull()
  } else {
    null
  }
  val dataSaver = when (
    runCatching {
      context.getSystemService<ConnectivityManager>()?.restrictBackgroundStatus
    }.getOrNull()
  ) {
    ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED -> "on"
    ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED -> "on_app_allowed"
    ConnectivityManager.RESTRICT_BACKGROUND_STATUS_DISABLED -> "off"
    else -> null
  }
  checkoutLog.device(
    webViewPackage = webViewPackage?.packageName,
    webViewVersion = webViewPackage?.versionName,
    powerSave = runCatching { context.getSystemService<PowerManager>()?.isPowerSaveMode }.getOrNull(),
    dataSaver = dataSaver,
    bankIdInstalled = isPackageInstalled(context.packageManager, BANK_ID_PACKAGE),
  )
}

/** Which app will open [intent]: its package, `chooser` when the system will ask, and how many apps can. */
internal class RedirectHandler(val packageName: String?, val candidates: Int?)

@Suppress("DEPRECATION")
internal fun redirectHandler(packageManager: PackageManager, intent: Intent): RedirectHandler {
  val resolved = runCatching {
    packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
  }.getOrNull()
  val candidates = runCatching {
    packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY).size
  }.getOrNull()
  return RedirectHandler(
    packageName = if (resolved == ANDROID_RESOLVER_PACKAGE) "chooser" else resolved,
    candidates = candidates,
  )
}

@Suppress("DEPRECATION")
private fun isPackageInstalled(packageManager: PackageManager, packageName: String): Boolean? = try {
  packageManager.getPackageInfo(packageName, 0)
  true
} catch (_: PackageManager.NameNotFoundException) {
  false
} catch (_: Exception) {
  null
}

private const val BANK_ID_PACKAGE = "com.bankid.bus"
private const val ANDROID_RESOLVER_PACKAGE = "android"
