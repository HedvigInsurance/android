package com.hedvig.android.feature.connect.payment.trustly.ui

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsExactly
import assertk.assertions.doesNotContain
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.LogcatLogger
import com.hedvig.android.logger.TestLogcatLoggingRule
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import org.junit.Rule
import org.junit.Test

class TrustlyCheckoutLogTest {
  private val lines = mutableListOf<String>()

  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule(
    testLogcatLogger = object : LogcatLogger {
      override fun log(priority: LogPriority, throwable: Throwable?, tag: String?, message: () -> String) {
        lines += message()
      }
    },
  )

  private val checkoutUrl =
    "https://checkout.test.trustly.com/checkout?SessionID=secret-session-0123456789&OrderID=8470584808#top"

  @Test
  fun `the order id is read from the checkout url, and nothing unsafe is`() {
    assertThat(trustlyOrderIdOrNull(checkoutUrl)).isEqualTo("8470584808")
    assertThat(trustlyOrderIdOrNull("https://checkout.trustly.com/checkout?orderId=42")).isEqualTo("42")
    assertThat(trustlyOrderIdOrNull("https://checkout.trustly.com/checkout?SessionID=1")).isNull()
    assertThat(trustlyOrderIdOrNull("https://checkout.trustly.com/checkout?OrderID=1%20or%20name@mail.com")).isNull()
    assertThat(trustlyOrderIdOrNull(null)).isNull()
  }

  @Test
  fun `a BankID redirect logs only its scheme, host, parameter names and the redirect parameter's shape`() {
    val bankId = loggableUrl("https://app.bankid.com/?autostarttoken=secret-token-value&redirect=null")!!
    assertThat(bankId.scheme).isEqualTo("https")
    assertThat(bankId.host).isEqualTo("app.bankid.com")
    assertThat(bankId.queryNames).containsExactly("autostarttoken", "redirect")
    assertThat(bankId.redirect).isEqualTo("null")

    val withReturn = loggableUrl("bankid:///?autostarttoken=x&redirect=https%3A%2F%2Flink.hedvig.com%2Fpath%3Fa%3Db")!!
    assertThat(withReturn.scheme).isEqualTo("bankid")
    assertThat(withReturn.host).isNull()
    assertThat(withReturn.redirect).isEqualTo("https://link.hedvig.com")

    assertThat(loggableUrl("https://app.bankid.com/?autostarttoken=x")!!.redirect).isEqualTo("absent")
    assertThat(loggableUrl("https://app.bankid.com/?redirect=")!!.redirect).isEqualTo("empty")
    assertThat(loggableUrl("https://app.bankid.com/?redirect=garbage")!!.redirect).isEqualTo("present")
  }

  @Test
  fun `user info, ports, query values and id-like path segments never reach the fields`() {
    val fields = loggableUrl("https://me%40mail.com:pw@Checkout.Trustly.com:443/checkout/a1b2c3d4e5f6/step?x=1")!!
    assertThat(fields.host).isEqualTo("checkout.trustly.com")
    assertThat(fields.path).isEqualTo("/checkout/{id}/step")
    assertThat(loggableUrl("https://a.com/?n%C3%A4me=1&ok=2")!!.queryNames).containsExactly("?", "ok")
  }

  @Test
  fun `the redirect line counts redirects and carries no query value`() {
    val log = TrustlyCheckoutLog(orderId = trustlyOrderIdOrNull(checkoutUrl))

    log.redirect("https://app.bankid.com/?autostarttoken=secret-token-value&redirect=null")
    log.redirect("https://app.bankid.com/?autostarttoken=secret-token-value&redirect=null")

    assertThat(lines).containsExactly(
      "TrustlyCheckout: redirect orderId=8470584808 n=1 scheme=https host=app.bankid.com " +
        "params=autostarttoken,redirect redirect=null step=0 heading=none subheading=none dialog=none",
      "TrustlyCheckout: redirect orderId=8470584808 n=2 scheme=https host=app.bankid.com " +
        "params=autostarttoken,redirect redirect=null step=0 heading=none subheading=none dialog=none",
    )
    lines.forEach { assertThat(it).doesNotContain("secret") }
  }

