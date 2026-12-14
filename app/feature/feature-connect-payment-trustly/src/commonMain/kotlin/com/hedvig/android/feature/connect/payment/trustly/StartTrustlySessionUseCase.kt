package com.hedvig.android.feature.connect.payment.trustly

import arrow.core.Either
import arrow.core.raise.either
import arrow.core.raise.ensureNotNull
import com.apollographql.apollo.ApolloClient
import com.hedvig.android.apollo.ErrorMessage
import com.hedvig.android.apollo.safeExecute
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.core.common.di.AppScope
import com.hedvig.android.feature.connect.payment.trustly.data.TrustlyCallback
import com.hedvig.android.feature.connect.payment.trustly.ui.trustlyCheckoutLogLine
import com.hedvig.android.feature.connect.payment.trustly.ui.trustlyOrderIdOrNull
import com.hedvig.android.logger.logcat
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.TimeSource
import octopus.SetupTrustlyPayoutMutation

@SingleIn(AppScope::class)
@Inject
internal class StartTrustlySessionUseCase(
  private val apolloClient: ApolloClient,
  private val trustlyCallback: TrustlyCallback,
) {
  suspend fun invoke(isRetry: Boolean = false): Either<ErrorMessage, TrustlyInitiateProcessUrl> {
    val startedAt = TimeSource.Monotonic.markNow()
    return either {
      val data = apolloClient
        .mutation(
          SetupTrustlyPayoutMutation(
            successUrl = trustlyCallback.successUrl,
            failureUrl = trustlyCallback.failureUrl,
          ),
        )
        .safeExecute(::ErrorMessage)
        .onLeft {
          logcat {
            trustlyCheckoutLogLine(
              "session_failed",
              "reason" to "request",
              "retry" to isRetry,
              "durationMs" to startedAt.elapsedNow().inWholeMilliseconds,
            )
          }
        }
        .bind()
      val output = data.paymentMethodSetupTrustly
      logcat { "StartTrustlySessionUseCase received status: ${output.status}, url present: ${output.url != null}" }
      logcat {
        trustlyCheckoutLogLine(
          if (output.url != null) "session_started" else "session_failed",
          "status" to output.status,
          "orderId" to trustlyOrderIdOrNull(output.url),
          "retry" to isRetry,
          "durationMs" to startedAt.elapsedNow().inWholeMilliseconds,
        )
      }
      val url = ensureNotNull(output.url) {
        ErrorMessage(output.error?.message)
      }
      TrustlyInitiateProcessUrl(url)
    }
  }
}

@JvmInline
internal value class TrustlyInitiateProcessUrl(val url: String)
