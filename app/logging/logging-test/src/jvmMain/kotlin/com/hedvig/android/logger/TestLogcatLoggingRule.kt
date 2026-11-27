package com.hedvig.android.logger

import com.hedvig.android.core.tracking.RumLogger
import org.junit.rules.ExternalResource

/**
 * A test rule to install a [TestLogcatLogger] as a [LogcatLogger] for the test class to print to. A test in
 * `commonTest` uses [TestLogging] instead.
 * Just add:
 * ```
 * @get:Rule
 * val testLogcatLogger = TestLogcatLoggingRule()
 * ```
 */
class TestLogcatLoggingRule(
  private val testLogcatLogger: LogcatLogger = TestLogcatLogger(),
  private val testRumLogger: RumLogger = TestRumLogger(),
) : ExternalResource(), LogcatLogger by testLogcatLogger, RumLogger by testRumLogger {
  override fun before() {
    TestLogging.install(testLogcatLogger, testRumLogger)
  }

  override fun after() {
    TestLogging.uninstall()
  }
}
