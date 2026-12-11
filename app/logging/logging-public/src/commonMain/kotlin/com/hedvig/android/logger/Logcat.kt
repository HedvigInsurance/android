@file:OptIn(ExperimentalObjCRefinement::class)

package com.hedvig.android.logger

import com.hedvig.android.apollo.ApolloOperationError
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC

/**
 * The main entrypoint to logging in the entire app.
 */
@Suppress("NOTHING_TO_INLINE")
inline fun logcat(
  priority: LogPriority = LogPriority.INFO,
  throwable: Throwable? = null,
  tag: String? = null,
  noinline message: () -> String,
) {
  with(LogcatLogger.logger) {
    log(priority, throwable, tag, message)
  }
}

// SPIKE: Swift never calls it, and exporting it pulls Apollo and Okio into the Swift package, whose generated Okio
// bindings do not compile.
@HiddenFromObjC
@Suppress("NOTHING_TO_INLINE")
inline fun logcat(
  priority: LogPriority = LogPriority.INFO,
  operationError: ApolloOperationError,
  tag: String? = null,
  noinline message: () -> String,
) {
  val adjustedPriority = if (operationError.containsUnauthenticatedError) {
    priority.atMost(LogPriority.WARN)
  } else {
    priority
  }
  logcat(adjustedPriority, operationError.throwable, tag, message)
}