  @Test
  fun `coming back reports the time in the background and since the outstanding redirect`() {
    val time = TestTimeSource()
    val log = TrustlyCheckoutLog(orderId = "42", timeSource = time)
    log.foreground()
    log.redirect("bankid:///?autostarttoken=x")
    time += 2.seconds
    log.background()
    time += 30.seconds
    log.foreground()
    log.foreground()

    assertThat(lines.drop(1)).containsExactly(
      "TrustlyCheckout: background orderId=42 redirects=1 step=0 heading=none subheading=none dialog=none",
      "TrustlyCheckout: foreground orderId=42 secondsInBackground=30 secondsSinceRedirect=32 redirects=1 " +
        "sinceRedirectMs=32000 step=0 heading=none subheading=none dialog=none",
    )
  }

  @Test
  fun `the checkout end is logged exactly once, with the first reason`() {
    val time = TestTimeSource()
    val log = TrustlyCheckoutLog(orderId = "42", timeSource = time)
    log.redirect("bankid:///?autostarttoken=x")
    time += 75.seconds

    log.ended(TrustlyLeaveReason.Abort)
    log.left(activityFinishing = false)
    log.ended(TrustlyLeaveReason.Success)

    assertThat(lines.filter { " end " in it }).containsExactly(
      "TrustlyCheckout: end orderId=42 reason=abort redirects=1 lastEvent=redirect secondsOpen=75 step=0 " +
        "heading=none subheading=none dialog=none pageLoads=0 requests=0 resourceErrors=0 httpErrors=0 consoleLines=0",
    )
  }

  @Test
  fun `leaving the screen without a Trustly event logs why`() {
    TrustlyCheckoutLog(orderId = null).apply { toolbarBack() }.left(activityFinishing = true)
    TrustlyCheckoutLog(orderId = null).left(activityFinishing = true)
    TrustlyCheckoutLog(orderId = null).left(activityFinishing = false)

    val counters = "step=0 heading=none subheading=none dialog=none pageLoads=0 requests=0 resourceErrors=0 " +
      "httpErrors=0 consoleLines=0 stack=unknown leftTo=none changingConfigurations=false"
    assertThat(lines).containsExactly(
      "TrustlyCheckout: end orderId=none reason=toolbar_back redirects=0 lastEvent=opened secondsOpen=0 $counters",
      "TrustlyCheckout: end orderId=none reason=activity_finishing redirects=0 lastEvent=opened secondsOpen=0 $counters",
      "TrustlyCheckout: end orderId=none reason=left redirects=0 lastEvent=opened secondsOpen=0 $counters",
    )
  }

  @Test
  fun `leaving without going to the background keeps the last real step`() {
    val log = TrustlyCheckoutLog(orderId = "42")
    log.redirect("bankid:///?autostarttoken=x")
    log.background()
    log.foreground()
    log.pageFinished("https://checkout.trustly.com/checkout?OrderID=42")

    log.left(activityFinishing = false)

    assertThat(lines.last()).isEqualTo(
      "TrustlyCheckout: end orderId=42 reason=left redirects=1 lastEvent=page_finished secondsOpen=0 step=0 " +
        "heading=none subheading=none dialog=none pageLoads=1 requests=0 resourceErrors=0 httpErrors=0 " +
        "consoleLines=0 stack=unknown leftTo=none changingConfigurations=false",
    )
  }

  @Test
  fun `the leave reason prefers the toolbar over a finishing activity`() {
    assertThat(trustlyLeaveReason(toolbarBackPressed = true, activityFinishing = true))
      .isEqualTo(TrustlyLeaveReason.ToolbarBack)
    assertThat(trustlyLeaveReason(toolbarBackPressed = false, activityFinishing = true))
      .isEqualTo(TrustlyLeaveReason.ActivityFinishing)
    assertThat(trustlyLeaveReason(toolbarBackPressed = false, activityFinishing = false))
      .isEqualTo(TrustlyLeaveReason.LeftScreen)
  }

