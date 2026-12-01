@file:OptIn(ExperimentalObjCEnum::class, ExperimentalObjCRefinement::class)

package com.hedvig.android.iosdata.bridge

import arrow.core.getOrElse
import arrow.core.raise.Raise
import arrow.core.raise.either
import com.apollographql.apollo.exception.ApolloException
import com.apollographql.apollo.exception.ApolloNetworkException
import com.hedvig.android.apollo.ApolloOperationError
import com.hedvig.android.apollo.WrapsApolloOperationError
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.core.common.MemberFacingErrorMessage
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import kotlin.coroutines.cancellation.CancellationException
import kotlin.experimental.ExperimentalObjCEnum
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC
import kotlin.native.ObjCEnum

/**
 * Why a read the iOS app awaits failed. Swift finds it in the `KotlinException` entry of the error it catches.
 * [memberFacingMessage] is the text the backend wrote for the member, set when the read raised a
 * [MemberFacingErrorMessage], and the iOS app shows it as the error's description.
 */
class ReadFailure(
  val kind: ReadFailureKind,
  cause: Throwable? = null,
  val memberFacingMessage: String? = null,
) : Exception(kind.name, cause)

@ObjCEnum
enum class ReadFailureKind {
  /** No answer arrived. */
  NETWORK,

  /** The backend rejected the member's token. */
  UNAUTHENTICATED,

  /** Anything else. */
  OTHER,
}

/**
 * Runs the read [name] for the iOS app. A failure [block] raises (an [ApolloOperationError], an [ErrorMessage], or
 * anything else) or throws is thrown as a [ReadFailure]; a cancellation passes through unchanged. An [ErrorMessage] made
 * from an [ApolloOperationError] fails the way that error would. A [MemberFacingErrorMessage] fails as OTHER and hands
 * its text to Swift in [ReadFailure.memberFacingMessage]; the message of any other [ErrorMessage] stays in Kotlin.
 *
 * A failure is logged here only when the Apollo logging interceptor did not log it: UNAUTHENTICATED and a
 * [MemberFacingErrorMessage] at INFO, any other raised value and a throw that is not an [ApolloException] at ERROR. A
 * line names [name] and classes only, never a message, since one can quote what the member sent or was shown.
 */
@HiddenFromObjC
suspend fun <T> iosReadOrThrow(name: String, block: suspend Raise<Any>.() -> T): T = try {
  either { block() }.getOrElse { throw readFailureOf(name, it) }
} catch (e: CancellationException) {
  throw e
} catch (e: ReadFailure) {
  throw e
} catch (e: Throwable) {
  if (e !is ApolloException) {
    logcat(LogPriority.ERROR) { "iOS read $name threw ${e::class.simpleName}" }
  }
  throw ReadFailure(kindOf(e), e)
}

private fun readFailureOf(name: String, error: Any): ReadFailure = when (error) {
  is ApolloOperationError -> {
    if (error.containsUnauthenticatedError) {
      logcat(LogPriority.INFO) { "iOS read $name was unauthenticated" }
      ReadFailure(ReadFailureKind.UNAUTHENTICATED, error.throwable)
    } else {
      ReadFailure(kindOf(error.throwable), error.throwable)
    }
  }

  is WrapsApolloOperationError -> {
    readFailureOf(name, error.apolloOperationError)
  }

  is MemberFacingErrorMessage -> {
    logcat(LogPriority.INFO) { "iOS read $name raised a MemberFacingErrorMessage" }
    ReadFailure(ReadFailureKind.OTHER, memberFacingMessage = error.message)
  }

  is ErrorMessage -> {
    logcat(LogPriority.ERROR) {
      "iOS read $name raised an ErrorMessage" + error.throwable?.let { " from ${it::class.simpleName}" }.orEmpty()
    }
    ReadFailure(kindOf(error.throwable), error.throwable)
  }

  else -> {
    logcat(LogPriority.ERROR) { "iOS read $name raised ${error::class.simpleName}" }
    ReadFailure(ReadFailureKind.OTHER)
  }
}

private fun kindOf(throwable: Throwable?): ReadFailureKind = when (throwable) {
  is ApolloNetworkException -> ReadFailureKind.NETWORK
  else -> ReadFailureKind.OTHER
}
