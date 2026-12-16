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
      subheading = values.optString(6).ifEmpty { null },
      dialog = values.optString(7).ifEmpty { null },
      buttonLabels = values.optJSONArray(8)?.let { labels ->
        List(labels.length()) { index -> if (labels.isNull(index)) null else labels.optString(index) }
      },
    )
  }.getOrNull()
}

/**
 * Returns `[heading, route, title, inputs, buttons, frames, subheading, dialog, buttonLabels]`, or null on a blank
 * page: the first visible h1 and the first visible h2 or h3 outside a dialog, the page's path and hash, the document
 * title, how many visible form fields and buttons and how many iframes it has, the heading of a visible dialog or sheet
 * (`present` when it has no readable heading), and the labels of the first 12 visible buttons in page order (each
 * button's own visible text on one line, else its aria-label, else empty, cut to 60 characters). Reads only.
 */
private const val TRUSTLY_STEP_SCRIPT = """
(function() {
  try {
    if (location.protocol === 'about:') return null;
    var visible = function(e) {
      var r = e.getBoundingClientRect();
      if (r.width <= 0 || r.height <= 0) return false;
      var s = getComputedStyle(e);
      return s.visibility !== 'hidden' && s.display !== 'none' && s.opacity !== '0';
    };
    var text = function(e) { return ((e && (e.innerText || e.textContent)) || '').trim(); };
    var dialog = null;
    try {
      var candidates = document.querySelectorAll(
        'dialog[open], [role=dialog], [role=alertdialog], [aria-modal=true], ' +
        '[class*=modal i], [class*=sheet i], [class*=dialog i], [class*=drawer i], [class*=popup i]'
      );
      for (var i = 0; i < candidates.length && i < 100; i++) {
        if (visible(candidates[i]) && text(candidates[i])) { dialog = candidates[i]; break; }
      }
    } catch (e) {}
    var first = function(selector, root, skip) {
      var all = (root || document).querySelectorAll(selector);
      for (var i = 0; i < all.length && i < 100; i++) {
        if (skip && skip.contains(all[i])) continue;
        if (visible(all[i]) && text(all[i])) return text(all[i]);
      }
      return '';
    };
    var dialogHeading = '';
    if (dialog) {
      dialogHeading = first('h1, h2, h3, h4, h5, h6, [role=heading]', dialog, null) ||
        (dialog.getAttribute('aria-label') || '').trim();
      var labelledBy = dialog.getAttribute('aria-labelledby');
      if (!dialogHeading && labelledBy) dialogHeading = text(document.getElementById(labelledBy));
      if (!dialogHeading) dialogHeading = text(dialog).split('\n')[0].trim() || 'present';
    }
    var count = function(selector) {
      var n = 0, all = document.querySelectorAll(selector);
      for (var i = 0; i < all.length && i < 200; i++) { if (visible(all[i])) n++; }
      return n;
    };
    var oneLine = function(value) { return (value || '').replace(/\s+/g, ' ').trim(); };
    var buttonLabels = [];
    var buttons = document.querySelectorAll('button, [role=button]');
    for (var b = 0; b < buttons.length && b < 200 && buttonLabels.length < 12; b++) {
      if (!visible(buttons[b])) continue;
      var label = oneLine(buttons[b].innerText) || oneLine(buttons[b].getAttribute('aria-label'));
      buttonLabels.push(label.slice(0, 60));
    }
    return [
      first('h1, [role=heading][aria-level="1"]', document, dialog),
      location.pathname + location.hash,
      document.title || '',
      count('input:not([type=hidden]), select, textarea'),
      count('button, [role=button]'),
      document.querySelectorAll('iframe').length,
      first('h2, h3, [role=heading][aria-level="2"], [role=heading][aria-level="3"]', document, dialog),
      dialogHeading,
      buttonLabels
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
