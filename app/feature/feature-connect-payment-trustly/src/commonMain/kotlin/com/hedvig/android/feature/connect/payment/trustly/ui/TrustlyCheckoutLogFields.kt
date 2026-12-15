package com.hedvig.android.feature.connect.payment.trustly.ui

import com.hedvig.android.logger.logcat
import kotlin.concurrent.Volatile
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * What the checkout page shows at one moment. Every text field has been through [sanitisedPageText], and every button
 * label through [sanitisedButtonLabel]. [buttonLabelsWithheld] is true once the labels were dropped, so they are not
 * logged, and [buttonLabels] is null then.
 */
internal class TrustlyPageStep(
  val heading: String?,
  val subheading: String?,
  val dialog: String?,
  val route: String?,
  val title: String?,
  val inputs: Int?,
  val buttons: Int?,
  val frames: Int?,
  val buttonLabels: List<String>?,
  val buttonLabelsWithheld: Boolean = false,
) {
  /**
   * The button count is left out: it changes while the page shows a spinner, within one step. The button labels are
   * compared only while neither step has withheld them.
   */
  fun sameStepAs(other: TrustlyPageStep): Boolean = heading == other.heading &&
    subheading == other.subheading &&
    dialog == other.dialog &&
    route == other.route &&
    title == other.title &&
    inputs == other.inputs &&
    (buttonLabelsWithheld || other.buttonLabelsWithheld || buttonLabels.orEmpty() == other.buttonLabels.orEmpty())

  /** This step without its button labels. */
  fun withButtonLabelsWithheld(): TrustlyPageStep = TrustlyPageStep(
    heading = heading,
    subheading = subheading,
    dialog = dialog,
    route = route,
    title = title,
    inputs = inputs,
    buttons = buttons,
    frames = frames,
    buttonLabels = null,
    buttonLabelsWithheld = true,
  )
}

/**
 * The page's texts made safe to log. [subheading] and [dialog] sit closer to account data (account names, balances),
 * so every digit in them is masked, not only longer numbers. Returns null for the blank page before the first load.
 */
internal fun trustlyPageStep(
  heading: String?,
  route: String?,
  title: String?,
  inputs: Int?,
  buttons: Int?,
  frames: Int?,
  subheading: String? = null,
  dialog: String? = null,
  buttonLabels: List<String?>? = null,
): TrustlyPageStep? {
  if (heading.isNullOrBlank() && subheading.isNullOrBlank() && dialog.isNullOrBlank() &&
    (route.isNullOrBlank() || route == "blank")
  ) {
    return null
  }
  return trustlyPageStepOf(heading, subheading, dialog, route, title, inputs, buttons, frames, buttonLabels)
}

private fun trustlyPageStepOf(
  heading: String?,
  subheading: String?,
  dialog: String?,
  route: String?,
  title: String?,
  inputs: Int?,
  buttons: Int?,
  frames: Int?,
  buttonLabels: List<String?>?,
): TrustlyPageStep = TrustlyPageStep(
  heading = sanitisedPageText(heading, MAX_HEADING_LENGTH),
  subheading = sanitisedPageText(subheading, MAX_HEADING_LENGTH, maskAllDigits = true),
  dialog = sanitisedPageText(dialog, MAX_HEADING_LENGTH, maskAllDigits = true),
  route = sanitisedRoute(route),
  title = sanitisedPageText(title, MAX_HEADING_LENGTH),
  inputs = inputs,
  buttons = buttons,
  frames = frames,
  buttonLabels = buttonLabels?.take(MAX_BUTTON_LABELS)?.map(::sanitisedButtonLabel),
)

/**
 * A button's label made safe to log: through [sanitisedPageText], then replaced whole by `#` when it has any digit,
 * so no part of a number is ever logged, `-` when it is empty (an icon-only button), without `|` and `"`, and capped
 * at [MAX_BUTTON_LABEL_LENGTH].
 */
internal fun sanitisedButtonLabel(label: String?): String {
  if (label != null && label.any { it.isDigit() }) return "#"
  val stripped = label?.replace("|", "")?.replace("\"", "")
  return sanitisedPageText(stripped, MAX_BUTTON_LABEL_LENGTH) ?: "-"
}

/**
 * Text written by Trustly's page (headings, console messages, error descriptions), made safe to log: whitespace
 * collapsed, urls cut to scheme, host and masked path, any other query string dropped, email-like strings, long
 * id-like tokens and every number of 4 or more digits (spaces, dashes, dots and slashes between them included)
 * masked (every number at all with [maskAllDigits]), double quotes replaced, and the result capped at [maxLength].
 */
