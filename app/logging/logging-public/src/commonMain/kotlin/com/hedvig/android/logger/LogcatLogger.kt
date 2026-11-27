package com.hedvig.android.logger

import kotlin.concurrent.Volatile
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized

/**
 * Logger that [logcat] delegates to. Call [install] to install a new logger, the default is a
 * no-op logger. Calling [uninstall] falls back to the default no-op logger.
 */
interface LogcatLogger {
  /**
   * Write a log to its destination. Called by [logcat].
   */
  fun log(priority: LogPriority, throwable: Throwable?, tag: String?, message: () -> String)

  companion object : SynchronizedObject() {
    @Volatile
    @PublishedApi
    internal var logger: LogcatLogger = NoLog
      private set

    @Volatile
    private var installedThrowable: Throwable? = null

    val isInstalled: Boolean
      get() = installedThrowable != null

    /**
     * Installs a [LogcatLogger].
     *
     * It is an error to call [install] more than once however doing this won't throw, it'll log an error to the newly
     * provided logger.
     */
    fun install(logger: LogcatLogger) {
      synchronized(this) {
        if (isInstalled) {
          logger.log(LogPriority.ERROR, installedThrowable, null) {
            "Installing $logger even though a logger was previously installed"
          }
        }
        installedThrowable = RuntimeException("Previous logger installed here")
        this.logger = logger
      }
    }

    /**
     * Installs [logger] in place of the current one, if any, in one step, so no line is lost or reaches the no-op
     * logger in between. Unlike [install], it logs no error when a logger is already installed.
     */
    fun replace(logger: LogcatLogger) {
      synchronized(this) {
        installedThrowable = RuntimeException("Previous logger installed here")
        this.logger = logger
      }
    }

    /**
     * Replaces the current logger (if any) with a no-op logger.
     */
    fun uninstall() {
      synchronized(this) {
        installedThrowable = null
        logger = NoLog
      }
    }
  }

  /**
   * If this fails a test, add the `TestLogcatLoggingRule` test rule from `:logging-test` to it, or call
   * `TestLogging.install()` from `@BeforeTest` in `commonTest`.
   */
  private object NoLog : LogcatLogger {
    override fun log(priority: LogPriority, throwable: Throwable?, tag: String?, message: () -> String) =
      error("Should never receive any log")
  }
}