  @Test
  fun `a step is logged when the page shows something new, and its heading rides on the lines after it`() {
    val time = TestTimeSource()
    val log = TrustlyCheckoutLog(orderId = "42", timeSource = time)
    val chooseBank = trustlyPageStep("Välj bank", "/checkout", "Trustly", inputs = 1, buttons = 3, frames = 0)

    log.step(chooseBank)
    log.step(trustlyPageStep("Välj bank", "/checkout", "Trustly", inputs = 1, buttons = 0, frames = 0))
    time += 12.seconds
    log.step(trustlyPageStep("Identifiera dig med BankID", "/checkout", "Trustly", inputs = 0, buttons = 1, frames = 0))
    log.background()

    assertThat(lines).containsExactly(
      "TrustlyCheckout: step orderId=42 n=1 heading=\"Välj bank\" subheading=none dialog=none route=/checkout " +
        "title=\"Trustly\" inputs=1 buttons=3 frames=0 secondsOpen=0 buttonLabels=none",
      "TrustlyCheckout: step orderId=42 n=2 heading=\"Identifiera dig med BankID\" subheading=none dialog=none " +
        "route=/checkout title=\"Trustly\" inputs=0 buttons=1 frames=0 secondsOpen=12 buttonLabels=withheld",
      "TrustlyCheckout: background orderId=42 redirects=0 step=2 heading=\"Identifiera dig med BankID\" " +
        "subheading=none dialog=none",
    )
  }

  @Test
  fun `the checkpoints after a return say whether the page did anything since`() {
    val time = TestTimeSource()
    val log = TrustlyCheckoutLog(orderId = "42", timeSource = time)
    log.pageFinished("https://checkout.trustly.com/checkout")
    log.redirect("bankid:///?autostarttoken=x")
    log.background()
    time += 10.seconds
    assertThat(log.foreground()).isEqualTo(true)
    time += 5.seconds
    log.afterReturn()
    log.requestLoaded()
    log.console("LOG", "socket closed", "https://checkout.trustly.com/app.js", 1)
    time += 10.seconds
    log.afterReturn()

    assertThat(lines.filter { " after_return " in it }).containsExactly(
      "TrustlyCheckout: after_return orderId=42 seconds=5 pageLoads=0 requests=0 consoleLines=0 stepChanges=0 " +
        "step=0 heading=none subheading=none dialog=none",
      "TrustlyCheckout: after_return orderId=42 seconds=15 pageLoads=0 requests=1 consoleLines=1 stepChanges=0 " +
        "step=0 heading=none subheading=none dialog=none",
    )
    log.background()
    time += 1.seconds
    assertThat(log.foreground()).isEqualTo(false)
  }

  @Test
  fun `console lines are sanitised, keep only the source's host and path, and do not move the last step`() {
    val log = TrustlyCheckoutLog(orderId = "42")
    log.pageFinished("https://checkout.trustly.com/checkout")
    log.console(
      "ERROR",
      "WebSocket is not open: wss://ws.trustly.com/socket?sessionId=secret for 199001011234",
      "https://checkout.trustly.com/static/app.js?v=secret",
      12,
    )
    log.left(activityFinishing = false)

    assertThat(lines[1]).isEqualTo(
      "TrustlyCheckout: console orderId=42 level=error message=\"WebSocket is not open: wss://ws.trustly.com/socket " +
        "for {n}\" source=checkout.trustly.com/static/app.js line=12",
    )
    assertThat(lines.last()).contains("lastEvent=page_finished")
    lines.forEach { assertThat(it).doesNotContain("secret") }
  }

  @Test
  fun `errors inside the page are logged and counted on the end line`() {
    val log = TrustlyCheckoutLog(orderId = "42")
    log.resourceError("https://cdn.trustly.com/a/1234567890/x.js?k=secret", -2, "net::ERR_NAME_NOT_RESOLVED")
    log.httpError("https://checkout.trustly.com/api/poll?token=secret", 503, false)
    log.httpError("https://checkout.trustly.com/favicon.ico", 404, false)
    log.ended(TrustlyLeaveReason.Error)

    assertThat(lines[0]).isEqualTo(
      "TrustlyCheckout: resource_error orderId=42 code=-2 description=\"net::ERR_NAME_NOT_RESOLVED\" " +
        "host=cdn.trustly.com path=/a/{id}/x.js isMainFrame=false",
    )
    assertThat(lines[1]).isEqualTo(
      "TrustlyCheckout: http_error orderId=42 status=503 host=checkout.trustly.com path=/api/poll isMainFrame=false",
    )
    assertThat(lines.last()).contains("resourceErrors=1 httpErrors=2")
    lines.forEach { assertThat(it).doesNotContain("secret") }
  }