internal fun sanitisedPageText(text: String?, maxLength: Int, maskAllDigits: Boolean = false): String? {
  if (text == null) return null
  var result = WHITESPACE.replace(text, " ").trim()
  result = URL.replace(result) { match ->
    val fields = loggableUrl(match.value)
    if (fields?.scheme != null) "${fields.scheme}://${fields.host.orEmpty()}${fields.path.orEmpty()}" else "{url}"
  }
  result = EMAIL.replace(result, "{email}")
  result = QUERY.replace(result, "?{query}")
  result = ID_LIKE_TOKEN.replace(result, "{id}")
  result = NUMBER.replace(result) { match ->
    if (maskAllDigits || match.value.count { it.isDigit() } >= 4) "{n}" else match.value
  }
  result = result.replace('"', '\'')
  if (result.length > maxLength) result = result.take(maxLength - 3) + "..."
  return result.ifEmpty { null }
}

/** The page's own route (its path and hash), without a query and with id-like segments masked. */
internal fun sanitisedRoute(route: String?): String? {
  if (route.isNullOrBlank()) return null
  val withoutQuery = route.substringBefore('?')
  val path = maskedPath(withoutQuery.substringBefore('#')).orEmpty()
  val hash = withoutQuery.substringAfter('#', missingDelimiterValue = "")
  val route = if ('#' in withoutQuery) "$path#${maskedPath(hash).orEmpty()}" else path
  return sanitisedPageText(route, MAX_ROUTE_LENGTH)
}

internal fun sanitisedQuoted(text: String?, maxLength: Int): String? = sanitisedPageText(text, maxLength).quoted()

internal fun String?.quoted(): String? = this?.let { "\"$it\"" }

/**
 * How the back stack changed between the checkout being shown ([below] is what sat under it then) and it leaving the
 * screen ([now]): `on_top` when it is still the top (the screen went away for another reason, such as the activity),
 * `covered` when another screen was put on top, `popped` when the stack is back to what was below it, which is Back
 * or the toolbar arrow, `popped_further` when more than the checkout was popped, and `replaced` when the stack was
 * replaced by something else, such as a deep link or a logout.
 */
internal fun trustlyStackChange(below: List<Any>?, now: List<Any>, isCheckoutKey: (Any) -> Boolean): String {
  val checkoutIndex = now.indexOfLast(isCheckoutKey)
  return when {
    checkoutIndex >= 0 && checkoutIndex == now.lastIndex -> "on_top"
    checkoutIndex >= 0 -> "covered"
    below == null -> "unknown"
    now == below -> "popped"
    below.size > now.size && below.take(now.size) == now -> "popped_further"
    else -> "replaced"
  }
}

/**
 * The checkout on screen right now, process wide, so that `MainActivity` can put its order id on what it logs about
 * the redirect's return. Cleared when the checkout ends.
 */
object TrustlyCheckoutDiagnostics {
  @Volatile
  private var active: TrustlyCheckoutLog? = null

  @Volatile
  private var lastOrderId: String? = null

  @Volatile
  private var attachesOfLastOrder: Int = 0

  /** The order id of the checkout on screen, if one is. */
  val activeOrderId: String?
    get() = active?.orderId

  /** Makes [log] the active checkout, and returns how many times its order has been attached, this time included. */
  internal fun attach(log: TrustlyCheckoutLog): Int {
    active = log
    if (log.orderId != null && log.orderId == lastOrderId) {
      attachesOfLastOrder++
    } else {
      lastOrderId = log.orderId
      attachesOfLastOrder = 1
    }
    return attachesOfLastOrder
  }

  /** Returns whether [log] was the active checkout. */
  internal fun detach(log: TrustlyCheckoutLog): Boolean {
    if (active !== log) return false
    active = null
    return true
  }

  /**
   * Where the open checkout's state is published, so the next process can tell how this one ended with it open. Set
   * by the Android app at start. Null clears it.
   */
  @Volatile
  internal var processStateSink: ((TrustlyProcessState?) -> Unit)? = null

  /** Publishes [state] when [log] is the active checkout, so a checkout no longer on screen never overwrites it. */
  internal fun publishProcessState(log: TrustlyCheckoutLog, state: TrustlyProcessState) {
    if (active !== log) return
    val sink = processStateSink ?: return
    runCatching { sink(state) }
  }

  internal fun clearProcessState() {
    val sink = processStateSink ?: return
    runCatching { sink(null) }
  }

  /** The result of an activity started for a result with [requestCode]. Logs only the checkout's own redirects. */
  fun activityResult(requestCode: Int, resultCode: Int, hasData: Boolean) {
    if (requestCode != TRUSTLY_REDIRECT_REQUEST_CODE) return
    active?.activityResult(resultCode, hasData)
  }

