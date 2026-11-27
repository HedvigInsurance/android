package com.hedvig.android.logger

import com.hedvig.android.core.tracking.RumLogger

/**
 * Installs loggers that print, for a test in `commonTest`, where the JUnit [TestLogcatLoggingRule] is not available.
 * Without them the first [logcat] call fails the test. Call [install] from `@BeforeTest` and [uninstall] from
 * `@AfterTest`.
 */
object TestLogging {
  fun install(logcatLogger: LogcatLogger = TestLogcatLogger(), rumLogger: RumLogger = TestRumLogger()) {
    LogcatLogger.install(logcatLogger)
    RumLogger.install(rumLogger)
  }

  fun uninstall() {
    LogcatLogger.uninstall()
    RumLogger.uninstall()
  }
}