  @Test
  fun `leaving tells a pop from a covered screen and from a replaced stack`() {
    val below = listOf<Any>("Home", "Payments")
    val withCheckout = below + Checkout
    val isCheckout = { key: Any -> key == Checkout }
    assertThat(trustlyStackChange(below, below, isCheckout)).isEqualTo("popped")
    assertThat(trustlyStackChange(below, listOf("Home"), isCheckout)).isEqualTo("popped_further")
    assertThat(trustlyStackChange(below, listOf("Home", "Chat"), isCheckout)).isEqualTo("replaced")
    assertThat(trustlyStackChange(below, withCheckout + "Chat", isCheckout)).isEqualTo("covered")
    assertThat(trustlyStackChange(below, withCheckout, isCheckout)).isEqualTo("on_top")
    assertThat(trustlyStackChange(null, below, isCheckout)).isEqualTo("unknown")

    var stack: List<Any> = withCheckout
    val log = TrustlyCheckoutLog(orderId = "42", backstackKeys = { stack }, isCheckoutKey = isCheckout)
    log.opened(attach = 1)
    stack = below
    log.left(activityFinishing = false)
    assertThat(lines.last()).contains("reason=left")
    assertThat(lines.last()).contains("stack=popped leftTo=String changingConfigurations=false")
  }

  @Test
  fun `the same order shown again counts as a reattach, and the active order clears when it ends`() {
    val first = TrustlyCheckoutLog(orderId = "reattach-1")
    assertThat(TrustlyCheckoutDiagnostics.attach(first)).isEqualTo(1)
    assertThat(TrustlyCheckoutDiagnostics.activeOrderId).isEqualTo("reattach-1")
    first.left(activityFinishing = false, changingConfigurations = true)
    assertThat(TrustlyCheckoutDiagnostics.activeOrderId).isNull()

    val again = TrustlyCheckoutLog(orderId = "reattach-1")
    assertThat(TrustlyCheckoutDiagnostics.attach(again)).isEqualTo(2)
    again.opened(attach = 2)
    assertThat(lines.last()).isEqualTo(
      "TrustlyCheckout: opened orderId=reattach-1 attach=2 reattached=true stackDepth=0",
    )
    val other = TrustlyCheckoutLog(orderId = "reattach-2")
    assertThat(TrustlyCheckoutDiagnostics.attach(other)).isEqualTo(1)
    other.ended(TrustlyLeaveReason.Abort)
    assertThat(TrustlyCheckoutDiagnostics.activeOrderId).isNull()
  }

  @Test
  fun `an activity result is logged for the active checkout's redirects only`() {
    val log = TrustlyCheckoutLog(orderId = "result-1")
    TrustlyCheckoutDiagnostics.attach(log)
    TrustlyCheckoutDiagnostics.activityResult(requestCode = 7, resultCode = 0, hasData = false)
    TrustlyCheckoutDiagnostics.activityResult(requestCode = 0, resultCode = 0, hasData = false)
    log.ended(TrustlyLeaveReason.Abort)
    TrustlyCheckoutDiagnostics.activityResult(requestCode = 0, resultCode = -1, hasData = true)

    assertThat(lines.filter { " activity_result " in it }).containsExactly(
      "TrustlyCheckout: activity_result orderId=result-1 resultCode=0 hasData=false redirects=0 sinceRedirectMs=none",
    )
  }

  @Test
  fun `main activity lines carry the active order and no query or id`() {
    TrustlyCheckoutDiagnostics.mainActivityNewIntent(
      action = "android.intent.action.VIEW",
      data = "https://hedvig.com/trustly-return/0123456789abcdef?token=secret",
    )
    TrustlyCheckoutDiagnostics.mainActivityNotTaskRoot(action = null, isColdStart = true, data = null)

    assertThat(lines).containsExactly(
      "TrustlyCheckout: main_activity_new_intent orderId=none action=android.intent.action.VIEW scheme=https " +
        "host=hedvig.com path=/trustly-return/{id}",
      "TrustlyCheckout: main_activity_not_task_root orderId=none action=none isColdStart=true scheme=none host=none " +
        "path=none",
    )
  }