  fun mainActivityNewIntent(action: String?, data: String?) {
    val fields = loggableUrl(data)
    logcat {
      trustlyCheckoutLogLine(
        "main_activity_new_intent",
        "orderId" to activeOrderId,
        "action" to action,
        "scheme" to fields?.scheme,
        "host" to fields?.host,
        "path" to fields?.path,
      )
    }
  }

  fun mainActivityNotTaskRoot(action: String?, isColdStart: Boolean, data: String?) {
    val fields = loggableUrl(data)
    logcat {
      trustlyCheckoutLogLine(
        "main_activity_not_task_root",
        "orderId" to activeOrderId,
        "action" to action,
        "isColdStart" to isColdStart,
        "scheme" to fields?.scheme,
        "host" to fields?.host,
        "path" to fields?.path,
      )
    }
  }
}

/**
 * Logs the app's own screens after a checkout (connected, cancelled, failed) and what the member does on them.
 * [orderId] is the order of the checkout before it, none when the session never started.
 */
internal class TrustlyOutcomeLog(private val timeSource: TimeSource = TimeSource.Monotonic) {
  @Volatile
  var orderId: String? = null

  @Volatile
  private var screen: String? = null

  @Volatile
  private var shownAt: TimeMark? = null

  @Volatile
  private var action: String? = null

  fun shown(screen: String) {
    this.screen = screen
    shownAt = timeSource.markNow()
    action = null
    logcat { trustlyCheckoutLogLine("outcome_shown", "orderId" to orderId, "screen" to screen) }
  }

  /** The member tapped [action]. Logs nothing when no outcome screen is shown. */
  fun action(action: String) {
    val screen = screen ?: return
    this.action = action
    logcat {
      trustlyCheckoutLogLine(
        "outcome_action",
        "orderId" to orderId,
        "screen" to screen,
        "action" to action,
        "secondsOnScreen" to shownAt?.elapsedNow()?.inWholeSeconds,
      )
    }
  }

  /** The screen went away. `action=none` means without a tap: system Back, or the app leaving the flow. */
  fun left(screen: String) {
    if (this.screen != screen) return
    logcat {
      trustlyCheckoutLogLine(
        "outcome_left",
        "orderId" to orderId,
        "screen" to screen,
        "action" to (action ?: "none"),
        "secondsOnScreen" to shownAt?.elapsedNow()?.inWholeSeconds,
      )
    }
    this.screen = null
  }
}

/** The request code the checkout's redirects are started with. */
internal const val TRUSTLY_REDIRECT_REQUEST_CODE = 0

internal const val MAX_HEADING_LENGTH = 60
internal const val MAX_ROUTE_LENGTH = 80
internal const val MAX_BUTTON_LABEL_LENGTH = 24
internal const val MAX_BUTTON_LABELS = 12

/**
 * Whether [heading] is one of the checkout's screens before the bank login, the only screens whose button labels are
 * logged. A member who logs in with a QR code or on another device never triggers a redirect to BankID, so the
 * redirect count alone cannot tell when the page starts showing their accounts. Swedish only: any other heading,
 * in any language, counts as after the login.
 */
internal fun isBeforeBankLogin(heading: String): Boolean = heading in BEFORE_BANK_LOGIN_HEADINGS ||
  (heading.startsWith(BEFORE_BANK_LOGIN_HEADING_PREFIX) && heading.length > BEFORE_BANK_LOGIN_HEADING_PREFIX.length)

private val BEFORE_BANK_LOGIN_HEADINGS = setOf(
  "Välj bank",
  "BankID är redan startat",
  "Vi kan inte ansluta till din bank",
)
private const val BEFORE_BANK_LOGIN_HEADING_PREFIX = "Anslut till "
internal const val MAX_DESCRIPTION_LENGTH = 80
internal const val MAX_CONSOLE_MESSAGE_LENGTH = 200
internal const val MAX_CONSOLE_LINES = 300

private val WHITESPACE = Regex("\\s+")
private val URL = Regex("[A-Za-z][A-Za-z0-9+.\\-]*://[^\\s\"'<>()]+")
private val EMAIL = Regex("[^\\s@\"'<>()]+@[^\\s@\"'<>()]+\\.[A-Za-z]{2,}")
private val QUERY = Regex("\\?[^\\s{]+")
private val ID_LIKE_TOKEN = Regex(
  "(?<![A-Za-z0-9_\\-])(?=[A-Za-z0-9_\\-]*[0-9])[A-Za-z0-9_\\-]{16,}(?![A-Za-z0-9_\\-])",
)
private val NUMBER = Regex("\\d(?:[\\d \\-./]*\\d)?")
