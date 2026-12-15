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
 *
 * [backstackKeys] reads the app's back stack when the screen is left, to tell a pop from the stack being replaced.
 */
@OptIn(ExperimentalAtomicApi::class)
class TrustlyCheckoutLog internal constructor(
  internal val orderId: String?,
  private val backstackKeys: () -> List<Any> = { emptyList() },
  private val isCheckoutKey: (Any) -> Boolean = { false },
  private val timeSource: TimeSource = TimeSource.Monotonic,
) {
  private val openedAt: TimeMark = timeSource.markNow()
  private val redirects = AtomicInt(0)
  private val ended = AtomicBoolean(false)
  private val pageLoads = AtomicInt(0)
  private val requests = AtomicInt(0)
  private val resourceErrors = AtomicInt(0)
  private val httpErrors = AtomicInt(0)
  private val consoleLines = AtomicInt(0)
  private val steps = AtomicInt(0)

  /** Closed for good by the first step with a heading that is not before the bank login. */
  private val buttonLabelsClosed = AtomicBoolean(false)

  @Volatile
  private var lastEvent: String = "opened"

  @Volatile
  private var toolbarBackPressed: Boolean = false

  @Volatile
  private var outstandingRedirectAt: TimeMark? = null

  /** Kept after the member comes back, since the redirect's activity result can arrive after the foreground. */
  @Volatile
  private var lastRedirectAt: TimeMark? = null

  @Volatile
  private var backgroundAt: TimeMark? = null

  @Volatile
  private var page: TrustlyPageStep? = null

  @Volatile
  private var stackBelowCheckout: List<Any>? = null

  @Volatile
  private var lastReturn: Return? = null

  /** Counters when the member came back from a redirect, so the checkpoints after it can say what changed since. */
  private class Return(
    val at: TimeMark,
    val pageLoads: Int,
    val requests: Int,
    val consoleLines: Int,
    val steps: Int,
  )

  /** The checkout was put on screen. [attach] counts how often this order has been, so above 1 it came back. */
  internal fun opened(attach: Int) {
    val stack = backstackKeys()
    val checkoutIndex = stack.indexOfLast(isCheckoutKey)
    stackBelowCheckout = if (checkoutIndex >= 0) stack.take(checkoutIndex) else null
    log("opened", "attach" to attach, "reattached" to (attach > 1), "stackDepth" to stack.size)
    publishProcessState()
  }

  internal fun device(
    webViewPackage: String?,
    webViewVersion: String?,
    powerSave: Boolean?,
    dataSaver: String?,
    bankIdInstalled: Boolean?,
  ) {
    log(
      "device",
      "webViewPackage" to webViewPackage,
      "webViewVersion" to webViewVersion,
      "powerSave" to powerSave,
      "dataSaver" to dataSaver,
      "bankIdInstalled" to bankIdInstalled,
      updatesLastEvent = false,
    )
  }

  /** [handler] is the package that will open [url], `chooser` when the system asks, or none when it cannot tell. */
  internal fun redirect(url: String?, handler: String? = null, handlerCandidates: Int? = null) {
    val number = redirects.incrementAndFetch()
    val now = timeSource.markNow()
    outstandingRedirectAt = now
    lastRedirectAt = now
    val fields = loggableUrl(url)
    log(
      "redirect",
      "n" to number,
      "scheme" to fields?.scheme,
      "host" to fields?.host,
      "params" to fields?.queryNames,
      "redirect" to fields?.redirect,
      *(
        if (handler != null || handlerCandidates != null) {
          arrayOf("handler" to handler, "handlerCandidates" to handlerCandidates)
        } else {
          emptyArray()
        }
      ),
      *pageFields(),
    )
    publishProcessState()
  }

  internal fun redirectFailed(url: String?) {
    log("redirect_failed", "n" to redirects.load(), "host" to loggableUrl(url)?.host, priority = LogPriority.WARN)
  }

  /** The result the app that handled the redirect returned, when it returned one. */
  internal fun activityResult(resultCode: Int, hasData: Boolean) {
    log(
      "activity_result",
      "resultCode" to resultCode,
      "hasData" to hasData,
      "redirects" to redirects.load(),
      "sinceRedirectMs" to lastRedirectAt?.elapsedNow()?.inWholeMilliseconds,
    )
  }

  /** The checkout's WebView left the composition. It keeps running its page until it is destroyed. */
  internal fun webViewReleased() {
    log("webview_released", updatesLastEvent = false)
  }

  internal fun webViewDestroyed() {
    log("webview_destroyed", updatesLastEvent = false)
  }

  internal fun popup(url: String?) {
    val fields = loggableUrl(url)
    log("popup", "scheme" to fields?.scheme, "host" to fields?.host)
  }

  /** A navigation the page attempted, and whether the app took it over ([overridden]) instead of the WebView. */
  internal fun navigation(
    url: String?,
    isMainFrame: Boolean?,
    hasGesture: Boolean?,
    isRedirect: Boolean?,
    overridden: Boolean,
  ) {
    val fields = loggableUrl(url)
    log(
      "navigation",
      "scheme" to fields?.scheme,
      "host" to fields?.host,
      "path" to fields?.path,
      "isMainFrame" to isMainFrame,
      "hasGesture" to hasGesture,
      "isRedirect" to isRedirect,
      "overridden" to overridden,
    )
  }

  internal fun pageStarted(url: String?, historyIndex: Int?) {
    val fields = loggableUrl(url)
    log("page_started", "host" to fields?.host, "path" to fields?.path, "historyIndex" to historyIndex)
  }

  internal fun pageFinished(url: String?) {
    val fields = loggableUrl(url)
    log(
      "page_finished",
      "n" to pageLoads.incrementAndFetch(),
      "host" to fields?.host,
      "path" to fields?.path,
      "msSinceOpen" to openedAt.elapsedNow().inWholeMilliseconds,
    )
  }

  internal fun pageReloaded(url: String?) {
    val fields = loggableUrl(url)
    log("page_reload", "host" to fields?.host, "path" to fields?.path)
  }

  internal fun mainFrameError(url: String?, errorCode: Int?, description: String? = null) {
    resourceErrors.incrementAndFetch()
    val fields = loggableUrl(url)
    log(
      "page_error",
      "code" to errorCode,
      "description" to sanitisedQuoted(description, MAX_DESCRIPTION_LENGTH),
      "host" to fields?.host,
      "path" to fields?.path,
      priority = LogPriority.WARN,
    )
  }

  /** A request for a part of the page (a script, an image, an api call) failed without a response. */
  internal fun resourceError(url: String?, errorCode: Int?, description: String?) {
    resourceErrors.incrementAndFetch()
    val fields = loggableUrl(url)
    log(
      "resource_error",
      "code" to errorCode,
      "description" to sanitisedQuoted(description, MAX_DESCRIPTION_LENGTH),
      "host" to fields?.host,
      "path" to fields?.path,
      "isMainFrame" to false,
      priority = LogPriority.WARN,
    )
  }

  internal fun httpError(url: String?, statusCode: Int?, isMainFrame: Boolean?) {
    httpErrors.incrementAndFetch()
    val fields = loggableUrl(url)
    log(
      "http_error",
      "status" to statusCode,
      "host" to fields?.host,
      "path" to fields?.path,
      "isMainFrame" to isMainFrame,
      priority = LogPriority.WARN,
    )
  }

  internal fun sslError(url: String?, primaryError: Int?) {
    log("ssl_error", "primaryError" to primaryError, "host" to loggableUrl(url)?.host, priority = LogPriority.WARN)
  }

  /** Counts the page's requests, without logging each one. */
  internal fun requestLoaded() {
    requests.incrementAndFetch()
  }

  internal fun console(level: String?, message: String?, sourceUrl: String?, lineNumber: Int?) {
    val count = consoleLines.incrementAndFetch()
    if (count > MAX_CONSOLE_LINES) {
      if (count == MAX_CONSOLE_LINES + 1) log("console_capped", "after" to MAX_CONSOLE_LINES, updatesLastEvent = false)
      return
    }
    val source = loggableUrl(sourceUrl)
    log(
      "console",
      "level" to level?.lowercase(),
      "message" to sanitisedQuoted(message, MAX_CONSOLE_MESSAGE_LENGTH),
      "source" to source?.host?.let { host -> host + (source.path ?: "") },
      "line" to lineNumber,
      updatesLastEvent = false,
    )
  }

  /** The page opened an alert, confirm, prompt or leave-page dialog. */
  internal fun jsDialog(type: String, message: String?) {
    log("js_dialog", "type" to type, "message" to sanitisedQuoted(message, MAX_CONSOLE_MESSAGE_LENGTH))
  }

  /**
   * What the page shows right now, read from it every second or two. Logs only when it changed, so each line is one
   * step of the checkout.
   *
   * The button labels are kept only on the screens before the bank login ([isBeforeBankLogin]), and only until the
   * first redirect to BankID or the first screen after the login, whichever comes first: until the member has logged
   * in, the page knows nothing about them. Otherwise they are dropped here, before the step is compared, stored or
   * logged. A step without a heading has its labels dropped too, but does not close the gate.
   */
  internal fun step(probed: TrustlyPageStep?) {
    if (probed == null) return
    val heading = probed.heading
    if (heading != null && !isBeforeBankLogin(heading)) buttonLabelsClosed.store(true)
    val labelsAllowed = heading != null && redirects.load() == 0 && !buttonLabelsClosed.load()
    val current = if (labelsAllowed) probed else probed.withButtonLabelsWithheld()
    val previous = page
    page = current
    if (previous != null && previous.sameStepAs(current)) return
    log(
      "step",
      "n" to steps.incrementAndFetch(),
      "heading" to current.heading.quoted(),
      "subheading" to current.subheading.quoted(),
      "dialog" to current.dialog.quoted(),
      "route" to current.route,
      "title" to current.title.quoted(),
      "inputs" to current.inputs,
      "buttons" to current.buttons,
      "frames" to current.frames,
      "secondsOpen" to openedAt.elapsedNow().inWholeSeconds,
      "buttonLabels" to when {
        current.buttonLabelsWithheld -> "withheld"
        current.buttonLabels.isNullOrEmpty() -> null
        else -> current.buttonLabels.joinToString("|").quoted()
      },
    )
    publishProcessState()
  }

  internal fun renderProcessGone(didCrash: Boolean?) {
    log("render_process_gone", "didCrash" to didCrash, priority = LogPriority.ERROR)
  }

  internal fun renderProcessUnresponsive() {
    log("render_process_unresponsive", *pageFields(), priority = LogPriority.WARN)
  }

  internal fun renderProcessResponsive() {
    log("render_process_responsive", *pageFields())
  }

  internal fun background() {
    backgroundAt = timeSource.markNow()
    log("background", "redirects" to redirects.load(), *pageFields())
    publishProcessState()
  }

  /** Returns whether the member came back with a redirect outstanding, which starts the [afterReturn] checkpoints. */
  internal fun foreground(): Boolean {
    val wentToBackgroundAt = backgroundAt ?: return false
    backgroundAt = null
    val redirectAt = outstandingRedirectAt
    outstandingRedirectAt = null
    if (redirectAt != null) {
      lastReturn = Return(
        at = timeSource.markNow(),
        pageLoads = pageLoads.load(),
        requests = requests.load(),
        consoleLines = consoleLines.load(),
        steps = steps.load(),
      )
    }
    log(
      "foreground",
      "secondsInBackground" to wentToBackgroundAt.elapsedNow().inWholeSeconds,
      "secondsSinceRedirect" to redirectAt?.elapsedNow()?.inWholeSeconds,
      "redirects" to redirects.load(),
      "sinceRedirectMs" to redirectAt?.elapsedNow()?.inWholeMilliseconds,
      *pageFields(),
    )
    publishProcessState()
    return redirectAt != null
  }

  /** A checkpoint some time after the member came back from a redirect: did the page do anything since? */
  internal fun afterReturn() {
    val returned = lastReturn ?: return
    log(
      "after_return",
      "seconds" to returned.at.elapsedNow().inWholeSeconds,
      "pageLoads" to pageLoads.load() - returned.pageLoads,
      "requests" to requests.load() - returned.requests,
      "consoleLines" to consoleLines.load() - returned.consoleLines,
      "stepChanges" to steps.load() - returned.steps,
      *pageFields(),
      updatesLastEvent = false,
    )
  }

  internal fun toolbarBack() {
    toolbarBackPressed = true
  }

  /** The checkout ended through Trustly, or the app refused its url. */
  internal fun ended(reason: TrustlyLeaveReason) {
    end(reason, stack = null)
  }

  /** The checkout left the screen. Logs nothing when [ended] already did. */
  internal fun left(activityFinishing: Boolean, changingConfigurations: Boolean = false) {
    val stack = runCatching { backstackKeys() }.getOrNull()
    end(
      trustlyLeaveReason(toolbarBackPressed = toolbarBackPressed, activityFinishing = activityFinishing),
      stack = TrustlyStackChange(
        change = if (stack == null) "unknown" else trustlyStackChange(stackBelowCheckout, stack, isCheckoutKey),
        leftTo = stack?.lastOrNull()?.let { it::class.simpleName },
        changingConfigurations = changingConfigurations,
      ),
    )
  }

  private class TrustlyStackChange(val change: String, val leftTo: String?, val changingConfigurations: Boolean)

  private fun end(reason: TrustlyLeaveReason, stack: TrustlyStackChange?) {
    if (!ended.compareAndSet(expectedValue = false, newValue = true)) return
    if (TrustlyCheckoutDiagnostics.detach(this)) TrustlyCheckoutDiagnostics.clearProcessState()
    log(
      "end",
      "reason" to reason.logName,
      "redirects" to redirects.load(),
      "lastEvent" to lastEvent,
      "secondsOpen" to openedAt.elapsedNow().inWholeSeconds,
      *pageFields(),
      "pageLoads" to pageLoads.load(),
      "requests" to requests.load(),
      "resourceErrors" to resourceErrors.load(),
      "httpErrors" to httpErrors.load(),
      "consoleLines" to consoleLines.load(),
      *(
        if (stack != null) {
          arrayOf(
            "stack" to stack.change,
            "leftTo" to stack.leftTo,
            "changingConfigurations" to stack.changingConfigurations,
          )
        } else {
          emptyArray()
        }
      ),
    )
  }

  /** Stores this checkout's state for the next process to read. Nothing after the checkout ended. */
  private fun publishProcessState() {
    if (ended.load()) return
    TrustlyCheckoutDiagnostics.publishProcessState(
      this,
      TrustlyProcessState(
        orderId = orderId,
        inBackground = backgroundAt != null,
        msSinceBackground = backgroundAt?.elapsedNow()?.inWholeMilliseconds,
        redirects = redirects.load(),
        msSinceRedirect = lastRedirectAt?.elapsedNow()?.inWholeMilliseconds,
        step = steps.load(),
      ),
    )
  }

  /** Where the member is in the checkout, for the lines that say what happened around it. */
  private fun pageFields(): Array<Pair<String, Any?>> = arrayOf(
    "step" to steps.load(),
    "heading" to page?.heading.quoted(),
    "subheading" to page?.subheading.quoted(),
    "dialog" to page?.dialog.quoted(),
  )

  private fun log(
    event: String,
    vararg fields: Pair<String, Any?>,
    priority: LogPriority = LogPriority.INFO,
    updatesLastEvent: Boolean = true,
  ) {
    // The WebView keeps running its page after the checkout left the screen, so lines can still arrive after `end`.
    val afterEnd = event != "end" && ended.load()
    if (updatesLastEvent && !afterEnd) lastEvent = event
    logcat(priority) {
      if (afterEnd) {
        trustlyCheckoutLogLine(event, "orderId" to orderId, *fields, "afterEnd" to true)
      } else {
        trustlyCheckoutLogLine(event, "orderId" to orderId, *fields)
      }
    }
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

internal fun maskedPath(path: String): String? {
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
