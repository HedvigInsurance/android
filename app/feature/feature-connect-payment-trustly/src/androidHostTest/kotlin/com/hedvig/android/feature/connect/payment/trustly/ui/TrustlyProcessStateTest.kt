package com.hedvig.android.feature.connect.payment.trustly.ui

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEqualTo
import assertk.assertions.isNull
import assertk.assertions.matches
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.LogcatLogger
import com.hedvig.android.logger.TestLogcatLoggingRule
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import org.junit.Rule
import org.junit.Test

class TrustlyProcessStateTest {
  private val lines = mutableListOf<String>()

  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule(
    testLogcatLogger = object : LogcatLogger {
      override fun log(priority: LogPriority, throwable: Throwable?, tag: String?, message: () -> String) {
        lines += message()
      }
    },
  )

  private val now = 1_765_000_000_000L
  private val stored = "v1;oldprocess;1764999995000;13858339514;1;1764999990000;1;1764999988000;3"

  @Test
  fun `the state round-trips`() {
    val state = TrustlyProcessState(
      orderId = "13858339514",
      inBackground = true,
      msSinceBackground = 10_000,
      redirects = 1,
      msSinceRedirect = 12_000,
      step = 3,
    )

    val text = encodeTrustlyProcessState(state, "abc123", now)

    assertThat(text).isEqualTo("v1;abc123;1765000000000;13858339514;1;1764999990000;1;1764999988000;3")
    assertThat(decodeTrustlyProcessState(text)).isEqualTo(
      DecodedTrustlyProcessState(
        processToken = "abc123",
        lastWriteEpochMs = now,
        orderId = "13858339514",
        inBackground = true,
        backgroundAtEpochMs = 1_764_999_990_000,
        redirects = 1,
        redirectAtEpochMs = 1_764_999_988_000,
        step = 3,
      ),
    )
  }

  @Test
  fun `an order id that is not plain is left out, and the process token is short and plain`() {
    val unsafe = TrustlyProcessState("a;b", false, null, 0, null, 0)
    assertThat(encodeTrustlyProcessState(unsafe, "t", now)).isEqualTo("v1;t;1765000000000;-;0;-;0;-;0")
    val tooLong = TrustlyProcessState("1".repeat(65), false, null, 0, null, 0)
    assertThat(decodeTrustlyProcessState(encodeTrustlyProcessState(tooLong, "t", now))!!.orderId).isNull()
    assertThat(newTrustlyProcessToken()).matches(Regex("[a-z0-9]{16}"))
    assertThat(newTrustlyProcessToken()).isNotEqualTo(newTrustlyProcessToken())
  }

  @Test
  fun `anything that is not our state decodes to nothing`() {
    listOf(
      null,
      "",
      "v1;t;1;" + "1".repeat(300) + ";0;-;0;-;0",
      "v2;t;1;1;0;-;0;-;0",
      "v1;t;1;1;0;-;0;-",
      "v1;t;1;1;0;-;0;-;0;extra",
      "v1;T!;1;1;0;-;0;-;0",
      "v1;t;-;1;0;-;0;-;0",
      "v1;t;1;1;2;-;0;-;0",
      "v1;t;1;1;0;yesterday;0;-;0",
      "v1;t;1;1;0;-;-1;-;0",
      "v1;t;1;a b;0;-;0;-;0",
      "some other app data",
    ).forEach { assertThat(decodeTrustlyProcessState(it)).isNull() }
  }

  @Test
  fun `the previous process's exit is logged with readable names and the time it spent in the background`() {
    val exits = listOf(
      exit(processName = "com.hedvig.dev.app:other"),
      exit(processName = "com.hedvig.dev.app", description = "remove task 0123456789"),
      exit(processName = "com.hedvig.dev.app"),
    )

    val line = trustlyPreviousProcessExitLine(stored, "newprocess", exits, "com.hedvig.dev.app", true, now + 60_000)

    assertThat(line).isEqualTo(
      "TrustlyCheckout: previous_process_exit orderId=13858339514 reason=USER_REQUESTED importance=CACHED status=0 " +
        "inBackground=true secondsInBackgroundAtExit=10 secondsSinceRedirectAtExit=12 redirects=1 step=3 " +
        "rssKb=200000 pssKb=150000 lowMemoryReportSupported=true secondsSinceExit=60 secondsSinceLastWrite=65 " +
        "description=\"remove task {n}\"",
    )
  }

