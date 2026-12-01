package com.hedvig.android.iosdata.bridge

import arrow.core.Either
import assertk.assertFailure
import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.containsExactly
import assertk.assertions.doesNotContain
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isSameInstanceAs
import assertk.assertions.prop
import com.apollographql.apollo.exception.ApolloNetworkException
import com.apollographql.apollo.exception.ApolloParseException
import com.hedvig.android.apollo.ApolloOperationError
import com.hedvig.android.apollo.ErrorMessage
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.core.common.MemberFacingErrorMessage
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.LogcatLogger
import com.hedvig.android.logger.TestLogging
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class IosReadOrThrowTest {
  private val logged = mutableListOf<LoggedLine>()

  @BeforeTest
  fun installLoggers() {
    TestLogging.install(
      logcatLogger = object : LogcatLogger {
        override fun log(priority: LogPriority, throwable: Throwable?, tag: String?, message: () -> String) {
          logged += LoggedLine(priority, throwable, message())
        }
      },
    )
  }

  @AfterTest
  fun uninstallLoggers() {
    TestLogging.uninstall()
  }

  @Test
  fun `a read returns its value`() = runTest {
    assertThat(iosReadOrThrow(READ) { Either.Right(1).bind() }).isEqualTo(1)
    assertThat(logged).isEmpty()
  }

  @Test
  fun `an unauthenticated operation error is UNAUTHENTICATED`() = runTest {
    assertFailure { iosReadOrThrow(READ) { Either.Left(ApolloOperationError.OperationError.Unathenticated).bind() } }
      .isInstanceOf<ReadFailure>().prop(ReadFailure::kind).isEqualTo(ReadFailureKind.UNAUTHENTICATED)
  }

  @Test
  fun `an error message made from an unauthenticated operation error is UNAUTHENTICATED`() = runTest {
    assertFailure {
      iosReadOrThrow(READ) { Either.Left(ErrorMessage(ApolloOperationError.OperationError.Unathenticated)).bind() }
    }
      .isInstanceOf<ReadFailure>().prop(ReadFailure::kind).isEqualTo(ReadFailureKind.UNAUTHENTICATED)
  }

  @Test
  fun `a network exception is NETWORK when raised as an operation error or an error message or thrown`() = runTest {
    val network = ApolloNetworkException("offline")
    val reads: List<suspend () -> Unit> = listOf(
      { iosReadOrThrow(READ) { Either.Left(ApolloOperationError.OperationException(network)).bind() } },
      { iosReadOrThrow(READ) { Either.Left(ErrorMessage(throwable = network)).bind() } },
      { iosReadOrThrow(READ) { throw network } },
    )
    for (read in reads) {
      assertFailure { read() }.isInstanceOf<ReadFailure>().prop(ReadFailure::kind).isEqualTo(ReadFailureKind.NETWORK)
    }
  }

  @Test
  fun `any other failure is OTHER and keeps its cause`() = runTest {
    val thrown = IllegalStateException("bug")

    assertFailure { iosReadOrThrow(READ) { throw thrown } }
      .isInstanceOf<ReadFailure>().given {
        assertThat(it.kind).isEqualTo(ReadFailureKind.OTHER)
        assertThat(it.cause).isSameInstanceAs(thrown)
      }
    assertFailure { iosReadOrThrow(READ) { Either.Left(ApolloOperationError.OperationError.Other("bad")).bind() } }
      .isInstanceOf<ReadFailure>().prop(ReadFailure::kind).isEqualTo(ReadFailureKind.OTHER)
  }

  @Test
  fun `a member-facing error message reaches Swift with its text`() = runTest {
    assertFailure { iosReadOrThrow(READ) { Either.Left(MemberFacingErrorMessage("Your pet is too old")).bind() } }
      .isInstanceOf<ReadFailure>().given {
        assertThat(it.kind).isEqualTo(ReadFailureKind.OTHER)
        assertThat(it.memberFacingMessage).isEqualTo("Your pet is too old")
      }
  }

  @Test
  fun `the message of any other error message stays out of the failure`() = runTest {
    assertFailure { iosReadOrThrow(READ) { Either.Left(ErrorMessage("No intent")).bind() } }
      .isInstanceOf<ReadFailure>().prop(ReadFailure::memberFacingMessage).isNull()
  }

  @Test
  fun `a cancellation passes through unchanged`() = runTest {
    val cancellation = CancellationException("cancelled")

    assertFailure { iosReadOrThrow(READ) { throw cancellation } }.isSameInstanceAs(cancellation)
    assertThat(logged).isEmpty()
  }

  @Test
  fun `an Apollo failure the interceptor logs adds no line`() = runTest {
    val network = ApolloNetworkException(SECRET)
    val reads: List<suspend () -> Unit> = listOf(
      { iosReadOrThrow(READ) { Either.Left(ApolloOperationError.OperationError.Other(SECRET)).bind() } },
      { iosReadOrThrow(READ) { Either.Left(ApolloOperationError.OperationException(network)).bind() } },
      {
        iosReadOrThrow(READ) {
          Either.Left(ErrorMessage(ApolloOperationError.OperationError.Other(SECRET))).bind()
        }
      },
      { iosReadOrThrow(READ) { throw network } },
      { iosReadOrThrow(READ) { throw ApolloParseException(SECRET) } },
    )

    for (read in reads) {
      assertFailure { read() }.isInstanceOf<ReadFailure>()
    }

    assertThat(logged).isEmpty()
  }

  @Test
  fun `an unauthenticated read is logged as info`() = runTest {
    assertFailure { iosReadOrThrow(READ) { Either.Left(ApolloOperationError.OperationError.Unathenticated).bind() } }
    assertFailure {
      iosReadOrThrow(READ) { Either.Left(ErrorMessage(ApolloOperationError.OperationError.Unathenticated)).bind() }
    }

    assertThat(logged.map { it.priority }).containsExactly(LogPriority.INFO, LogPriority.INFO)
    assertNamesTheReadAndLeaksNothing()
  }

  @Test
  fun `a member-facing error message is logged as info without its text`() = runTest {
    assertFailure { iosReadOrThrow(READ) { Either.Left(MemberFacingErrorMessage(SECRET)).bind() } }

    assertThat(logged.map { it.priority }).containsExactly(LogPriority.INFO)
    assertNamesTheReadAndLeaksNothing()
  }

  @Test
  fun `an error message is logged as an error naming its throwable class but not a message`() = runTest {
    assertFailure {
      iosReadOrThrow(READ) { Either.Left(ErrorMessage(SECRET, IllegalStateException(SECRET))).bind() }
    }
    assertFailure { iosReadOrThrow(READ) { Either.Left(ErrorMessage(SECRET)).bind() } }

    assertThat(logged.map { it.priority }).containsExactly(LogPriority.ERROR, LogPriority.ERROR)
    assertThat(logged.first().message).contains("IllegalStateException")
    assertNamesTheReadAndLeaksNothing()
  }

  @Test
  fun `any other raised value is logged as an error naming its class`() = runTest {
    assertFailure { iosReadOrThrow(READ) { raise(SECRET) } }
      .isInstanceOf<ReadFailure>().prop(ReadFailure::kind).isEqualTo(ReadFailureKind.OTHER)

    assertThat(logged.map { it.priority }).containsExactly(LogPriority.ERROR)
    assertThat(logged.single().message).contains("String")
    assertNamesTheReadAndLeaksNothing()
  }

  @Test
  fun `a throw from outside Apollo is logged as an error naming its class`() = runTest {
    assertFailure { iosReadOrThrow(READ) { throw IllegalStateException(SECRET) } }

    assertThat(logged.map { it.priority }).containsExactly(LogPriority.ERROR)
    assertThat(logged.single().message).contains("IllegalStateException")
    assertNamesTheReadAndLeaksNothing()
  }

  @Test
  fun `a read failure from a nested read passes through untouched and is logged once`() = runTest {
    var inner: ReadFailure? = null

    assertFailure {
      iosReadOrThrow(READ) {
        try {
          iosReadOrThrow<Int>("inner") { throw IllegalStateException(SECRET) }
        } catch (e: ReadFailure) {
          inner = e
          throw e
        }
      }
    }.isSameInstanceAs(inner)

    assertThat(logged.map { it.priority }).containsExactly(LogPriority.ERROR)
  }

  private fun assertNamesTheReadAndLeaksNothing() {
    for (line in logged) {
      assertThat(line.message).contains(READ)
      assertThat(line.message).doesNotContain(SECRET)
      assertThat(line.throwable).isNull()
    }
  }

  private class LoggedLine(val priority: LogPriority, val throwable: Throwable?, val message: String)
}

private const val READ = "exampleRead"
private const val SECRET = "Your pet is too old"