  @Test
  fun `outcome screens log what is shown and tapped, with the order before them`() {
    val time = TestTimeSource()
    val outcome = TrustlyOutcomeLog(time)
    outcome.orderId = "42"
    outcome.action("back")
    outcome.shown("failed")
    time += 4.seconds
    outcome.action("retry")
    outcome.left("failed")
    outcome.shown("cancelled")
    outcome.left("cancelled")

    assertThat(lines).containsExactly(
      "TrustlyCheckout: outcome_shown orderId=42 screen=failed",
      "TrustlyCheckout: outcome_action orderId=42 screen=failed action=retry secondsOnScreen=4",
      "TrustlyCheckout: outcome_left orderId=42 screen=failed action=retry secondsOnScreen=4",
      "TrustlyCheckout: outcome_shown orderId=42 screen=cancelled",
      "TrustlyCheckout: outcome_left orderId=42 screen=cancelled action=none secondsOnScreen=0",
    )
  }

  @Test
  fun `a subheading or a dialog on the same heading is a new step, and the blank page is none`() {
    val log = TrustlyCheckoutLog(orderId = "42")
    assertThat(trustlyPageStep(null, "blank", "", inputs = 0, buttons = 0, frames = 0)).isNull()
    log.step(trustlyPageStep("Anslut till Swedbank", "/c", null, 1, 1, 0, subheading = "Ange personnummer"))
    log.step(trustlyPageStep("Anslut till Swedbank", "/c", null, 1, 1, 0, subheading = "Identifiera dig med BankID"))
    log.step(
      trustlyPageStep(
        "Anslut till Swedbank",
        "/c",
        null,
        1,
        1,
        0,
        subheading = "Identifiera dig med BankID",
        dialog = "Vill du gå tillbaka?",
      ),
    )
    log.step(trustlyPageStep("Välj konto", "/c", null, 0, 2, 0, subheading = "Lönekonto 832 7"))

    assertThat(lines.map { it.substringAfter("heading=").substringBefore(" route=") }).containsExactly(
      "\"Anslut till Swedbank\" subheading=\"Ange personnummer\" dialog=none",
      "\"Anslut till Swedbank\" subheading=\"Identifiera dig med BankID\" dialog=none",
      "\"Anslut till Swedbank\" subheading=\"Identifiera dig med BankID\" dialog=\"Vill du gå tillbaka?\"",
      "\"Välj konto\" subheading=\"Lönekonto {n}\" dialog=none",
    )
  }

  @Test
  fun `lines from a page still running after the end say so, and do not change the last event`() {
    val log = TrustlyCheckoutLog(orderId = "42")
    log.pageFinished("https://checkout.trustly.com/checkout")
    log.left(activityFinishing = false)
    log.console("LOG", "Socket closed. Not reconnecting: checkout_done", null, 1)
    log.webViewReleased()

    assertThat(lines[2]).isEqualTo(
      "TrustlyCheckout: console orderId=42 level=log message=\"Socket closed. Not reconnecting: checkout_done\" " +
        "source=none line=1 afterEnd=true",
    )
    assertThat(lines[3]).isEqualTo("TrustlyCheckout: webview_released orderId=42 afterEnd=true")
    assertThat(lines[1]).contains("lastEvent=page_finished")
  }

  @Test
  fun `the activity result keeps the redirect time when the foreground came first`() {
    val time = TestTimeSource()
    val log = TrustlyCheckoutLog(orderId = "42", timeSource = time)
    log.redirect("bankid:///?autostarttoken=x")
    log.background()
    time += 12.seconds
    log.foreground()
    log.activityResult(resultCode = 0, hasData = false)

    assertThat(lines.last()).isEqualTo(
      "TrustlyCheckout: activity_result orderId=42 resultCode=0 hasData=false redirects=1 sinceRedirectMs=12000",
    )
  }

