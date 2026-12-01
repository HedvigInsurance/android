package com.hedvig.android.feature.chat.data

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

class MessageRetryGuardTest {
  @Test
  fun `a second retry of the same message is skipped while the first is running`() = runTest {
    val guard = MessageRetryGuard()
    val firstRetryCanFinish = CompletableDeferred<Unit>()
    var timesSent = 0

    val firstRetry = async {
      guard.runUnlessInFlight("message") {
        firstRetryCanFinish.await()
        timesSent++
      }
    }
    runCurrent()
    val secondRetry = guard.runUnlessInFlight("message") { timesSent++ }
    val otherMessage = guard.runUnlessInFlight("other message") { "sent" }
    firstRetryCanFinish.complete(Unit)

    assertThat(secondRetry).isNull()
    assertThat(otherMessage).isEqualTo("sent")
    assertThat(firstRetry.await()).isEqualTo(0)
    assertThat(timesSent).isEqualTo(1)
  }

  @Test
  fun `a message can be retried again once its retry has failed`() = runTest {
    val guard = MessageRetryGuard()

    runCatching { guard.runUnlessInFlight("message") { error("upload failed") } }
    val nextRetry = guard.runUnlessInFlight("message") { "sent" }

    assertThat(nextRetry).isEqualTo("sent")
  }
}
