package com.hedvig.android.feature.chat.data

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Lets only one retry of a failed message run at a time. A failed bubble keeps its retry button
 * while its file uploads, so it can be tapped again before the first retry has sent the message,
 * and every retry sends the same message id.
 */
internal class MessageRetryGuard {
  private val mutex = Mutex()
  private val messageIdsInFlight = mutableSetOf<String>()

  /**
   * Runs [block] unless a retry of [messageId] is already running, in which case it returns null.
   */
  suspend fun <T> runUnlessInFlight(messageId: String, block: suspend () -> T): T? {
    val started = mutex.withLock { messageIdsInFlight.add(messageId) }
    if (!started) return null
    try {
      return block()
    } finally {
      withContext(NonCancellable) {
        mutex.withLock { messageIdsInFlight.remove(messageId) }
      }
    }
  }
}