  @Test
  fun `button labels are logged before the first BankID redirect`() {
    val log = TrustlyCheckoutLog(orderId = "42")

    log.step(
      trustlyPageStep(
        "Välj bank",
        "/checkout",
        "Trustly",
        inputs = 1,
        buttons = 3,
        frames = 0,
        buttonLabels = listOf("Öppna BankID", "Avbryt", ""),
      ),
    )
    log.step(trustlyPageStep("Välj bank", "/checkout", "Trustly", 1, 0, 0, buttonLabels = emptyList()))

    assertThat(lines).containsExactly(
      "TrustlyCheckout: step orderId=42 n=1 heading=\"Välj bank\" subheading=none dialog=none route=/checkout " +
        "title=\"Trustly\" inputs=1 buttons=3 frames=0 secondsOpen=0 buttonLabels=\"Öppna BankID|Avbryt|-\"",
      "TrustlyCheckout: step orderId=42 n=2 heading=\"Välj bank\" subheading=none dialog=none route=/checkout " +
        "title=\"Trustly\" inputs=1 buttons=0 frames=0 secondsOpen=0 buttonLabels=none",
    )
  }

  @Test
  fun `button labels are withheld after the first BankID redirect, and no longer make a new step`() {
    val log = TrustlyCheckoutLog(orderId = "42")
    log.step(trustlyPageStep("Anslut till Swedbank", "/c", null, 0, 1, 0, buttonLabels = listOf("Fortsätt")))
    log.redirect("bankid:///?autostarttoken=x")
    lines.clear()

    log.step(trustlyPageStep("Anslut till Swedbank", "/c", null, 0, 1, 0, buttonLabels = listOf("Avbryt")))
    log.step(trustlyPageStep("Nästan klar", "/c", null, 0, 2, 0, buttonLabels = listOf("Godkänn", "Avbryt")))
    log.step(trustlyPageStep("Nästan klar", "/c", null, 0, 2, 0, buttonLabels = listOf("Lönekonto", "Sparkonto")))
    log.background()

    assertThat(lines).containsExactly(
      "TrustlyCheckout: step orderId=42 n=2 heading=\"Nästan klar\" subheading=none dialog=none route=/c " +
        "title=none inputs=0 buttons=2 frames=0 secondsOpen=0 buttonLabels=withheld",
      "TrustlyCheckout: background orderId=42 redirects=1 step=2 heading=\"Nästan klar\" subheading=none dialog=none",
    )
    lines.forEach {
      assertThat(it).doesNotContain("Godkänn")
      assertThat(it).doesNotContain("Lönekonto")
    }
  }

  @Test
  fun `withheld button labels never reach the stored process state`() {
    val states = mutableListOf<TrustlyProcessState?>()
    TrustlyCheckoutDiagnostics.processStateSink = { states += it }
    try {
      val log = TrustlyCheckoutLog(orderId = "labels-state")
      TrustlyCheckoutDiagnostics.attach(log)
      log.redirect("bankid:///?autostarttoken=x")
      log.step(trustlyPageStep("Nästan klar", "/c", null, 0, 1, 0, buttonLabels = listOf("Lönekonto")))
      log.ended(TrustlyLeaveReason.Abort)
    } finally {
      TrustlyCheckoutDiagnostics.processStateSink = null
    }

    assertThat(states.filterNotNull().map { it.step }).containsExactly(0, 1)
    lines.forEach { assertThat(it).doesNotContain("Lönekonto") }
  }

  @Test
  fun `a change of button labels is a new step until they are withheld`() {
    val labelled = { labels: List<String>? ->
      trustlyPageStep("Välj bank", "/c", "Trustly", 1, 2, 0, buttonLabels = labels)!!
    }
    assertThat(labelled(listOf("Öppna BankID")).sameStepAs(labelled(listOf("Öppna BankID")))).isEqualTo(true)
    assertThat(labelled(listOf("Öppna BankID")).sameStepAs(labelled(listOf("Avbryt")))).isEqualTo(false)
    assertThat(labelled(listOf("Konto 1")).sameStepAs(labelled(listOf("Konto 2")))).isEqualTo(true)
    assertThat(labelled(null).sameStepAs(labelled(emptyList()))).isEqualTo(true)

    val withheldA = labelled(listOf("Öppna BankID")).withButtonLabelsWithheld()
    val withheldB = labelled(listOf("Avbryt")).withButtonLabelsWithheld()
    assertThat(withheldA.buttonLabels).isNull()
    assertThat(withheldA.sameStepAs(withheldB)).isEqualTo(true)
    assertThat(labelled(listOf("Avbryt")).sameStepAs(withheldA)).isEqualTo(true)
    assertThat(withheldA.sameStepAs(labelled(listOf("Avbryt")))).isEqualTo(true)
  }