  @Test
  fun `without a matching exit record the line still goes out with an unknown reason`() {
    val expected = "TrustlyCheckout: previous_process_exit orderId=13858339514 reason=unknown importance=none " +
      "status=none inBackground=true secondsInBackgroundAtExit=none secondsSinceRedirectAtExit=none redirects=1 " +
      "step=3 rssKb=none pssKb=none lowMemoryReportSupported=none secondsSinceExit=none secondsSinceLastWrite=5 " +
      "description=none"
    assertThat(trustlyPreviousProcessExitLine(stored, "new", emptyList(), "app", null, now)).isEqualTo(expected)
    val olderThanTheState = listOf(exit("app", timestampEpochMs = 1_764_999_994_999))
    assertThat(trustlyPreviousProcessExitLine(stored, "new", olderThanTheState, "app", null, now)).isEqualTo(expected)
    assertThat(trustlyPreviousProcessExitLine(stored, "new", listOf(exit("app:remote")), "app", null, now))
      .isEqualTo(expected)
  }

  @Test
  fun `no stored state, or a state this process wrote, means no line`() {
    assertThat(trustlyPreviousProcessExitLine(null, "new", listOf(exit("app")), "app", null, now)).isNull()
    assertThat(trustlyPreviousProcessExitLine("garbage", "new", listOf(exit("app")), "app", null, now)).isNull()
    assertThat(trustlyPreviousProcessExitLine(stored, "oldprocess", listOf(exit("app")), "app", null, now)).isNull()
  }

  @Test
  fun `the previous state is read before a restored checkout overwrites it, logged once, and the new one kept`() {
    val storage = FakeStorage(stored)
    val queue = mutableListOf<() -> Unit>()
    val store = TrustlyProcessStateStore(storage, "newprocess", { now }, { queue += it })
    val logged = mutableListOf<String>()

    store.start({ text, token -> trustlyPreviousProcessExitLine(text, token, emptyList(), "app", null, now) }) {
      logged += it
    }
    store.publish(TrustlyProcessState("777", false, null, 0, null, 1))
    queue.forEach { it() }

    assertThat(logged.single()).matches(Regex(".* orderId=13858339514 reason=unknown .*"))
    assertThat(storage.value).isEqualTo("v1;newprocess;1765000000000;777;0;-;0;-;1")

    val nextProcess = TrustlyProcessStateStore(storage, "nextprocess", { now }, { it() })
    val loggedNext = mutableListOf<String>()
    nextProcess.start({ text, token -> trustlyPreviousProcessExitLine(text, token, emptyList(), "app", null, now) }) {
      loggedNext += it
    }
    assertThat(loggedNext.single()).matches(Regex(".* orderId=777 .*"))
    assertThat(storage.value).isNull()

    val afterThat = mutableListOf<String>()
    TrustlyProcessStateStore(storage, "third", { now }, { it() }).start({ _, _ -> "line" }) { afterThat += it }
    assertThat(afterThat).isEmpty()
  }

  @Test
  fun `the active checkout publishes its state while open and clears it when it ends`() {
    val published = mutableListOf<String?>()
    TrustlyCheckoutDiagnostics.processStateSink = { state ->
      published += state?.let { encodeTrustlyProcessState(it, "p", now) }
    }
    try {
      val time = TestTimeSource()
      val log = TrustlyCheckoutLog(orderId = "42", timeSource = time)
      val notActive = TrustlyCheckoutLog(orderId = "43", timeSource = time)
      TrustlyCheckoutDiagnostics.attach(log)
      log.opened(attach = 1)
      log.redirect("bankid:///?autostarttoken=x")
      time += 2.seconds
      log.background()
      notActive.background()
      time += 3.seconds
      log.foreground()
      log.left(activityFinishing = false)
      log.background()

      assertThat(published).containsExactly(
        "v1;p;$now;42;0;-;0;-;0",
        "v1;p;$now;42;0;-;1;$now;0",
        "v1;p;$now;42;1;$now;1;${now - 2000};0",
        "v1;p;$now;42;0;-;1;${now - 5000};0",
        null,
      )
    } finally {
      TrustlyCheckoutDiagnostics.processStateSink = null
    }
  }

  private fun exit(processName: String, description: String? = null, timestampEpochMs: Long = now) = TrustlyProcessExit(
    processName = processName,
    reason = 10,
    importance = 400,
    status = 0,
    timestampEpochMs = timestampEpochMs,
    rssKb = 200_000,
    pssKb = 150_000,
    description = description,
  )

  private class FakeStorage(var value: String?) : TrustlyProcessStateStorage {
    override fun read(): String? = value

    override fun write(state: String) {
      value = state
    }

    override fun clear() {
      value = null
    }
  }
}
