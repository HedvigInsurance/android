package com.hedvig.android.feature.connect.payment.trustly.ui

import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Logs one Trustly checkout attempt, from the moment its url is shown until it ends or is left, so that the production
 * logs show where members drop. Every line starts with [TRUSTLY_CHECKOUT_LOG_PREFIX] and carries the Trustly order
 * id, which joins it to the backend's order.
 *
 * Called from the main thread and from the WebView's JavaScript bridge thread.
 */
@OptIn(ExperimentalAtomicApi::class)
class TrustlyCheckoutLog internal constructor(
  internal val orderId: String?,
  private val timeSource: TimeSource = TimeSource.Monotonic,
) {
  private val openedAt: TimeMark = timeSource.markNow()
  private val redirects = AtomicInt(0)
  private val ended = AtomicBoolean(false)

  @Volatile
  private var lastStep: String = "opened"

  @Volatile
  private var toolbarBackPressed: Boolean = false

  @Volatile
  private var outstandingRedirectAt: TimeMark? = null

  @Volatile
  private var backgroundAt: TimeMark? = null

  internal fun redirect(url: String?) {
    val number = redirects.incrementAndFetch()
    outstandingRedirectAt = timeSource.markNow()
    val fields = loggableUrl(url)
    log(
      "redirect",
      "n" to number,
      "scheme" to fields?.scheme,
      "host" to fields?.host,
      "params" to fields?.queryNames,
      "redirect" to fields?.redirect,
    )
  }

  internal fun redirectFailed(url: String?) {
    log("redirect_failed", "n" to redirects.load(), "host" to loggableUrl(url)?.host, priority = LogPriority.WARN)
  }

  internal fun popup(url: String?) {
    val fields = loggableUrl(url)
    log("popup", "scheme" to fields?.scheme, "host" to fields?.host)
  }

  internal fun pageStarted(url: String?, historyIndex: Int?) {
    val fields = loggableUrl(url)
    log("page_started", "host" to fields?.host, "path" to fields?.path, "historyIndex" to historyIndex)
  }

  internal fun pageFinished(url: String?) {
    val fields = loggableUrl(url)
    log("page_finished", "host" to fields?.host, "path" to fields?.path)
  }

  internal fun pageReloaded(url: String?) {
    val fields = loggableUrl(url)
    log("page_reload", "host" to fields?.host, "path" to fields?.path)
  }

  internal fun mainFrameError(url: String?, errorCode: Int?) {
    val fields = loggableUrl(url)
    log(
      "page_error",
      "code" to errorCode,
      "host" to fields?.host,
      "path" to fields?.path,
      priority = LogPriority.WARN,
    )
  }

  internal fun renderProcessGone(didCrash: Boolean?) {
    log("render_process_gone", "didCrash" to didCrash, priority = LogPriority.ERROR)
  }

  internal fun background() {
    backgroundAt = timeSource.markNow()
    log("background", "redirects" to redirects.load())
  }

  internal fun foreground() {
    val wentToBackgroundAt = backgroundAt ?: return
    backgroundAt = null
    val redirectAt = outstandingRedirectAt
    outstandingRedirectAt = null
    log(
      "foreground",
      "secondsInBackground" to wentToBackgroundAt.elapsedNow().inWholeSeconds,
      "secondsSinceRedirect" to redirectAt?.elapsedNow()?.inWholeSeconds,
      "redirects" to redirects.load(),
    )
  }

  internal fun toolbarBack() {
    toolbarBackPressed = true
  }

  /** The checkout ended through Trustly, or the app refused its url. */
  internal fun ended(reason: TrustlyLeaveReason) {
    end(reason)
  }

  /** The checkout left the screen. Logs nothing when [ended] already did. */
  internal fun left(activityFinishing: Boolean) {
    end(trustlyLeaveReason(toolbarBackPressed = toolbarBackPressed, activityFinishing = activityFinishing))
  }

  private fun end(reason: TrustlyLeaveReason) {
    if (!ended.compareAndSet(expectedValue = false, newValue = true)) return
    log(
      "end",
      "reason" to reason.logName,
      "redirects" to redirects.load(),
      "lastStep" to lastStep,
      "secondsOpen" to openedAt.elapsedNow().inWholeSeconds,
    )
  }

  private fun log(event: String, vararg fields: Pair<String, Any?>, priority: LogPriority = LogPriority.INFO) {
    lastStep = event
    logcat(priority) { trustlyCheckoutLogLine(event, "orderId" to orderId, *fields) }
  }
}

internal const val TRUSTLY_CHECKOUT_LOG_PREFIX = "TrustlyCheckout:"

internal fun trustlyCheckoutLogLine(event: String, vararg fields: Pair<String, Any?>): String = buildString {
  append(TRUSTLY_CHECKOUT_LOG_PREFIX)
  append(' ')
  append(event)
  for ((key, value) in fields) {
    append(' ')
    append(key)
    append('=')
    append(
      when (value) {
        null -> "none"
        is List<*> -> value.joinToString(",").ifEmpty { "none" }
        else -> value.toString()
      },
    )
  }
}