  @Test
  fun `only the screens before the bank login are on the label allowlist`() {
    assertThat(isBeforeBankLogin("Välj bank")).isEqualTo(true)
    assertThat(isBeforeBankLogin("Anslut till Swedbank")).isEqualTo(true)
    assertThat(isBeforeBankLogin("BankID är redan startat")).isEqualTo(true)
    assertThat(isBeforeBankLogin("Vi kan inte ansluta till din bank")).isEqualTo(true)
    assertThat(isBeforeBankLogin("Välj bank igen")).isEqualTo(false)
    assertThat(isBeforeBankLogin("Anslut till")).isEqualTo(false)
    assertThat(isBeforeBankLogin("Nästan klar")).isEqualTo(false)
    assertThat(isBeforeBankLogin("Välj konto för Autogiro")).isEqualTo(false)
    assertThat(isBeforeBankLogin("Choose bank")).isEqualTo(false)
  }

  @Test
  fun `a step without a heading is withheld but leaves the label gate open`() {
    val log = TrustlyCheckoutLog(orderId = "42")

    log.step(trustlyPageStep(null, "/c", "Trustly", 0, 1, 0, buttonLabels = listOf("Avbryt")))
    log.step(trustlyPageStep("Välj bank", "/c", "Trustly", 0, 2, 0, buttonLabels = listOf("Swedbank", "Avbryt")))

    assertThat(lines.map { it.substringAfter(" buttonLabels=") }).containsExactly(
      "withheld",
      "\"Swedbank|Avbryt\"",
    )
  }

  @Test
  fun `a heading after the bank login closes the label gate for the rest of the checkout`() {
    val log = TrustlyCheckoutLog(orderId = "42")

    log.step(trustlyPageStep("Välj bank", "/c", "Trustly", 0, 1, 0, buttonLabels = listOf("Swedbank")))
    log.step(trustlyPageStep("Anslut till Swedbank", "/c", "Trustly", 1, 2, 0, buttonLabels = listOf("Fortsätt")))
    log.step(trustlyPageStep("Nästan klar", "/c", "Trustly", 1, 2, 0, buttonLabels = listOf("Lönekonto")))
    log.step(trustlyPageStep("Välj bank", "/c", "Trustly", 0, 1, 0, buttonLabels = listOf("Swedbank")))
    log.step(trustlyPageStep(null, "/c", "Trustly", 0, 0, 0, buttonLabels = emptyList()))
    log.step(trustlyPageStep("Anslut till Swedbank", "/c", "Trustly", 1, 2, 0, buttonLabels = listOf("Fortsätt")))

    assertThat(
      lines.map {
        it.substringAfter("heading=").substringBefore(" ") + " " +
          it.substringAfter(" buttonLabels=")
      },
    )
      .containsExactly(
        "\"Välj \"Swedbank\"",
        "\"Anslut \"Fortsätt\"",
        "\"Nästan withheld",
        "\"Välj withheld",
        "none withheld",
        "\"Anslut withheld",
      )
    lines.forEach { assertThat(it).doesNotContain("Lönekonto") }
  }

  @Test
  fun `a screen after the bank login is withheld also when no redirect happened`() {
    val log = TrustlyCheckoutLog(orderId = "42")

    log.step(trustlyPageStep("Nästan klar", "/c", "Trustly", 1, 5, 0, buttonLabels = listOf("Tillbaka", "Fortsätt")))

    assertThat(lines.single()).isEqualTo(
      "TrustlyCheckout: step orderId=42 n=1 heading=\"Nästan klar\" subheading=none dialog=none route=/c " +
        "title=\"Trustly\" inputs=1 buttons=5 frames=0 secondsOpen=0 buttonLabels=withheld",
    )
  }

  @Test
  fun `an unknown heading in another language is withheld`() {
    val log = TrustlyCheckoutLog(orderId = "42")

    log.step(trustlyPageStep("Choose bank", "/c", "Trustly", 0, 1, 0, buttonLabels = listOf("Swedbank")))

    assertThat(lines.single()).contains("buttonLabels=withheld")
    assertThat(lines.single()).doesNotContain("Swedbank")
  }

  private object Checkout
}