internal enum class TrustlyLeaveReason(val logName: String) {
  Success("success"),
  Abort("abort"),
  Error("error"),
  UrlRefused("url_refused"),
  ToolbarBack("toolbar_back"),
  ActivityFinishing("activity_finishing"),

  /** System Back, or any other navigation that took the screen away. Back cannot be observed without consuming it. */
  LeftScreen("left"),
}

internal fun trustlyLeaveReason(toolbarBackPressed: Boolean, activityFinishing: Boolean): TrustlyLeaveReason = when {
  toolbarBackPressed -> TrustlyLeaveReason.ToolbarBack
  activityFinishing -> TrustlyLeaveReason.ActivityFinishing
  else -> TrustlyLeaveReason.LeftScreen
}

/**
 * The parts of a url that are safe to log: no query values, no user info, and path segments that look like ids
 * masked. [redirect] describes the `redirect` query parameter: `absent`, `null` (the literal), `empty`, the scheme
 * and host of the url it holds, or `present` when that url cannot be read.
 */
internal class LoggableUrl(
  val scheme: String?,
  val host: String?,
  val path: String?,
  val queryNames: List<String>,
  val redirect: String,
)

internal fun loggableUrl(url: String?): LoggableUrl? {
  if (url.isNullOrBlank()) return null
  val withoutFragment = url.trim().substringBefore('#')
  val query = withoutFragment.substringAfter('?', missingDelimiterValue = "")
  val beforeQuery = withoutFragment.substringBefore('?')
  val scheme = beforeQuery.substringBefore(':', missingDelimiterValue = "")
    .takeIf { it.isNotEmpty() && it.first().isLetter() && it.all { char -> char.isLetterOrDigit() || char in "+.-" } }
  val afterScheme = if (scheme != null) beforeQuery.substring(scheme.length + 1) else beforeQuery
  val host: String?
  val rawPath: String
  if (afterScheme.startsWith("//")) {
    val authorityAndPath = afterScheme.removePrefix("//")
    host = authorityAndPath.substringBefore('/').substringAfterLast('@').substringBefore(':').lowercase()
    rawPath = if ('/' in authorityAndPath) "/" + authorityAndPath.substringAfter('/') else ""
  } else {
    host = null
    rawPath = afterScheme
  }
  val parameters = if (query.isEmpty()) emptyList() else query.split('&').filter { it.isNotEmpty() }
  val queryNames = parameters
    .map { it.substringBefore('=') }
    .map { name -> if (SAFE_NAME.matches(name)) name else "?" }
    .distinct()
    .take(MAX_LOGGED_QUERY_NAMES)
  val redirectParameter = parameters.firstOrNull { it.substringBefore('=') == "redirect" }
  val redirect = when {
    redirectParameter == null -> {
      "absent"
    }

    else -> {
      val value = redirectParameter.substringAfter('=', missingDelimiterValue = "")
      when {
        value.isEmpty() -> {
          "empty"
        }

        value == "null" -> {
          "null"
        }

        else -> {
          val target = loggableUrl(percentDecoded(value))
          if (target?.scheme != null && !target.host.isNullOrEmpty()) "${target.scheme}://${target.host}" else "present"
        }
      }
    }
  }
  return LoggableUrl(
    scheme = scheme?.lowercase(),
    host = host?.ifEmpty { null },
    path = maskedPath(rawPath),
    queryNames = queryNames,
    redirect = redirect,
  )
}

/** The Trustly order id from the checkout [url]'s `orderId` query parameter, when it is a plain reference. */
internal fun trustlyOrderIdOrNull(url: String?): String? {
  if (url == null) return null
  val query = url.substringBefore('#').substringAfter('?', missingDelimiterValue = "")
  return query.split('&')
    .firstOrNull { it.substringBefore('=').equals("orderid", ignoreCase = true) }
    ?.substringAfter('=', missingDelimiterValue = "")
    ?.takeIf { SAFE_ORDER_ID.matches(it) }
}

private fun maskedPath(path: String): String? {
  if (path.isEmpty()) return null
  return path.split('/').joinToString("/") { segment ->
    if (segment.length >= MIN_MASKED_SEGMENT_LENGTH && segment.any { it.isDigit() }) "{id}" else segment
  }
}

private fun percentDecoded(value: String): String {
  val bytes = mutableListOf<Byte>()
  var index = 0
  while (index < value.length) {
    val char = value[index]
    if (char == '%' && index + 2 < value.length) {
      val byte = value.substring(index + 1, index + 3).toIntOrNull(16)
      if (byte != null) {
        bytes += byte.toByte()
        index += 3
        continue
      }
    }
    bytes += char.toString().encodeToByteArray().toList()
    index++
  }
  return bytes.toByteArray().decodeToString()
}

private val SAFE_NAME = Regex("[A-Za-z0-9_.\\-\\[\\]]{1,40}")
private val SAFE_ORDER_ID = Regex("[A-Za-z0-9\\-]{1,64}")
private const val MAX_LOGGED_QUERY_NAMES = 20
private const val MIN_MASKED_SEGMENT_LENGTH = 8
